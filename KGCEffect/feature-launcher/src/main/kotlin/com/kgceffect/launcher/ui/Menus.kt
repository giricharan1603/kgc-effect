package com.kgceffect.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    Scrim(onClose)
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        GlassSurface(
            Modifier.fillMaxWidth().wrapContentHeight(),
            cornerRadius = 32.dp,
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(folder.item.title ?: "Folder", fontSize = 18.sp, color = LocalContentColor.current)
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                ) {
                    children.forEach { c ->
                        val app = c.app ?: return@forEach
                        AppIcon(
                            app = app, repo = vm.apps, style = style,
                            onClick = { onClose(); vm.apps.launch(app) },
                            onLongClick = { vm.removeItem(c.item) },
                        )
                    }
                }
            }
        }
    }
}

/** What the long-press menu is showing. */
internal sealed interface MenuTarget {
    data class OnApp(val app: AppInfo, val cell: HomeCell?) : MenuTarget
    data object OnHome : MenuTarget
    data class OnWidget(val cell: HomeCell) : MenuTarget
}

private fun menuItems(
    target: MenuTarget,
    vm: LauncherViewModel,
    dismiss: () -> Unit,
    openGlassStudio: () -> Unit,
): List<Pair<String, () -> Unit>> = when (target) {
    is MenuTarget.OnHome -> buildList {
        WidgetKind.all.forEach { kind ->
            add("Add ${WidgetKind.label(kind)} widget" to { vm.addWidget(kind); dismiss() })
        }
        add("Glass Studio" to openGlassStudio)
    }
    is MenuTarget.OnWidget -> listOf(
        "Remove widget" to { vm.removeItem(target.cell.item); dismiss() },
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
) {
    Scrim(onDismiss)
    val items = menuItems(target, vm, onDismiss, onGlassStudio)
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
