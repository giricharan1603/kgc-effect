package com.kgceffect.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TiltMathTest {

    @Test
    fun uprightPhoneKeepsLightNearDefault() {
        val o = tiltToLight(ax = 0f, ay = 6f)
        assertEquals(-0.6f, o.x, 0.001f)
        assertEquals(-0.8f, o.y, 0.001f)
    }

    @Test
    fun extremeTiltsStayBoundedAndNeverZeroLength() {
        val samples = listOf(-20f, -9.81f, 0f, 9.81f, 20f)
        for (ax in samples) for (ay in samples) {
            val o = tiltToLight(ax, ay)
            assertTrue(o.x in -1.4f..0.2f)
            assertTrue(o.y in -1.4f..-0.1f)
            // y is always <= -0.1, so the shader's normalize() can never divide by ~0
            assertTrue(abs(o.y) >= 0.1f)
        }
    }

    @Test
    fun tiltingRightEdgeDownMovesLightFurtherLeft() {
        // Accelerometer x is negative when the right edge points down.
        val flat = tiltToLight(0f, 6f)
        val tilted = tiltToLight(-4f, 6f)
        assertTrue(tilted.x < flat.x)
    }
}
