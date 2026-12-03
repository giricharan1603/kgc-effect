package com.kgceffect.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kgceffect.glass.GlassParams
import com.kgceffect.glass.GlassPreset
import com.kgceffect.storage.Container
import com.kgceffect.storage.HiddenAppEntity
import com.kgceffect.storage.HomeItemEntity
import com.kgceffect.storage.IconStyle
import com.kgceffect.storage.ItemType
import com.kgceffect.storage.LauncherSettings
import com.kgceffect.storage.LayoutDatabase
import com.kgceffect.storage.SettingsRepository
import com.kgceffect.widgets.WidgetKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A resolved home cell: the stored item plus (for apps) its live AppInfo. */
data class HomeCell(val item: HomeItemEntity, val app: AppInfo?)

data class LauncherUi(
    val settings: LauncherSettings = LauncherSettings(),
    val allApps: List<AppInfo> = emptyList(),
    val drawerApps: List<AppInfo> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val homeCells: List<HomeCell> = emptyList(),
    val dockCells: List<HomeCell> = emptyList(),
    val folders: Map<Long, List<HomeCell>> = emptyMap(),
    val loaded: Boolean = false,
    /** True once settings + layout have really been read (avoids flashing onboarding). */
    val ready: Boolean = false,
) {
    /** Pages in use: the user's page count, but never fewer than the pages that hold items. */
    val pageCount: Int
        get() = maxOf((homeCells.maxOfOrNull { it.item.page } ?: 0) + 1, settings.homePages).coerceAtLeast(1)
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    val apps = AppRepository(application)
    private val settingsRepo = SettingsRepository(application)
    private val dao = LayoutDatabase.create(application).dao()

    private val installed = MutableStateFlow<List<AppInfo>>(emptyList())
    private val appsLoaded = MutableStateFlow(false)

    val ui: StateFlow<LauncherUi> = combine(
        settingsRepo.settings, installed, dao.observeItems(), dao.observeHidden(), appsLoaded,
    ) { settings, all, items, hidden, loaded ->
        val byKey = all.associateBy { "${it.key}#${it.userSerial}" }
        fun cell(i: HomeItemEntity): HomeCell? = when (i.type) {
            ItemType.FOLDER, ItemType.WIDGET -> HomeCell(i, null)
            else -> byKey["${i.packageName}/${i.className}#${i.userSerial}"]?.let { HomeCell(i, it) }
        }
        val hiddenKeys = hidden.map { "${it.packageName}/${it.className}" }.toSet()
        val cells = items.mapNotNull(::cell)
        LauncherUi(
            settings = settings,
            allApps = all,
            drawerApps = all.filterNot { it.key in hiddenKeys },
            hiddenKeys = hiddenKeys,
            homeCells = cells.filter { it.item.container == Container.HOME },
            dockCells = cells.filter { it.item.container == Container.DOCK },
            folders = cells.filter { it.item.container == Container.FOLDER }
                .groupBy { it.item.parentId ?: -1L }
                .mapValues { (_, v) -> v.sortedBy { it.item.cellX } },
            loaded = loaded,
            ready = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LauncherUi())

    init {
        refreshApps()
        viewModelScope.launch { apps.changes().collect { refreshApps() } }
    }

    private fun refreshApps() = viewModelScope.launch {
        installed.value = apps.loadApps()
        appsLoaded.value = true
        seedDefaultsIfEmpty()
        pruneMissing()
    }

    /** First run: put the first few useful apps in the dock and fill page 1. */
    private suspend fun seedDefaultsIfEmpty() {
        if (dao.itemCount() > 0) return
        val all = installed.value
        if (all.isEmpty()) return
        fun find(vararg hints: String): AppInfo? =
            all.firstOrNull { a -> hints.any { h -> a.packageName.contains(h, ignoreCase = true) } }
        val dockPicks = listOfNotNull(
            find("dialer", "phone"), find("messaging", "mms", "messages"),
            find("chrome", "browser"), find("camera"),
        ).distinctBy { it.key }.take(4)
        dockPicks.forEachIndexed { idx, a ->
            dao.upsert(a.toItem(Container.DOCK, page = 0, x = idx, y = 0))
        }
        val cols = ui.value.settings.gridColumns
        val rows = ui.value.settings.gridRows

        // Top two rows of page 1: Clock + Battery glass widgets side by side.
        val (clockW, clockH) = WidgetKind.defaultSpan(WidgetKind.CLOCK, cols)
        val (batteryW, batteryH) = WidgetKind.defaultSpan(WidgetKind.BATTERY, cols)
        dao.upsert(widgetItem(WidgetKind.CLOCK, page = 0, x = 0, y = 0, w = clockW, h = clockH))
        dao.upsert(widgetItem(WidgetKind.BATTERY, page = 0, x = clockW, y = 0, w = batteryW, h = batteryH))

        val appRows = (rows - 2).coerceAtLeast(1)
        val rest = all.filter { a -> dockPicks.none { it.key == a.key } }.take(cols * appRows)
        rest.forEachIndexed { idx, a ->
            dao.upsert(a.toItem(Container.HOME, page = 0, x = idx % cols, y = idx / cols + 2))
        }
    }

    /** Remove placed items whose app has been uninstalled. */
    private suspend fun pruneMissing() {
        val keys = installed.value.map { "${it.key}#${it.userSerial}" }.toSet()
        dao.allItems().filter {
            it.type == ItemType.APP && "${it.packageName}/${it.className}#${it.userSerial}" !in keys
        }.forEach { dao.deleteWithChildren(it.id) }
    }

    private fun AppInfo.toItem(container: String, page: Int, x: Int, y: Int, parent: Long? = null) =
        HomeItemEntity(
            container = container, page = page, cellX = x, cellY = y, type = ItemType.APP,
            packageName = packageName, className = className, userSerial = userSerial,
            title = label, parentId = parent,
        )

    // ------------------------------------------------------------ Actions

    private fun widgetItem(kind: String, page: Int, x: Int, y: Int, w: Int, h: Int) = HomeItemEntity(
        container = Container.HOME, page = page, cellX = x, cellY = y,
        type = ItemType.WIDGET, widgetKind = kind, title = WidgetKind.label(kind),
        spanX = w, spanY = h,
    )

    private fun findSpot(spanX: Int, spanY: Int, extra: List<CellRect> = emptyList()): CellRect? {
        val s = ui.value.settings
        val occupied = ui.value.homeCells.map {
            CellRect(it.item.page, it.item.cellX, it.item.cellY, it.item.spanX, it.item.spanY)
        } + extra
        return GridPlacement.findFreeSpot(occupied, s.gridColumns, s.gridRows, spanX, spanY)
    }

    fun pinToHome(app: AppInfo) = viewModelScope.launch {
        val spot = findSpot(1, 1) ?: return@launch
        dao.upsert(app.toItem(Container.HOME, spot.page, spot.x, spot.y))
    }

    fun addWidget(kind: String) = viewModelScope.launch {
        val (w, h) = WidgetKind.defaultSpan(kind, ui.value.settings.gridColumns)
        val spot = findSpot(w, h) ?: return@launch
        dao.upsert(widgetItem(kind, spot.page, spot.x, spot.y, spot.w, spot.h))
    }

    fun removeItem(item: HomeItemEntity) = viewModelScope.launch { dao.deleteWithChildren(item.id) }

    fun hideApp(app: AppInfo) = viewModelScope.launch {
        dao.hide(HiddenAppEntity(app.packageName, app.className))
        dao.deleteByPackage(app.packageName)
    }

    fun unhideApp(packageName: String, className: String) = viewModelScope.launch {
        dao.unhide(packageName, className)
    }

    fun createFolder(first: HomeItemEntity, second: HomeItemEntity) = viewModelScope.launch {
        if (first.id == second.id) return@launch
        val folderId = dao.upsert(
            HomeItemEntity(
                container = first.container, page = first.page, cellX = first.cellX, cellY = first.cellY,
                type = ItemType.FOLDER, title = "Folder",
            ),
        )
        dao.upsert(first.copy(container = Container.FOLDER, parentId = folderId, cellX = 0, cellY = 0))
        dao.upsert(second.copy(container = Container.FOLDER, parentId = folderId, cellX = 1, cellY = 0))
    }

    // ------------------------------------------------------- Drag-and-drop edits

    fun moveOnHome(item: HomeItemEntity, page: Int, x: Int, y: Int) = viewModelScope.launch {
        dao.upsert(item.copy(container = Container.HOME, parentId = null, page = page, cellX = x, cellY = y))
    }

    /** Puts an app into the dock at [index] (0-based), keeping the dock to [MAX_DOCK] icons. */
    fun moveToDock(item: HomeItemEntity, index: Int) = viewModelScope.launch {
        if (item.type != ItemType.APP) return@launch
        val others = ui.value.dockCells.map { it.item }.filter { it.id != item.id }.sortedBy { it.cellX }
        if (others.size >= MAX_DOCK) return@launch
        val list = others.toMutableList()
        list.add(index.coerceIn(0, list.size), item.copy(container = Container.DOCK, parentId = null, page = 0, cellY = 0))
        dao.upsertAll(list.mapIndexed { i, e -> e.copy(cellX = i) })
    }

    /** Drop an app on another home app: new folder at the target's spot holding both. */
    fun makeFolder(dragged: HomeItemEntity, targetId: Long) = viewModelScope.launch {
        val target = ui.value.homeCells.firstOrNull { it.item.id == targetId }?.item ?: return@launch
        if (target.id == dragged.id) return@launch
        val folderId = dao.upsert(
            HomeItemEntity(
                container = Container.HOME, page = target.page, cellX = target.cellX, cellY = target.cellY,
                type = ItemType.FOLDER, title = "Folder",
            ),
        )
        dao.upsert(target.copy(container = Container.FOLDER, parentId = folderId, cellX = 0, cellY = 0, page = 0))
        dao.upsert(dragged.copy(container = Container.FOLDER, parentId = folderId, cellX = 1, cellY = 0, page = 0))
    }

    fun intoFolder(dragged: HomeItemEntity, folderId: Long) = viewModelScope.launch {
        val count = dao.folderChildren(folderId).size
        if (count >= MAX_FOLDER) return@launch
        dao.upsert(dragged.copy(container = Container.FOLDER, parentId = folderId, cellX = count, cellY = 0, page = 0))
    }

    /** Take one app out of its folder and back onto the home screen. Tidies up a one-app folder. */
    fun moveOutOfFolder(child: HomeItemEntity) = viewModelScope.launch {
        val folderId = child.parentId ?: return@launch
        val spot = findSpot(1, 1) ?: return@launch
        dao.upsert(child.copy(container = Container.HOME, parentId = null, page = spot.page, cellX = spot.x, cellY = spot.y))
        val rest = dao.folderChildren(folderId)
        val folder = ui.value.homeCells.firstOrNull { it.item.id == folderId }?.item
        if (rest.size <= 1 && folder != null) {
            rest.firstOrNull()?.let {
                dao.upsert(it.copy(container = Container.HOME, parentId = null, page = folder.page, cellX = folder.cellX, cellY = folder.cellY))
            }
            dao.deleteWithChildren(folderId)
        }
    }

    /** Break a folder apart: its apps go back to the home screen, the folder is removed. */
    fun dissolveFolder(folder: HomeItemEntity) = viewModelScope.launch {
        val children = dao.folderChildren(folder.id)
        val used = mutableListOf<CellRect>()
        children.forEachIndexed { i, c ->
            val spot = if (i == 0) CellRect(folder.page, folder.cellX, folder.cellY) else findSpot(1, 1, used) ?: return@forEachIndexed
            used += spot
            dao.upsert(c.copy(container = Container.HOME, parentId = null, page = spot.page, cellX = spot.x, cellY = spot.y))
        }
        dao.deleteWithChildren(folder.id)
    }

    // ------------------------------------------------------------- Pages

    fun addPage() = updateSettings { s ->
        val used = maxOf((ui.value.homeCells.maxOfOrNull { it.item.page } ?: 0) + 1, s.homePages)
        s.copy(homePages = (used + 1).coerceAtMost(MAX_PAGES))
    }

    /** Deletes [page] only if it holds nothing; later pages shift left. */
    fun removePage(page: Int) = viewModelScope.launch {
        val total = ui.value.pageCount
        if (total <= 1) return@launch
        if (ui.value.homeCells.any { it.item.page == page }) return@launch
        dao.shiftPagesDown(page)
        settingsRepo.update { it.copy(homePages = (total - 1).coerceAtLeast(1)) }
    }

    // ------------------------------------------------------------ Resize

    private fun asRect(i: HomeItemEntity) = CellRect(i.page, i.cellX, i.cellY, i.spanX, i.spanY)

    fun canResize(id: Long, w: Int, h: Int): Boolean {
        val s = ui.value.settings
        val item = ui.value.homeCells.firstOrNull { it.item.id == id }?.item ?: return false
        if (item.type != ItemType.WIDGET || w < MIN_WIDGET_W || h < 1) return false
        val others = ui.value.homeCells.filter { it.item.id != id }.map { asRect(it.item) }
        return GridPlacement.canPlace(others, CellRect(item.page, item.cellX, item.cellY, w, h), s.gridColumns, s.gridRows)
    }

    fun resizeWidget(id: Long, w: Int, h: Int) = viewModelScope.launch {
        if (!canResize(id, w, h)) return@launch
        val item = ui.value.homeCells.firstOrNull { it.item.id == id }?.item ?: return@launch
        dao.upsert(item.copy(spanX = w, spanY = h))
    }

    fun renameFolder(folder: HomeItemEntity, name: String) = viewModelScope.launch {
        dao.upsert(folder.copy(title = name.ifBlank { "Folder" }))
    }

    // ----------------------------------------------------------- Settings

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) =
        viewModelScope.launch { settingsRepo.update(transform) }

    fun updateGlass(transform: (GlassParams) -> GlassParams) =
        updateSettings { it.copy(glass = transform(it.glass)) }

    fun setPreset(p: GlassPreset) = updateGlass { it.withPreset(p) }
    fun setIconStyle(s: IconStyle) = updateSettings { it.copy(iconStyle = s) }
    fun finishOnboarding() = updateSettings { it.copy(onboardingDone = true) }
}

private const val MAX_DOCK = 5
private const val MAX_FOLDER = 12
private const val MAX_PAGES = 10
private const val MIN_WIDGET_W = 2
