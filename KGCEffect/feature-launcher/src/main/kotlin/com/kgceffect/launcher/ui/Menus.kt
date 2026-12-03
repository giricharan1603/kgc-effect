package com.kgceffect.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import com.kgceffect.launcher.AppInfo
import com.kgceffect.launcher.HomeCell
import com.kgceffect.launcher.LauncherViewModel
import com.kgceffect.widgets.WidgetKind
import com.kgceffect.storage.IconStyle

/** Folder on the grid: a small glass tile showing up to four mini icons. */
@Composable
internal fun FolderTile(
    folder: HomeCell,
    children: List<HomeCell>,
    vm: LauncherViewModel,
    style: IconStyle,
    onOpen: () -> Unit,
) {
    val title = folder.item.title ?: "Folder"
    Column(
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClick = onOpen,
        ).semantics { contentDescription = "Folder $title" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(Modifier.size(56.dp), role = GlassRole.Tile, cornerRadius = 17.dp) {
            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                children.take(4).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        row.forEach { c -> c.app?.let { MiniIcon(it, vm) } }
                    }
                }
            }
        }
        Text(title, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun MiniIcon(app: AppInfo, vm: LauncherViewModel) {
    val px = with(LocalDensity.current) { 20.dp.roundToPx() }
    val bmp by produceState<ImageBitmap?>(null, app.key, px) { value = vm.apps.icon(app, px) }
    Box(Modifier.size(20.dp)) {
        bmp?.let { Image(it, contentDescription = null, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
internal fun FolderPopup(
    folder: HomeCell,
    children: List<HomeCell>,
    vm: LauncherViewModel,
    style: IconStyle,
    onClose: () -> Unit,
) {
    var name by remember(folder.item.id) { mutableStateOf(folder.item.title ?: "Folder") }
    fun close() {
        if (name.isNotBlank() && name != folder.item.title) vm.renameFolder(folder.item, name)
        onClose()
    }
    Scrim(::close)
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        GlassSurface(
            Modifier.fillMaxWidth().wrapContentHeight(),
            cornerRadius = 32.dp,
        ) {
            val ink = LocalContentColor.current
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Tap the name to rename the folder.
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    singleLine = true,
                    textStyle = TextStyle(color = ink, fontSize = 18.sp, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(ink),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    Modifier.padding(top = 16.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    children.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                            row.forEach { c ->
                                val app = c.app ?: return@forEach
                                AppIcon(
                                    app = app, repo = vm.apps, style = style,
                                    onClick = { onClose(); vm.apps.launch(app) },
                                    // Long-press takes the app out of the folder and back onto the home screen.
                                    onLongClick = { vm.moveOutOfFolder(c.item) },
                                )
                            }
                        }
                    }
                }
                Text(
                    "Long-press an app to move it back to the home screen",
                    fontSize = 11.sp, color = ink.copy(alpha = 0.65f), modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
    }
}

/** What the long-press menu is showing. */
internal sealed interface MenuTarget {
    data class OnApp(val app: AppInfo, val cell: HomeCell?) : MenuTarget
    data class OnHome(val page: Int, val pageEmpty: Boolean, val pageCount: Int) : MenuTarget
    data class OnWidget(val cell: HomeCell) : MenuTarget
    data class OnFolder(val cell: HomeCell) : MenuTarget
}

private fun menuItems(
    target: MenuTarget,
    vm: LauncherViewModel,
    dismiss: () -> Unit,
    openGlassStudio: () -> Unit,
    onResize: (HomeCell) -> Unit,
    onOpenFolder: (HomeCell) -> Unit,
): List<Pair<String, () -> Unit>> = when (target) {
    is MenuTarget.OnHome -> buildList {
        add("Add page" to { vm.addPage(); dismiss() })
        if (target.pageEmpty && target.pageCount > 1) {
            add("Delete this empty page" to { vm.removePage(target.page); dismiss() })
        }
        WidgetKind.all.forEach { kind ->
            add("Add ${WidgetKind.label(kind)} widget" to { vm.addWidget(kind); dismiss() })
        }
        add("Glass Studio" to openGlassStudio)
    }
    is MenuTarget.OnWidget -> listOf(
        "Resize widget" to { dismiss(); onResize(target.cell) },
        "Remove widget" to { vm.removeItem(target.cell.item); dismiss() },
    )
    is MenuTarget.OnFolder -> listOf(
        "Open / rename folder" to { dismiss(); onOpenFolder(target.cell) },
        "Break up folder" to { vm.dissolveFolder(target.cell.item); dismiss() },
    )
    is MenuTarget.OnApp -> buildList {
        val app = target.app
        val cell = target.cell
        if (cell == null) {
            add("Add to home screen" to { vm.pinToHome(app); dismiss() })
        } else {
            add("Remove from home screen" to { vm.removeItem(cell.item); dismiss() })
        }
        add("Hide from app drawer" to { vm.hideApp(app); dismiss() })
        add("App info" to { vm.apps.openAppInfo(app); dismiss() })
        if (vm.apps.isOwnerProfile(app)) add("Uninstall" to { vm.apps.uninstall(app); dismiss() })
    }
}

/** Long-press actions. Rendered inside the same composition so glass sampling stays correct. */
@Composable
internal fun ContextMenu(
    target: MenuTarget,
    vm: LauncherViewModel,
    onDismiss: () -> Unit,
    onGlassStudio: () -> Unit,
    onResize: (HomeCell) -> Unit,
    onOpenFolder: (HomeCell) -> Unit,
) {
    Scrim(onDismiss)
    val items = menuItems(target, vm, onDismiss, onGlassStudio, onResize, onOpenFolder)
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        GlassSurface(
            Modifier.widthIn(max = 320.dp).fillMaxWidth().wrapContentHeight(),
            cornerRadius = 28.dp,
        ) {
            Column(Modifier.padding(vertical = 10.dp)) {
                items.forEach { (label, action) ->
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        color = LocalContentColor.current,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { action() }
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Scrim(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
    )
}

/**
 * Widget size stepper. Each button is only enabled when the new size fits the grid and does
 * not run into another icon or widget, so it can never produce an overlap.
 */
@Composable
internal fun ResizeDialog(cell: HomeCell, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val id = cell.item.id
    var w by remember(id) { mutableIntStateOf(cell.item.spanX) }
    var h by remember(id) { mutableIntStateOf(cell.item.spanY) }
    Scrim(onDismiss)
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        GlassSurface(Modifier.widthIn(max = 320.dp).fillMaxWidth().wrapContentHeight(), cornerRadius = 28.dp) {
            val ink = LocalContentColor.current
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Resize ${WidgetKind.label(cell.item.widgetKind.orEmpty())}", fontSize = 18.sp, color = ink)
                Stepper("Width", w, canDec = vm.canResize(id, w - 1, h), canInc = vm.canResize(id, w + 1, h),
                    onDec = { w -= 1; vm.resizeWidget(id, w, h) }, onInc = { w += 1; vm.resizeWidget(id, w, h) })
                Stepper("Height", h, canDec = vm.canResize(id, w, h - 1), canInc = vm.canResize(id, w, h + 1),
                    onDec = { h -= 1; vm.resizeWidget(id, w, h) }, onInc = { h += 1; vm.resizeWidget(id, w, h) })
                Text(
                    "Cells that are already used by other icons can't be taken. Move or remove them first.",
                    fontSize = 12.sp, color = ink.copy(alpha = 0.65f),
                )
                Text(
                    "Done", fontSize = 16.sp, color = ink,
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onDismiss() }.padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) {
    val ink = LocalContentColor.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp, color = ink)
        StepButton("−", canDec, onDec)
        Text("$value", Modifier.width(36.dp), fontSize = 17.sp, color = ink, textAlign = TextAlign.Center)
        StepButton("+", canInc, onInc)
    }
}

@Composable
private fun StepButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = LocalContentColor.current
    GlassSurface(
        Modifier.size(44.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        role = GlassRole.Tile, cornerRadius = 22.dp, tintStrength = if (enabled) 0.25f else 0.05f,
    ) {
        Text(symbol, fontSize = 22.sp, color = ink.copy(alpha = if (enabled) 1f else 0.35f))
    }
}
