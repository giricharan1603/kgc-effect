package com.kgceffect.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import kotlin.math.roundToInt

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

    val style = ui.settings.iconStyle
    val cols = ui.settings.gridColumns
    val rows = ui.settings.gridRows

    val pageCount = (ui.homeCells.maxOfOrNull { it.item.page } ?: 0).plus(1).coerceAtLeast(1)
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
            pager.animateScrollToPage(0)
        }
    }

    BackHandler(enabled = menu != null || openFolder != null || drawerOpen) {
        when {
            menu != null -> menu = null
            openFolder != null -> openFolder = null
            else -> drawerOpen = false
        }
    }

    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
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
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total < -90f) { focusSearch = false; drawerOpen = true } },
                        onVerticalDrag = { _, dy -> total += dy },
                    )
                }
                .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = MenuTarget.OnHome }) },
        ) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                HomePage(
                    page = page, ui = ui, vm = vm, cols = cols, rows = rows,
                    onFolder = { openFolder = it },
                    onAppMenu = { app, cell -> menu = MenuTarget.OnApp(app, cell) },
                )
            }
            PageDots(count = pageCount, current = pager.currentPage)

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
                    .height(92.dp),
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
                            onClick = { vm.apps.launch(app) },
                            onLongClick = { menu = MenuTarget.OnApp(app, c) },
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
            )
        }
    }
}

@Composable
private fun HomePage(
    page: Int,
    ui: LauncherUi,
    vm: LauncherViewModel,
    cols: Int,
    rows: Int,
    onFolder: (HomeCell) -> Unit,
    onAppMenu: (AppInfo, HomeCell) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
        val cellW = maxWidth / cols
        val cellH = maxHeight / rows
        ui.homeCells.filter { it.item.page == page }.forEach { c ->
            val x = with(density) { (cellW * c.item.cellX).roundToPx() }
            val y = with(density) { (cellH * c.item.cellY).roundToPx() }
            Box(
                Modifier.size(cellW, cellH).offset { IntOffset(x, y) },
                contentAlignment = Alignment.Center,
            ) {
                val app = c.app
                if (c.item.type == ItemType.FOLDER) {
                    FolderTile(c, ui.folders[c.item.id].orEmpty(), vm, ui.settings.iconStyle) { onFolder(c) }
                } else if (app != null) {
                    AppIcon(
                        app = app, repo = vm.apps, style = ui.settings.iconStyle,
                        onClick = { vm.apps.launch(app) },
                        onLongClick = { onAppMenu(app, c) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    if (count <= 1) return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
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
    }
}
