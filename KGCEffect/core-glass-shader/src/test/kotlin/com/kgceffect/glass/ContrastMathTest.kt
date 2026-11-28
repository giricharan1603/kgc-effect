package com.kgceffect.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastMathTest {

    @Test
    fun whiteOnBlackIs21() {
        assertEquals(21.0, ContrastMath.contrast(0xFFFFFFFF.toInt(), 0xFF000000.toInt()), 0.01)
    }

    @Test
    fun darkBackdropGetsLightInkWithoutScrim() {
        val r = ContrastMath.resolve(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.12f)
        assertEquals(ContrastMath.INK_LIGHT, r.inkArgb)
        assertEquals(0f, r.scrimAlpha, 0f)
    }

    @Test
    fun brightBackdropGetsDarkInk() {
        val r = ContrastMath.resolve(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0.12f)
        assertEquals(ContrastMath.INK_DARK, r.inkArgb)
    }

    @Test
    fun everyGreyBackdropReachesAtLeastAA() {
        for (g in 0..255 step 5) {
            val c = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            val r = ContrastMath.resolve(c, 0xFFFFFFFF.toInt(), 0.12f)
            assertTrue("grey $g ratio ${r.ratio}", r.ratio >= ContrastMath.WCAG_AA)
        }
    }

    @Test
    fun midGreyNeedsAScrim() {
        val r = ContrastMath.resolve(0xFF777777.toInt(), 0xFFFFFFFF.toInt(), 0f)
        assertTrue(r.scrimAlpha > 0f)
    }

    @Test
    fun inkIsStickyNearTheCrossover() {
        // Grey 0x7C: light ink 4.17:1, dark ink 4.52:1 -> within the 15% stickiness band.
        val g = 0x7C
        val c = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        val fresh = ContrastMath.resolve(c, 0xFFFFFFFF.toInt(), 0f)
        val keepsLight = ContrastMath.resolve(c, 0xFFFFFFFF.toInt(), 0f, previousInk = ContrastMath.INK_LIGHT)
        val keepsDark = ContrastMath.resolve(c, 0xFFFFFFFF.toInt(), 0f, previousInk = ContrastMath.INK_DARK)
        // The previous ink wins while the two are close, so scrolling over mid-grey doesn't flicker.
        assertEquals(ContrastMath.INK_DARK, fresh.inkArgb)
        assertEquals(ContrastMath.INK_LIGHT, keepsLight.inkArgb)
        assertEquals(ContrastMath.INK_DARK, keepsDark.inkArgb)
    }
}
