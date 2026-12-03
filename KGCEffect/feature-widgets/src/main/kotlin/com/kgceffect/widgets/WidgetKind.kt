package com.kgceffect.widgets

import kotlin.math.max

/** The built-in glass widgets and their default grid sizes. */
object WidgetKind {
    const val CLOCK = "clock"
    const val BATTERY = "battery"
    const val MEDIA = "media"
    const val SHORTCUTS = "shortcuts"

    val all = listOf(CLOCK, BATTERY, MEDIA, SHORTCUTS)

    fun label(kind: String): String = when (kind) {
        CLOCK -> "Clock & date"
        BATTERY -> "Battery"
        MEDIA -> "Media player"
        SHORTCUTS -> "Quick shortcuts"
        else -> "Widget"
    }

    /** Default size in grid cells (columns, rows) for a grid that is [cols] wide. */
    fun defaultSpan(kind: String, cols: Int): Pair<Int, Int> = when (kind) {
        CLOCK -> (cols + 1) / 2 to 2
        BATTERY -> max(cols / 2, 1) to 2
        MEDIA -> cols to 2
        SHORTCUTS -> cols to 1
        else -> 1 to 1
    }
}
