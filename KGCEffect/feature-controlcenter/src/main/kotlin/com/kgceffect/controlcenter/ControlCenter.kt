package com.kgceffect.controlcenter

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgceffect.glass.GlassSurface
import com.kgceffect.widgets.Glyph
import com.kgceffect.widgets.MediaButton
import com.kgceffect.widgets.MediaWatcher
import com.kgceffect.widgets.rememberMediaWatcher
import com.kgceffect.widgets.rememberTorch
import com.kgceffect.widgets.startSafely
import kotlinx.coroutines.delay

// Android's own small popup sheets (Settings panels). They float over whatever is on screen
// and hold the real switches, so we open these instead of the full Settings app.
private fun wifiPopup(): Intent = when {
    Build.VERSION.SDK_INT >= 30 -> Intent(Settings.Panel.ACTION_WIFI)
    Build.VERSION.SDK_INT >= 29 -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    else -> Intent(Settings.ACTION_WIFI_SETTINGS)
}

/** Mobile data and airplane mode both live in the "Internet" popup. */
private fun internetPopup(fallback: String): Intent =
    if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    else Intent(fallback)

private fun calculatorIntent(): Intent =
    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)

/**
 * Glass Control Center: original layout inspired by the iPhone / vivo style of grouped
 * rounded modules, not a copy of either.
 *
 * Works the same inside the launcher and inside the floating overlay (the host decides the
 * glass look through the GlassEnvironment it provides).
 *
 * @param onOpenGlassStudio when non-null, the last shortcut opens Glass Studio instead of Settings.
 * @param onClose called after a shortcut launches another app, so the panel gets out of the way.
 */
@Composable
fun ControlCenterContent(
    onOpenGlassStudio: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val controls = remember { SystemControls(context) }
    val torch = rememberTorch()
    val media = rememberMediaWatcher()

    // Re-read system state a few times a second, only while this panel is on screen.
    LaunchedEffect(Unit) {
        while (true) {
            controls.refresh()
            delay(700)
        }
    }

    fun launch(intent: Intent) {
        startSafely(context, intent)
        onClose()
    }

    /** Opens an Android popup sheet and leaves this panel where it is. */
    fun popup(intent: Intent) = startSafely(context, intent)

    Column(
        modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row 1: connectivity cluster + media
        Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassSurface(Modifier.weight(1f).fillMaxHeight(), cornerRadius = 30.dp) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlTile("Wi-Fi", Modifier.weight(1f).fillMaxHeight(), onOff(controls.wifiOn), controls.wifiOn) {
                            popup(wifiPopup())
                        }
                        ControlTile("Bluetooth", Modifier.weight(1f).fillMaxHeight(), onOff(controls.bluetoothOn), controls.bluetoothOn) {
                            launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        }
                    }
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlTile("Mobile data", Modifier.weight(1f).fillMaxHeight(), null, false) {
                            popup(internetPopup(Settings.ACTION_WIRELESS_SETTINGS))
                        }
                        ControlTile("Airplane", Modifier.weight(1f).fillMaxHeight(), onOff(controls.airplaneOn), controls.airplaneOn) {
                            popup(internetPopup(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                        }
                    }
                }
            }
            MediaModule(media, Modifier.weight(1f).fillMaxHeight())
        }

        // Row 2: quick toggles + brightness + volume
        Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlTile(
                        "Torch", Modifier.weight(1f).fillMaxHeight(),
                        if (torch.available) onOff(torch.on) else "N/A", torch.on,
                    ) { torch.toggle() }
                    ControlTile(
                        "Focus", Modifier.weight(1f).fillMaxHeight(),
                        if (controls.dndAccess) onOff(controls.dndOn) else "Allow", controls.dndOn,
                    ) { controls.toggleDnd() }
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlTile(
                        "Rotation", Modifier.weight(1f).fillMaxHeight(),
                        if (controls.canWriteSettings) (if (controls.rotationLocked) "Locked" else "Auto") else "Allow",
                        controls.rotationLocked,
                    ) { controls.toggleRotationLock() }
                    ControlTile("Calculator", Modifier.weight(1f).fillMaxHeight(), null, false) {
                        launch(calculatorIntent())
                    }
                }
            }
            VerticalGlassSlider(
                value = controls.brightness,
                onValueChange = controls::changeBrightness,
                glyph = SliderGlyph.Sun,
                description = "Brightness",
                modifier = Modifier.width(68.dp).fillMaxHeight(),
                onLockedClick = if (controls.canWriteSettings) null else controls::requestWriteSettings,
            )
            VerticalGlassSlider(
                value = controls.volume,
                onValueChange = controls::changeVolume,
                glyph = SliderGlyph.Speaker,
                description = "Volume",
                modifier = Modifier.width(68.dp).fillMaxHeight(),
            )
        }

        // Row 3: app shortcuts
        Row(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlTile("Camera", Modifier.weight(1f).fillMaxHeight(), null, false) {
                launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            }
            ControlTile("Timer", Modifier.weight(1f).fillMaxHeight(), null, false) {
                launch(Intent(AlarmClock.ACTION_SHOW_TIMERS))
            }
            ControlTile("Settings", Modifier.weight(1f).fillMaxHeight(), null, false) {
                launch(Intent(Settings.ACTION_SETTINGS))
            }
            if (onOpenGlassStudio != null) {
                ControlTile("Glass Studio", Modifier.weight(1f).fillMaxHeight(), null, false) { onOpenGlassStudio() }
            }
        }
    }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"

@Composable
private fun MediaModule(watcher: MediaWatcher, modifier: Modifier) {
    val context: Context = LocalContext.current
    val snap = watcher.snapshot
    GlassSurface(
        modifier = modifier,
        cornerRadius = 30.dp,
        tintColor = snap?.tint,
        tintStrength = if (snap?.tint != null) 0.38f else null,
    ) {
        val ink = LocalContentColor.current
        when {
            !watcher.hasAccess -> Column(
                Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Media", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink)
                Text(
                    "Allow Notification access to show what's playing.",
                    fontSize = 11.sp, lineHeight = 14.sp, color = ink.copy(alpha = 0.8f),
                )
                Text(
                    "Open settings", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ink,
                    modifier = Modifier
                        .clickable(role = Role.Button) {
                            startSafely(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        .padding(4.dp),
                )
            }

            snap == null -> Text("Not playing", fontSize = 14.sp, color = ink.copy(alpha = 0.75f))

            else -> Column(
                Modifier.fillMaxSize().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(snap.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink)
                Text(snap.artist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink.copy(alpha = 0.8f))
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MediaButton("Previous", Glyph.Previous, ink, watcher::previous)
                    MediaButton(if (snap.playing) "Pause" else "Play", if (snap.playing) Glyph.Pause else Glyph.Play, ink, watcher::playPause)
                    MediaButton("Next", Glyph.Next, ink, watcher::next)
                }
            }
        }
    }
}
