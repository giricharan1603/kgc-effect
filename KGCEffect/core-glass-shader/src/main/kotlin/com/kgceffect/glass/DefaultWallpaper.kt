package com.kgceffect.glass

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * Procedurally generated wallpaper used when the system wallpaper cannot be read
 * and the user has not picked one. Colourful blobs + fine rings make the lens
 * refraction easy to see.
 */
object DefaultWallpaper {

    fun create(width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(0xFF0B1030.toInt(), 0xFF1A1F5C.toInt(), 0xFF0E4A6B.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w, h, p)

        fun blob(cx: Float, cy: Float, r: Float, color: Int) {
            p.shader = RadialGradient(
                cx, cy, r, intArrayOf(color, (color and 0x00FFFFFF)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawCircle(cx, cy, r, p)
        }
        blob(w * 0.20f, h * 0.22f, w * 0.60f, 0xCCFF4FA3.toInt())
        blob(w * 0.85f, h * 0.38f, w * 0.55f, 0xCC38D6FF.toInt())
        blob(w * 0.35f, h * 0.70f, w * 0.65f, 0xCCFFB44A.toInt())
        blob(w * 0.90f, h * 0.88f, w * 0.50f, 0xCC7B5CFF.toInt())

        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.004f
        p.color = 0x33FFFFFF
        var r = w * 0.10f
        while (r < w * 1.2f) {
            c.drawCircle(w * 0.5f, h * 0.5f, r, p)
            r += w * 0.09f
        }
        return bmp
    }
}
