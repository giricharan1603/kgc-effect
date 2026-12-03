package com.kgceffect.launcher

import kotlin.math.min

/** A rectangle of grid cells on one home page. */
data class CellRect(val page: Int, val x: Int, val y: Int, val w: Int = 1, val h: Int = 1) {
    fun overlaps(o: CellRect): Boolean =
        page == o.page && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** Pure placement logic (no Android), so it can be unit-tested. */
object GridPlacement {

    /**
     * First free spot, scanning pages top-left to bottom-right. Spans larger than the grid
     * are clamped to the grid. Returns null only if [maxPages] pages are all full.
     */
    fun findFreeSpot(
        occupied: List<CellRect>,
        cols: Int,
        rows: Int,
        spanX: Int,
        spanY: Int,
        maxPages: Int = 20,
    ): CellRect? {
        val w = min(spanX, cols).coerceAtLeast(1)
        val h = min(spanY, rows).coerceAtLeast(1)
        for (page in 0 until maxPages) {
            for (y in 0..rows - h) for (x in 0..cols - w) {
                val candidate = CellRect(page, x, y, w, h)
                if (occupied.none { it.overlaps(candidate) }) return candidate
            }
        }
        return null
    }

    /** True if [rect] lies inside the grid and overlaps none of [occupied] (exclude the item itself). */
    fun canPlace(occupied: List<CellRect>, rect: CellRect, cols: Int, rows: Int): Boolean =
        rect.x >= 0 && rect.y >= 0 && rect.w >= 1 && rect.h >= 1 &&
            rect.x + rect.w <= cols && rect.y + rect.h <= rows &&
            occupied.none { it.overlaps(rect) }
}
