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
)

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
            ItemType.FOLDER -> HomeCell(i, null)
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
        val rest = all.filter { a -> dockPicks.none { it.key == a.key } }.take(cols * 3)
        rest.forEachIndexed { idx, a ->
            dao.upsert(a.toItem(Container.HOME, page = 0, x = idx % cols, y = idx / cols + 1))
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

    fun pinToHome(app: AppInfo) = viewModelScope.launch {
        val s = ui.value.settings
        val occupied = ui.value.homeCells.map { Triple(it.item.page, it.item.cellX, it.item.cellY) }.toSet()
        var page = 0
        while (page < 20) {
            for (y in 0 until s.gridRows) for (x in 0 until s.gridColumns) {
                if (Triple(page, x, y) !in occupied) {
                    dao.upsert(app.toItem(Container.HOME, page, x, y))
                    return@launch
                }
            }
            page++
        }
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
