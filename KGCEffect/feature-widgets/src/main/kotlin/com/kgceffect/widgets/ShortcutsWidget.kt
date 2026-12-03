package com.kgceffect.widgets

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface

/**
 * Torch control with no permission needed (CameraManager.setTorchMode). The torch state
 * callback is registered only while the app is visible.
 */
class TorchController(context: Context) {
    private val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val torchId: String? = try {
        cm.cameraIdList.firstOrNull { id ->
            val c = cm.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (_: Throwable) {
        null
    }

    val available: Boolean get() = torchId != null
    var on by mutableStateOf(false)
        private set

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) on = enabled
        }
    }

    fun register() {
        try { cm.registerTorchCallback(callback, Handler(Looper.getMainLooper())) } catch (_: Throwable) {}
    }

    fun unregister() {
        try { cm.unregisterTorchCallback(callback) } catch (_: Throwable) {}
    }

    fun toggle() {
        val id = torchId ?: return
        try { cm.setTorchMode(id, !on) } catch (_: Throwable) {}
    }
}

@Composable
fun rememberTorch(): TorchController {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val torch = remember { TorchController(context) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> torch.register()
                Lifecycle.Event.ON_STOP -> torch.unregister()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); torch.unregister() }
    }
    return torch
}

/** Row of one-tap glass tiles: Wi-Fi settings, Bluetooth settings, Torch, Display settings. */
@Composable
fun ShortcutsWidget(modifier: Modifier = Modifier, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val torch = rememberTorch()

    Row(
        modifier.fillMaxSize().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ShortcutTile("Wi-Fi", false, Modifier.weight(1f), onLongClick) {
            startSafely(context, Intent(Settings.ACTION_WIFI_SETTINGS))
        }
        ShortcutTile("Bluetooth", false, Modifier.weight(1f), onLongClick) {
            startSafely(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        if (torch.available) {
            ShortcutTile("Torch", torch.on, Modifier.weight(1f), onLongClick) { torch.toggle() }
        }
        ShortcutTile("Display", false, Modifier.weight(1f), onLongClick) {
            startSafely(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutTile(
    label: String,
    active: Boolean,
    modifier: Modifier,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    GlassSurface(
        modifier = modifier
            .fillMaxSize()
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
                role = Role.Button,
            )
            .semantics { contentDescription = if (active) "$label, on" else label },
        role = GlassRole.Tile,
        cornerRadius = 22.dp,
        tintStrength = if (active) 0.55f else 0.12f,
        interactionSource = interaction,
    ) {
        Text(label, fontSize = 12.sp, maxLines = 1, color = LocalContentColor.current)
    }
}
