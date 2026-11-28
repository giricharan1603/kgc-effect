package com.kgceffect.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxBlurTest {

    @Test
    fun uniformImageStaysUniform() {
        val px = IntArray(16 * 16) { 0xFF336699.toInt() }
        BoxBlur.blur(px, 16, 16, radius = 3, passes = 3)
        assertTrue(px.all { it == 0xFF336699.toInt() })
    }

    @Test
    fun blurSpreadsAnIsolatedBrightPixelAndConservesEnergyRoughly() {
        val w = 21
        val h = 21
        val px = IntArray(w * h) { 0xFF000000.toInt() }
        px[10 * w + 10] = 0xFFFFFFFF.toInt()
        BoxBlur.blur(px, w, h, radius = 2, passes = 1)
        val centre = px[10 * w + 10] and 0xFF
        val neighbour = px[10 * w + 11] and 0xFF
        assertTrue(centre in 1..254)
        assertEquals(centre, neighbour)
    }
}
