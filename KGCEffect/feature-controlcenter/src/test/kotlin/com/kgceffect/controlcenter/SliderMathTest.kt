package com.kgceffect.controlcenter

import org.junit.Assert.assertEquals
import org.junit.Test

class SliderMathTest {
    @Test
    fun topIsFullBottomIsEmpty() {
        assertEquals(1f, sliderFraction(0f, 200f), 0.0001f)
        assertEquals(0f, sliderFraction(200f, 200f), 0.0001f)
        assertEquals(0.5f, sliderFraction(100f, 200f), 0.0001f)
    }

    @Test
    fun touchesOutsideTheSliderAreClamped() {
        assertEquals(1f, sliderFraction(-50f, 200f), 0f)
        assertEquals(0f, sliderFraction(500f, 200f), 0f)
    }

    @Test
    fun zeroHeightIsSafe() {
        assertEquals(0f, sliderFraction(10f, 0f), 0f)
    }

    @Test
    fun brightnessNeverReachesZero() {
        assertEquals(1, brightnessToSetting(0f))
        assertEquals(255, brightnessToSetting(1f))
        assertEquals(128, brightnessToSetting(0.5f))
        assertEquals(255, brightnessToSetting(7f))
    }
}
