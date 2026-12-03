package com.kgceffect.overlay

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.controlcenter.ControlCenterContent
import com.kgceffect.glass.GlassEnvironment
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import com.kgceffect.glass.LocalGlassEnvironment
import com.kgceffect.notifications.NotificationCenterPanel

/**
 * The panel shown in the overlay window: a two-tab switcher over the same Control Center and
 * Notification Center used inside the launcher. Tapping outside the panel closes it.
 */
@Composable
internal fun OverlayPanel(env: GlassEnvironment, initialTab: Int, onClose: () -> Unit) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val noRipple = remember { MutableInteractionSource() }

    MaterialTheme(colorScheme = darkColorScheme()) {
        CompositionLocalProvider(LocalGlassEnvironment provides env) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = noRipple, indication = null) { onClose() },
            ) {
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.systemBars)
                        .padding(top = 20.dp)
                        // Swallow taps on the panel itself so only the outside area closes it.
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                ) {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TabChip("Notifications", tab == 1, Modifier.weight(1f)) { tab = 1 }
                        TabChip("Control Center", tab == 0, Modifier.weight(1f)) { tab = 0 }
                    }
                    if (tab == 0) {
                        ControlCenterContent(onOpenGlassStudio = null, onClose = onClose)
                    } else {
                        NotificationCenterPanel(
                            onClose = onClose,
                            modifier = Modifier.fillMaxWidth().height(520.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    GlassSurface(
        modifier = modifier
            .height(40.dp)
            .clickable(role = Role.Tab, onClick = onClick),
        role = GlassRole.Tile,
        cornerRadius = 20.dp,
        tintStrength = if (selected) 0.5f else 0.12f,
    ) {
        Text(label, fontSize = 14.sp, color = LocalContentColor.current)
    }
}
