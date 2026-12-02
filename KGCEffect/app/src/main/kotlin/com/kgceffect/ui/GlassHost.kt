package com.kgceffect.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kgceffect.glass.QualityTier
import com.kgceffect.glass.TiltLight
import com.kgceffect.glass.GlassBackdrop
import com.kgceffect.glass.GlassBudget
import com.kgceffect.glass.GlassEnvironment
import com.kgceffect.glass.GlassParams
import com.kgceffect.glass.LocalGlassEnvironment
import com.kgceffect.glass.ShaderGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds the [GlassEnvironment] once and provides it to the whole tree:
 * backdrop (wallpaper prepared off the main thread), battery-saver state,
 * system reduce-animations state, shader fail-safe and the shader budget.
 */
@Composable
fun GlassHost(
    glass: GlassParams,
    parallax: MutableFloatState,
    wallpaperVersion: Int,
    content: @Composable (shaderGate: ShaderGate) -> Unit,
) {
    val context = LocalContext.current
    val dm = context.resources.displayMetrics
    val w = dm.widthPixels
    val h = dm.heightPixels

    val backdrop by produceState<GlassBackdrop?>(null, w, h, wallpaperVersion) {
        val bmp = WallpaperSource.load(context, w, h)
        value = withContext(Dispatchers.Default) { GlassBackdrop.create(bmp, w, h) }
    }

    var powerSave by remember { mutableStateOf(isPowerSave(context)) }
    DisposableEffect(context) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { powerSave = isPowerSave(context) }
        }
        context.registerReceiver(r, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { context.unregisterReceiver(r) }
    }

    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    // Tilt lighting: foreground only, and never in battery saver / reduced motion / low tiers.
    val tilt = remember { TiltLight(context) }
    val tiltWanted = glass.motionEnabled && !powerSave && !reduceMotion &&
        glass.quality != QualityTier.BatterySaver && !glass.reduceTransparency
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, tiltWanted) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (tiltWanted) tilt.start()
                Lifecycle.Event.ON_STOP -> tilt.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tilt.stop()
        }
    }

    val gate = remember { ShaderGate(context.getSharedPreferences("shader_gate", Context.MODE_PRIVATE)) }
    val budget = remember { GlassBudget(max = 8) }

    val env = remember(glass, backdrop, powerSave, reduceMotion) {
        val maxPar = backdrop?.maxParallaxPx ?: 0f
        GlassEnvironment(
            params = glass,
            backdrop = backdrop,
            sdkInt = android.os.Build.VERSION.SDK_INT,
            powerSave = powerSave,
            reduceMotion = reduceMotion,
            shaderGate = gate,
            budget = budget,
            parallaxPx = { parallax.floatValue * maxPar },
            lightDir = { tilt.direction },
        )
    }

    CompositionLocalProvider(LocalGlassEnvironment provides env) { content(gate) }
}

private fun isPowerSave(context: Context): Boolean =
    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
