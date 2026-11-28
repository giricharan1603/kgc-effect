package com.kgceffect.glass

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Readability engine (FR-06). Pure functions, no Android dependencies.
 *
 * Given the average backdrop colour behind a panel and its tint, picks light or dark ink and,
 * only if needed, a scrim so the text contrast reaches [TARGET_RATIO] (above WCAG AA 4.5:1,
 * to leave headroom because we sample an average, not every pixel). An ink, once chosen, is
 * kept until the other one is clearly better, which prevents flicker while scrolling.
 */
object ContrastMath {

    const val WCAG_AA = 4.5f
    const val TARGET_RATIO = 5.5f
    private const val STICKY_FACTOR = 0.85
    const val INK_LIGHT: Int = 0xFFFFFFFF.toInt()
    const val INK_DARK: Int = 0xFF101114.toInt()

    private const val BLACK: Int = 0xFF000000.toInt()
    private const val WHITE: Int = 0xFFFFFFFF.toInt()

    data class Readability(
        val inkArgb: Int,
        val scrimArgb: Int,
        val scrimAlpha: Float,
        val ratio: Float,
    )

    private fun channelToLinear(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channelToLinear(r) + 0.7152 * channelToLinear(g) + 0.0722 * channelToLinear(b)
    }

    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** Opaque blend of [top] over [bottom] with [alpha] of top. */
    fun blend(top: Int, bottom: Int, alpha: Float): Int {
        val a = alpha.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val t = (top shr shift) and 0xFF
            val u = (bottom shr shift) and 0xFF
            return (u + (t - u) * a).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun resolve(
        backdropAvg: Int,
        tintArgb: Int,
        tintAlpha: Float,
        previousInk: Int? = null,
        targetRatio: Float = TARGET_RATIO,
    ): Readability {
        val bg = blend(tintArgb, backdropAvg, tintAlpha)

        val light = contrast(INK_LIGHT, bg)
        val dark = contrast(INK_DARK, bg)
        // Hysteresis: keep the previous ink unless the other one is clearly better (>~18%).
        // Neither ink reaches AA on mid-greys, so a plain ">= 4.5" stickiness rule would never
        // engage exactly where flicker is most likely; a relative margin does.
        val ink = when {
            previousInk == INK_LIGHT && light >= dark * STICKY_FACTOR -> INK_LIGHT
            previousInk == INK_DARK && dark >= light * STICKY_FACTOR -> INK_DARK
            light >= dark -> INK_LIGHT
            else -> INK_DARK
        }

        val base = contrast(ink, bg)
        if (base >= targetRatio) return Readability(ink, 0, 0f, base.toFloat())

        val scrim = if (ink == INK_LIGHT) BLACK else WHITE
        var a = 0.05f
        while (a <= 0.90f + 1e-4f) {
            val c = contrast(ink, blend(scrim, bg, a))
            if (c >= targetRatio) return Readability(ink, scrim, a, c.toFloat())
            a += 0.05f
        }
        return Readability(ink, scrim, 0.90f, contrast(ink, blend(scrim, bg, 0.90f)).toFloat())
    }
}
