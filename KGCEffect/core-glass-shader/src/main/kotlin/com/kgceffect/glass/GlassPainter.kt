package com.kgceffect.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.math.min

/** Everything one draw call needs. Built per frame inside the draw scope. */
internal class GlassDrawSpec(
    val originX: Float,
    val originY: Float,
    val width: Float,
    val height: Float,
    val radius: Float,
    val strokePx: Float,
    val refraction: Float,
    val dispersion: Float,
    val blurMix: Float,
    val tintArgb: Int,
    val tintAlpha: Float,
    val scrimArgb: Int,
    val scrimAlpha: Float,
    val lightX: Float,
    val lightY: Float,
    val highlight: Float,
    val flatFill: Int,
)

/**
 * Owns the Paints/shaders for one surface. Three render paths:
 *  - Liquid (API 33+): original AGSL refraction shader.
 *  - Frosted (API 28+): pre-blurred wallpaper region + tint + gradient hairline.
 *  - Flat: opaque tinted card (Reduce Transparency, or no backdrop yet).
 *
 * Paint.setShader is called on every draw so that RuntimeShader uniform updates are
 * always picked up (a cached native shader instance would otherwise go stale).
 */
internal class GlassPainter {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val matrix = Matrix()

    private var frostedShader: BitmapShader? = null
    private var frostedFor: Bitmap? = null

    private var liquid: Any? = null
    private var liquidFor: GlassBackdrop? = null
    private var liquidFailed = false

    private var sheenGradient: LinearGradient? = null
    private var sheenH = -1f

    private var borderGradient: LinearGradient? = null
    private var gradW = -1f
    private var gradH = -1f
    private var gradHighlight = -1f

    // ---------------------------------------------------------------- Flat

    fun drawFlat(c: Canvas, s: GlassDrawSpec) {
        rect.set(0f, 0f, s.width, s.height)
        fillPaint.shader = null
        fillPaint.color = s.flatFill
        c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        if (s.scrimAlpha > 0f) {
            fillPaint.color = withAlpha(s.scrimArgb, s.scrimAlpha)
            c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        }
        drawSheen(c, s, 0.7f)
        drawBorder(c, s, 0.55f)
    }

    // ------------------------------------------------------------- Overlay

    /** Translucent glass for windows over other apps. Pairs with window blur-behind. */
    fun drawOverlay(c: Canvas, s: GlassDrawSpec) {
        rect.set(0f, 0f, s.width, s.height)
        fillPaint.shader = null
        // Cool slate body: lighter than before so it reads as glass, not as a black card.
        val alpha = (0.42f + s.tintAlpha * 0.8f).coerceAtMost(0.72f)
        fillPaint.color = withAlpha(0xFF1E232C.toInt(), alpha)
        c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        drawSheen(c, s, 1.0f)
        drawBorder(c, s, 1.0f)
    }

