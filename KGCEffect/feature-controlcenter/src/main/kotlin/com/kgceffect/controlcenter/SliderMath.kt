package com.kgceffect.controlcenter

/** Touch y (0 = top) in a slider of [height] px -> fill fraction (1 = full). Pure, unit-tested. */
internal fun sliderFraction(y: Float, height: Float): Float =
    if (height <= 0f) 0f else (1f - y / height).coerceIn(0f, 1f)

/** Android brightness is 0..255 and 0 turns the screen effectively off, so floor at 1. */
internal fun brightnessToSetting(fraction: Float): Int = Math.round(fraction.coerceIn(0f, 1f) * 255f).coerceIn(1, 255)
