package com.kgceffect.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import com.kgceffect.launcher.DropResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import com.kgceffect.launcher.AppInfo
import com.kgceffect.launcher.HomeCell
import com.kgceffect.launcher.LauncherUi
import com.kgceffect.launcher.LauncherViewModel
import com.kgceffect.storage.ItemType
import com.kgceffect.widgets.GlassWidget
import com.kgceffect.controlcenter.ControlCenterContent
import com.kgceffect.notifications.NotificationCenterPanel
import kotlin.math.roundToInt

/** The two pull-down glass panels. Right half swipe-down = Control, left half = Notifications. */
private enum class CenterPanel { None, Control, Notifications }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: LauncherViewModel,
    ui: LauncherUi,
    parallax: MutableFloatState,
    homePressCount: Int,
    onOpenGlassStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    var openFolder by remember { mutableStateOf<HomeCell?>(null) }
    var drag by remember { mutableStateOf<DragUi?>(null) }
    var resizeCell by remember { mutableStateOf<HomeCell?>(null) }
    var panel by remember { mutableStateOf(CenterPanel.None) }
    var lastPanel by remember { mutableStateOf(CenterPanel.Control) }
    LaunchedEffect(panel) { if (panel != CenterPanel.None) lastPanel = panel }

    val style = ui.settings.iconStyle
    val cols = ui.settings.gridColumns
    val rows = ui.settings.gridRows

    val pageCount = ui.pageCount
    val pager = rememberPagerState(pageCount = { pageCount })

    // Wallpaper parallax follows the pager. Written here, read only in draw scopes.
    LaunchedEffect(pager, pageCount) {
        snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect { pos ->
            parallax.floatValue = if (pageCount > 1) (pos / (pageCount - 1)).coerceIn(0f, 1f) else 0.5f
        }
    }

    // Pressing Home again: close everything and return to the first page.
    LaunchedEffect(homePressCount) {
        if (homePressCount > 0) {
            drawerOpen = false
            menu = null
            openFolder = null
            resizeCell = null
            drag = null
            panel = CenterPanel.None
            pager.animateScrollToPage(0)
        }
    }

    BackHandler(enabled = menu != null || resizeCell != null || openFolder != null || panel != CenterPanel.None || drawerOpen) {
        when {
            menu != null -> menu = null
            resizeCell != null -> resizeCell = null
            openFolder != null -> openFolder = null
            panel != CenterPanel.None -> panel = CenterPanel.None
            else -> drawerOpen = false
        }
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    // Live layout facts for the drag-and-drop handler (refreshed every composition).
    val geo = remember { HomeGeometry() }
    geo.cols = cols
    geo.rows = rows
    geo.page = pager.currentPage
    geo.pagePadPx = with(density) { 8.dp.toPx() }
    geo.dockPadPx = with(density) { 8.dp.toPx() }
    geo.dockIconPx = with(density) { 60.dp.toPx() }
    geo.homeCells = ui.homeCells
    geo.dockCells = ui.dockCells
    geo.pagerBusy = pager.isScrollInProgress

    val slopPx = with(density) { 14.dp.toPx() }
    val edgePx = with(density) { 36.dp.toPx() }
    val cb = remember { HomeDragCallbacks() }
    cb.active = { menu == null && openFolder == null && resizeCell == null && panel == CenterPanel.None && !drawerOpen }
    cb.hit = geo::hit
    cb.onLift = { hit, pos ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        drag = DragUi(hit.cell, pointer = pos, start = pos, grab = pos - hit.topLeft, size = hit.size, fromDock = hit.fromDock)
    }
    cb.onEmptyLongPress = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val page = pager.currentPage
        menu = MenuTarget.OnHome(page, ui.homeCells.none { it.item.page == page }, pageCount)
    }
    cb.onMove = { p ->
        drag = drag?.let { d -> d.copy(pointer = p, moved = d.moved || (p - d.start).getDistance() > slopPx) }
    }
    cb.onCancel = { drag = null }
    cb.onDrop = { p ->
        val d = drag
        drag = null
        if (d != null) {
            val fin = d.copy(pointer = p, moved = d.moved || (p - d.start).getDistance() > slopPx)
            val item = d.cell.item
            if (!fin.moved) {
                // Held and let go without moving: show the menu for that item.
                menu = when (item.type) {
                    ItemType.WIDGET -> MenuTarget.OnWidget(d.cell)
                    ItemType.FOLDER -> MenuTarget.OnFolder(d.cell)
                    else -> d.cell.app?.let { MenuTarget.OnApp(it, d.cell) }
                }
            } else {
                when (val r = geo.preview(fin).result) {
                    is DropResult.Move -> vm.moveOnHome(item, r.page, r.x, r.y)
                    is DropResult.MakeFolder -> vm.makeFolder(item, r.targetId)
                    is DropResult.IntoFolder -> vm.intoFolder(item, r.folderId)
                    is DropResult.ToDock -> vm.moveToDock(item, r.index)
                    DropResult.Reject -> Unit
                }
            }
        }
    }

    // Holding an item at the screen edge flips pages (and makes a new one past the last page).
    val edge = drag?.let { geo.edgeOf(it.pointer, edgePx) } ?: 0
    LaunchedEffect(edge, pager.currentPage, drag != null) {
        if (edge == 0 || drag == null) return@LaunchedEffect
        delay(650)
        if (drag == null) return@LaunchedEffect
        val cur = pager.currentPage
        if (edge < 0) {
            if (cur > 0) pager.animateScrollToPage(cur - 1)
        } else {
            if (cur >= pageCount - 1) { vm.addPage(); delay(350) }
            pager.animateScrollToPage(cur + 1)
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().homeLongPressDrag(cb)) {
        val heightPx = with(density) { maxHeight.toPx() }
        val progress by animateFloatAsState(
            targetValue = if (drawerOpen) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "drawer",
        )

        // ---- Home pages + swipe-up-to-open-drawer ----
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .pointerInput(Unit) {
                    var total = 0f
                    var startX = 0f
                    var startY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { o -> total = 0f; startX = o.x; startY = o.y },
                        onDragEnd = {
                            when {
                                total < -90f -> { focusSearch = false; drawerOpen = true }
                                // Pull down from the top third: right half = Control Center,
                                // left half = Notification Center. (The very top edge belongs to Android.)
                                total > 90f && startY < size.height * 0.35f ->
                                    panel = if (startX > size.width / 2f) CenterPanel.Control else CenterPanel.Notifications
                            }
                        },
                        onVerticalDrag = { _, dy -> total += dy },
                    )
                }
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { geo.pager = it.boundsInRoot() },
            ) { page ->
                HomePage(
                    page = page, ui = ui, vm = vm, cols = cols, rows = rows,
                    hiddenId = drag?.cell?.item?.id,
                    onFolder = { openFolder = it },
                )
            }
            PageDots(count = pageCount, current = pager.currentPage, onAdd = { vm.addPage() })

            // Search pill
            val pillInteraction = remember { MutableInteractionSource() }
            GlassSurface(
                modifier = Modifier
                    .padding(horizontal = 28.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(interactionSource = pillInteraction, indication = null) {
                        focusSearch = true
                        drawerOpen = true
                    }
                    .semantics { contentDescription = "Search apps" },
                cornerRadius = 24.dp,
                interactionSource = pillInteraction,
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, tint = LocalContentColor.current)
                    Text("Search apps", Modifier.padding(start = 10.dp), color = LocalContentColor.current.copy(0.75f), fontSize = 15.sp)
                }
            }

            // Dock
            GlassSurface(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    .fillMaxWidth()
                    .height(92.dp)
                    .onGloballyPositioned { geo.dock = it.boundsInRoot() },
                cornerRadius = 34.dp,
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ui.dockCells.forEach { c ->
                        val app = c.app ?: return@forEach
                        AppIcon(
                            app = app, repo = vm.apps, style = style, showLabel = false, iconSize = 60.dp,
                            modifier = Modifier.alpha(if (drag?.cell?.item?.id == c.item.id) 0f else 1f),
                            onClick = { vm.apps.launch(app) },
                        )
                    }
                }
            }
        }

        // ---- Drawer (moved with offset, not graphicsLayer, so glass sampling stays correct) ----
        if (progress > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f * progress))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        drawerOpen = false
                    },
            )
            AppDrawer(
                apps = ui.drawerApps,
                repo = vm.apps,
                iconStyle = style,
                columns = cols,
                focusSearch = focusSearch && drawerOpen,
                onLaunch = { drawerOpen = false; vm.apps.launch(it) },
                onLongPress = { menu = MenuTarget.OnApp(it, null) },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .offset { IntOffset(0, ((1f - progress) * heightPx).roundToInt()) },
            )
        }

        // ---- Control Center / Notification Center (pull-down glass panels) ----
        // Moved with offset, not graphicsLayer, so the glass keeps sampling the right spot.
        val panelProgress by animateFloatAsState(
            targetValue = if (panel != CenterPanel.None) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "centerPanel",
        )
        if (panelProgress > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f * panelProgress))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        panel = CenterPanel.None
                    },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .offset { IntOffset(0, (-(1f - panelProgress) * heightPx).roundToInt()) }
                    .pointerInput(Unit) {
                        // Swipe up on empty space to dismiss.
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total < -80f) panel = CenterPanel.None },
                            onVerticalDrag = { _, dy -> total += dy },
                        )
                    },
            ) {
                Column(Modifier.fillMaxSize()) {
                    PanelSwitcher(lastPanel) { next -> lastPanel = next; panel = next }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (lastPanel) {
                            CenterPanel.Notifications -> NotificationCenterPanel(
                                onClose = { panel = CenterPanel.None },
                                modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            )
                            else -> ControlCenterContent(
                                onOpenGlassStudio = { panel = CenterPanel.None; onOpenGlassStudio() },
                                onClose = { panel = CenterPanel.None },
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }
                }
            }
        }

        // ---- Folder popup ----
        openFolder?.let { f ->
            FolderPopup(
                folder = f,
                children = ui.folders[f.item.id].orEmpty(),
                vm = vm,
                style = style,
                onClose = { openFolder = null },
            )
        }

        // ---- Context menu ----
        menu?.let { m ->
            ContextMenu(
                target = m,
                vm = vm,
                onDismiss = { menu = null },
                onGlassStudio = { menu = null; onOpenGlassStudio() },
                onResize = { resizeCell = it },
                onOpenFolder = { openFolder = it },
            )
        }

        resizeCell?.let { c -> ResizeDialog(cell = c, vm = vm, onDismiss = { resizeCell = null }) }

        // ---- Drag feedback: highlight of where it will land, then the carried item itself ----
        drag?.let { d ->
            val rect = geo.preview(d).rect
            if (rect != null && d.moved) {
                val shape = RoundedCornerShape(20.dp)
                Box(
                    Modifier
                        .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.65f), shape),
                )
            }
            val tl = d.pointer - d.grab
            Box(
                Modifier
                    .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
                    .size(with(density) { d.size.width.toDp() }, with(density) { d.size.height.toDp() })
                    .alpha(0.92f),
                contentAlignment = Alignment.Center,
            ) {
                val item = d.cell.item
                val app = d.cell.app
                when {
                    item.type == ItemType.WIDGET -> GlassWidget(
                        kind = item.widgetKind.orEmpty(), onLongClick = {}, modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                    item.type == ItemType.FOLDER -> FolderTile(d.cell, ui.folders[item.id].orEmpty(), vm, ui.settings.iconStyle) {}
                    app != null -> AppIcon(
                        app = app, repo = vm.apps, style = ui.settings.iconStyle,
                        showLabel = !d.fromDock, iconSize = if (d.fromDock) 60.dp else 56.dp, onClick = {},
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelSwitcher(current: CenterPanel, onSelect: (CenterPanel) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SwitcherChip("Notifications", current == CenterPanel.Notifications, Modifier.weight(1f)) { onSelect(CenterPanel.Notifications) }
        SwitcherChip("Control Center", current != CenterPanel.Notifications, Modifier.weight(1f)) { onSelect(CenterPanel.Control) }
    }
}

@Composable
private fun SwitcherChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    GlassSurface(
        modifier = modifier.height(40.dp).clickable(role = Role.Tab, onClick = onClick),
        role = GlassRole.Tile,
        cornerRadius = 20.dp,
        tintStrength = if (selected) 0.5f else 0.1f,
    ) {
        Text(label, fontSize = 14.sp, color = LocalContentColor.current)
    }
}

@Composable
private fun HomePage(
    page: Int,
    ui: LauncherUi,
    vm: LauncherViewModel,
    cols: Int,
    rows: Int,
    hiddenId: Long?,
    onFolder: (HomeCell) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
        val cellW = maxWidth / cols
        val cellH = maxHeight / rows
        ui.homeCells.filter { it.item.page == page }.forEach { c ->
            val x = with(density) { (cellW * c.item.cellX).roundToPx() }
            val y = with(density) { (cellH * c.item.cellY).roundToPx() }
            // Clamp spans so a widget never overflows if the grid was made smaller.
            val spanW = c.item.spanX.coerceAtMost((cols - c.item.cellX).coerceAtLeast(1)).coerceAtLeast(1)
            val spanH = c.item.spanY.coerceAtMost((rows - c.item.cellY).coerceAtLeast(1)).coerceAtLeast(1)
            Box(
                Modifier
                    .size(cellW * spanW, cellH * spanH)
                    .offset { IntOffset(x, y) }
                    .alpha(if (c.item.id == hiddenId) 0f else 1f),
                contentAlignment = Alignment.Center,
            ) {
                val app = c.app
                if (c.item.type == ItemType.WIDGET) {
                    GlassWidget(
                        kind = c.item.widgetKind.orEmpty(),
                        onLongClick = {},
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                } else if (c.item.type == ItemType.FOLDER) {
                    FolderTile(c, ui.folders[c.item.id].orEmpty(), vm, ui.settings.iconStyle) { onFolder(c) }
                } else if (app != null) {
                    AppIcon(
                        app = app, repo = vm.apps, style = ui.settings.iconStyle,
                        onClick = { vm.apps.launch(app) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(if (i == current) 8.dp else 6.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color.White.copy(alpha = if (i == current) 0.95f else 0.4f)),
            )
        }
        // Tap + to add another home page (also in the long-press menu on empty space).
        Text(
            "+", color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp,
            modifier = Modifier
                .clickable(role = Role.Button, onClickLabel = "Add home page") { onAdd() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
