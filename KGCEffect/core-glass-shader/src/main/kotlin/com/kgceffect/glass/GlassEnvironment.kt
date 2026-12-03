package com.kgceffect.glass

import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/** Everything a glass surface needs from the host. Provided once near the root. */
@Stable
class GlassEnvironment(
    val params: GlassParams,
    val backdrop: GlassBackdrop?,
    val sdkInt: Int,
    val powerSave: Boolean,
    val reduceMotion: Boolean,
    val shaderGate: ShaderGate,
    val budget: GlassBudget,
    /** Wallpaper parallax in px. Read from draw scopes only, so scrolling never recomposes. */
    val parallaxPx: () -> Float,
    /** Light direction (x right, y down). Phase 2 drives this from tilt sensors. */
    val lightDir: () -> Offset = { DEFAULT_LIGHT },
    /**
     * True for the floating panel drawn in its own window over other apps. There is no wallpaper
     * to sample there, so surfaces draw translucent dark glass and rely on the window's
     * blur-behind (Android 12+) for the frosted look.
     */
    val overlayMode: Boolean = false,
) {
    companion object {
        val DEFAULT_LIGHT = Offset(-0.6f, -0.8f)
    }
}

val LocalGlassEnvironment = staticCompositionLocalOf<GlassEnvironment?> { null }

/** Ink colour chosen by the readability engine for the nearest enclosing glass surface. */
val LocalGlassInk = compositionLocalOf { Color.White }

/** Draws the wallpaper (sharp) full-bleed, shifted by parallax. */
@Composable
fun GlassWallpaper(modifier: Modifier = Modifier) {
    val env = LocalGlassEnvironment.current
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val matrix = remember { Matrix() }
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                val bd = env?.backdrop
                if (bd == null) {
                    drawRect(Color(0xFF0B0D12))
                    return@drawBehind
                }
                drawIntoCanvas { c ->
                    matrix.setScale(1f / bd.sharpScale, 1f / bd.sharpScale)
                    matrix.postTranslate(-(env.parallaxPx()), 0f)
                    c.nativeCanvas.drawBitmap(bd.sharp, matrix, paint)
                }
            },
    )
}