    /**
     * Soft top-light and bottom-shade over the body. This is what makes a flat translucent
     * rectangle read as a thick glass slab: bright upper edge fading out, slightly darker base.
     */
    private fun drawSheen(c: Canvas, s: GlassDrawSpec, strength: Float) {
        if (sheenGradient == null || sheenH != s.height) {
            val top = (255 * 0.20f).toInt()
            val bottom = (255 * 0.12f).toInt()
            sheenGradient = LinearGradient(
                0f, 0f, 0f, s.height,
                intArrayOf(
                    (top shl 24) or 0x00FFFFFF,
                    0x00FFFFFF,
                    (bottom shl 24),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            sheenH = s.height
        }
        rect.set(0f, 0f, s.width, s.height)
        fillPaint.shader = sheenGradient
        fillPaint.alpha = (255 * strength.coerceIn(0f, 1f)).toInt()
        c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        fillPaint.shader = null
        fillPaint.alpha = 255
    }

    // ------------------------------------------------------------- Frosted

    fun drawFrosted(c: Canvas, bd: GlassBackdrop, s: GlassDrawSpec) {
        val shader = frostedShader?.takeIf { frostedFor === bd.blurred }
            ?: BitmapShader(bd.blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                if (Build.VERSION.SDK_INT >= 33) it.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                frostedShader = it
                frostedFor = bd.blurred
            }
        // bitmap px -> world px -> panel-local px
        matrix.setScale(1f / bd.blurScale, 1f / bd.blurScale)
        matrix.postTranslate(-s.originX, -s.originY)
        shader.setLocalMatrix(matrix)

        rect.set(0f, 0f, s.width, s.height)
        fillPaint.isFilterBitmap = true
        fillPaint.shader = shader
        fillPaint.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(rect, s.radius, s.radius, fillPaint)

        fillPaint.shader = null
        fillPaint.color = withAlpha(s.tintArgb, s.tintAlpha)
        c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        if (s.scrimAlpha > 0f) {
            fillPaint.color = withAlpha(s.scrimArgb, s.scrimAlpha)
            c.drawRoundRect(rect, s.radius, s.radius, fillPaint)
        }
        drawSheen(c, s, 0.8f)
        drawBorder(c, s, 0.75f)
    }

    // -------------------------------------------------------------- Liquid

    /** @return false when the shader is unavailable or failed; caller falls back to Frosted. */
    fun drawLiquid(c: Canvas, bd: GlassBackdrop, s: GlassDrawSpec): Boolean {
        if (Build.VERSION.SDK_INT < GlassTierResolver.MIN_SDK_SHADER || liquidFailed) return false
        return try {
            liquidDraw(c, bd, s)
            true
        } catch (t: Throwable) {
            liquidFailed = true
            liquid = null
            false
        }
    }

    @RequiresApi(33)
    private fun liquidDraw(c: Canvas, bd: GlassBackdrop, s: GlassDrawSpec) {
        var lp = liquid as LiquidShader?
        if (lp == null || liquidFor !== bd) {
            lp = LiquidShader(bd)
            liquid = lp
            liquidFor = bd
        }
        lp.draw(c, s)
    }

    // -------------------------------------------------------------- Shared

    private fun drawBorder(c: Canvas, s: GlassDrawSpec, strength: Float) {
        val hl = (s.highlight * strength).coerceIn(0f, 1.2f)
        if (borderGradient == null || gradW != s.width || gradH != s.height || gradHighlight != hl) {
            val a1 = (255 * min(0.75f * hl, 1f)).toInt()
            val a2 = (255 * min(0.10f * hl, 1f)).toInt()
            val a3 = (255 * min(0.30f * hl, 1f)).toInt()
            borderGradient = LinearGradient(
                0f, 0f, s.width, s.height,
                intArrayOf(argb(a1), argb(a2), argb(a3)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            gradW = s.width
            gradH = s.height
            gradHighlight = hl
        }
        val inset = s.strokePx / 2f
        rect.set(inset, inset, s.width - inset, s.height - inset)
        borderPaint.strokeWidth = s.strokePx
        borderPaint.shader = borderGradient
        val r = max(s.radius - inset, 0f)
        c.drawRoundRect(rect, r, r, borderPaint)
    }

    private fun argb(alpha: Int): Int = (alpha.coerceIn(0, 255) shl 24) or 0x00FFFFFF

    private fun withAlpha(argb: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (a shl 24) or (argb and 0x00FFFFFF)
    }
}

/** Wraps the RuntimeShader. Only ever touched on API 33+. */
@RequiresApi(33)
private class LiquidShader(bd: GlassBackdrop) {
    private val shader = RuntimeShader(GlassShaderSource.AGSL)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        shader.setInputShader("sharpTex", linear(bd.sharp))
        shader.setInputShader("blurTex", linear(bd.blurred))
        shader.setFloatUniform("texScale", bd.sharpScale, bd.blurScale)
    }

    private fun linear(bmp: Bitmap): BitmapShader =
        BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
            it.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }

    fun draw(c: Canvas, s: GlassDrawSpec) {
        val lens = max(min(s.radius, min(s.width, s.height) / 2f), 1f)
        shader.setFloatUniform("panelSize", s.width, s.height)
        shader.setFloatUniform("origin", s.originX, s.originY)
        shader.setFloatUniform("radius", s.radius)
        shader.setFloatUniform("lensWidth", lens)
        shader.setFloatUniform("refraction", s.refraction)
        shader.setFloatUniform("dispersion", s.dispersion)
        shader.setFloatUniform("blurMix", s.blurMix)
        shader.setFloatUniform("tint", rgb(s.tintArgb, 16), rgb(s.tintArgb, 8), rgb(s.tintArgb, 0), s.tintAlpha)
        shader.setFloatUniform("scrim", rgb(s.scrimArgb, 16), rgb(s.scrimArgb, 8), rgb(s.scrimArgb, 0), s.scrimAlpha)
        shader.setFloatUniform("lightDir", s.lightX, s.lightY)
        shader.setFloatUniform("highlight", s.highlight)
        paint.shader = shader
        c.drawRect(0f, 0f, s.width, s.height, paint)
    }

    private fun rgb(argb: Int, shift: Int): Float = ((argb shr shift) and 0xFF) / 255f
}
