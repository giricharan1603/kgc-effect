package com.kgceffect.glass

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The wallpaper prepared for glass rendering.
 *
 *  - [sharp]: downscaled (default 2x, per spec) copy used for refraction.
 *  - [blurred]: much smaller, pre-blurred copy used for the frosted look.
 *  - "World" coordinates are screen pixels plus horizontal parallax; the backdrop is
 *    [WORLD_FACTOR] times wider than the screen so pages can scroll the wallpaper.
 *
 * All pixel data lives in RAM only and is never written to disk by this class.
 */
class GlassBackdrop private constructor(
    val sharp: Bitmap,
    val blurred: Bitmap,
    val sharpScale: Float,
    val blurScale: Float,
    val worldWidthPx: Int,
    val heightPx: Int,
    val screenWidthPx: Int,
    private val blurPixels: IntArray,
    private val blurW: Int,
    private val blurH: Int,
) {
    val maxParallaxPx: Float get() = (worldWidthPx - screenWidthPx).coerceAtLeast(0).toFloat()

    /** Mean colour of the (blurred) backdrop inside a world-pixel rectangle. */
    fun averageColor(left: Float, top: Float, right: Float, bottom: Float): Int {
        val x0 = (left * blurScale).coerceIn(0f, (blurW - 1).toFloat())
        val x1 = (right * blurScale).coerceIn(x0, (blurW - 1).toFloat())
        val y0 = (top * blurScale).coerceIn(0f, (blurH - 1).toFloat())
        val y1 = (bottom * blurScale).coerceIn(y0, (blurH - 1).toFloat())
        val steps = 6
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        for (iy in 0 until steps) {
            val y = (y0 + (y1 - y0) * (iy + 0.5f) / steps).toInt().coerceIn(0, blurH - 1)
            for (ix in 0 until steps) {
                val x = (x0 + (x1 - x0) * (ix + 0.5f) / steps).toInt().coerceIn(0, blurW - 1)
                val c = blurPixels[y * blurW + x]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
                n++
            }
        }
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    companion object {
        const val WORLD_FACTOR = 1.15f

        /** Heavy: call off the main thread. */
        fun create(
            source: Bitmap,
            screenW: Int,
            screenH: Int,
            downscale: Int = 2,
            blurDivider: Int = 4,
            blurRadius: Int = 5,
        ): GlassBackdrop {
            val worldW = (screenW * WORLD_FACTOR).roundToInt().coerceAtLeast(1)
            val cropped = centerCrop(source, worldW, screenH)

            val sw = max(worldW / downscale, 1)
            val sh = max(screenH / downscale, 1)
            val sharp = Bitmap.createScaledBitmap(cropped, sw, sh, true)

            val bw = max(sw / blurDivider, 1)
            val bh = max(sh / blurDivider, 1)
            val small = Bitmap.createScaledBitmap(sharp, bw, bh, true)
            val px = IntArray(bw * bh)
            small.getPixels(px, 0, bw, 0, 0, bw, bh)
            BoxBlur.blur(px, bw, bh, blurRadius, passes = 3)
            val blurred = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)

            return GlassBackdrop(
                sharp = sharp,
                blurred = blurred,
                sharpScale = sw.toFloat() / worldW,
                blurScale = bw.toFloat() / worldW,
                worldWidthPx = worldW,
                heightPx = screenH,
                screenWidthPx = screenW,
                blurPixels = px,
                blurW = bw,
                blurH = bh,
            )
        }

        private fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
            val s = if (src.config == Bitmap.Config.HARDWARE) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else src
            val targetAspect = targetW.toFloat() / targetH
            val srcAspect = s.width.toFloat() / s.height
            val cropW: Int
            val cropH: Int
            if (srcAspect > targetAspect) {
                cropH = s.height
                cropW = min(s.width, (s.height * targetAspect).roundToInt())
            } else {
                cropW = s.width
                cropH = min(s.height, (s.width / targetAspect).roundToInt())
            }
            val x = (s.width - cropW) / 2
            val y = (s.height - cropH) / 2
            return Bitmap.createBitmap(s, x, y, max(cropW, 1), max(cropH, 1))
        }
    }
}
