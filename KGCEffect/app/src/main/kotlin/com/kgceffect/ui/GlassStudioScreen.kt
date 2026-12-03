package com.kgceffect.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassPreset
import com.kgceffect.glass.GlassSurface
import com.kgceffect.glass.QualityTier
import com.kgceffect.glass.ShaderGate
import com.kgceffect.launcher.LauncherUi
import com.kgceffect.launcher.LauncherViewModel
import com.kgceffect.overlay.OverlayController
import com.kgceffect.storage.IconStyle
import kotlinx.coroutines.launch

/**
 * Glass Studio (FR-07). Every control sits inside a glass panel, so changing a slider
 * visibly re-renders the panel you are touching.
 */
@Composable
fun GlassStudioScreen(
    vm: LauncherViewModel,
    ui: LauncherUi,
    shaderGate: ShaderGate,
    onWallpaperChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val g = ui.settings.glass
    val hiddenApps = ui.allApps.filter { it.key in ui.hiddenKeys }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val dm = context.resources.displayMetrics
            if (WallpaperSource.saveCustom(context, uri, maxEdge = maxOf(dm.widthPixels, dm.heightPixels))) {
                onWallpaperChanged()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Glass Studio", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Done") }
        }

        Section("Style") {
            ChipRow(
                options = listOf(GlassPreset.ClearLiquid to "Clear Liquid", GlassPreset.SoftFrosted to "Soft Frosted", GlassPreset.Tinted to "Tinted"),
                selected = g.preset,
                onSelect = vm::setPreset,
            )
            ChipRow(
                options = listOf(
                    IconStyle.Original to "Original icons",
                    IconStyle.GlassClear to "Glass clear",
                    IconStyle.GlassTinted to "Glass tinted",
                    IconStyle.GlassFrosted to "Glass frosted",
                ),
                selected = ui.settings.iconStyle,
                onSelect = vm::setIconStyle,
            )
        }

        Section("Fine-tune") {
            LabeledSlider("Blur strength", g.blurStrength, 0f..1f) { v -> vm.updateGlass { it.copy(blurStrength = v) } }
            LabeledSlider("Refraction", g.refraction, 0f..1f) { v -> vm.updateGlass { it.copy(refraction = v) } }
            LabeledSlider("Glass tint", g.tintStrength, 0f..0.6f) { v -> vm.updateGlass { it.copy(tintStrength = v) } }
            LabeledSlider("Corner roundness", g.cornerRadiusDp, 8f..44f) { v -> vm.updateGlass { it.copy(cornerRadiusDp = v) } }
        }

        Section("Performance") {
            ChipRow(
                options = listOf(
                    QualityTier.High to "High",
                    QualityTier.Balanced to "Balanced",
                    QualityTier.BatterySaver to "Battery saver",
                ),
                selected = g.quality,
                onSelect = { q -> vm.updateGlass { it.copy(quality = q) } },
            )
            Text(
                when (g.quality) {
                    QualityTier.High -> "Full refraction with colour dispersion (Android 13+)."
                    QualityTier.Balanced -> "Standard refraction, no dispersion."
                    QualityTier.BatterySaver -> "Simple frosted glass. Lowest GPU use."
                },
                fontSize = 13.sp, color = LocalContentColor.current.copy(alpha = 0.7f),
            )
            if (shaderGate.disabled) {
                TextButton(onClick = { shaderGate.reset() }) { Text("Re-enable liquid glass (was turned off after a graphics problem)") }
            }
        }

        Section("Accessibility") {
            ToggleRow("Reduce transparency", g.reduceTransparency) { v -> vm.updateGlass { it.copy(reduceTransparency = v) } }
            ToggleRow("Tilt lighting (highlights follow how you hold the phone)", g.motionEnabled) { v -> vm.updateGlass { it.copy(motionEnabled = v) } }
        }

        Section("Control & notification centers") {
            Text(
                "On the home screen, pull down from the top-right for Control Center and from the top-left for Notifications. The very top edge still opens Android's own panel, which no app can replace.",
                fontSize = 13.sp, color = LocalContentColor.current.copy(alpha = 0.75f),
            )
            var overlayOn by remember {
                mutableStateOf(OverlayController.isEnabled(context) && OverlayController.canDraw(context))
            }
            ToggleRow("Floating panel over other apps", overlayOn) { want ->
                if (!want) {
                    OverlayController.setEnabled(context, false)
                    overlayOn = false
                } else if (OverlayController.canDraw(context)) {
                    OverlayController.setEnabled(context, true)
                    overlayOn = true
                } else {
                    // Android makes the user grant this on its own screen; turn it on again afterwards.
                    context.startActivity(OverlayController.permissionIntent(context))
                }
            }
            var topZones by remember { mutableStateOf(OverlayController.topZonesEnabled(context)) }
            ToggleRow("Pull down from the top edge in any app", topZones) { v ->
                OverlayController.setTopZones(context, v)
                topZones = v
            }
            Text(
                "Over other apps: pull down from the very top edge (left half = Notifications, right half = Control Center), or swipe in the small handle on the right edge. Android's own shade stays available by pulling lower on the status bar. Needs Android's \"Display over other apps\" permission: allow it, come back, and switch the first toggle on again. A notification stays visible while it runs, and you can turn it off here or from that notification.",
                fontSize = 12.sp, color = LocalContentColor.current.copy(alpha = 0.7f),
            )
        }

        Section("Home grid") {
            LabeledSlider("Columns: ${ui.settings.gridColumns}", ui.settings.gridColumns.toFloat(), 3f..6f, steps = 2) { v ->
                vm.updateSettings { it.copy(gridColumns = v.toInt()) }
            }
            LabeledSlider("Rows: ${ui.settings.gridRows}", ui.settings.gridRows.toFloat(), 3f..7f, steps = 3) { v ->
                vm.updateSettings { it.copy(gridRows = v.toInt()) }
            }
        }

        Section("Wallpaper") {
            Text(
                "KGC Effect cannot always read the system wallpaper without extra permissions. Pick an image to use as the glass backdrop. It is stored privately on this phone only.",
                fontSize = 13.sp, color = LocalContentColor.current.copy(alpha = 0.75f),
            )
            Row {
                TextButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose image") }
                TextButton(onClick = { WallpaperSource.clearCustom(context); onWallpaperChanged() }) { Text("Use default") }
            }
        }

        if (hiddenApps.isNotEmpty()) {
            Section("Hidden apps") {
                hiddenApps.forEach { a ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.label, Modifier.weight(1f), color = LocalContentColor.current)
                        TextButton(onClick = { vm.unhideApp(a.packageName, a.className) }) { Text("Restore") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 28.dp, contentAlignment = Alignment.TopStart) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LocalContentColor.current.copy(alpha = 0.7f))
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    Column {
        Text(label, fontSize = 14.sp, color = LocalContentColor.current)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = LocalContentColor.current)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, name) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(name) })
        }
    }
}
