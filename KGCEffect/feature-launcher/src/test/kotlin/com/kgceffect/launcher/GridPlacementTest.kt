package com.kgceffect.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GridPlacementTest {

    private val cols = 4
    private val rows = 5

    @Test
    fun emptyGridPlacesAtTopLeft() {
        val spot = GridPlacement.findFreeSpot(emptyList(), cols, rows, 1, 1)
        assertEquals(CellRect(0, 0, 0, 1, 1), spot)
    }

    @Test
    fun widgetsAreSkippedByTheirFullSize() {
        // Default seed: clock 2x2 at (0,0) and battery 2x2 at (2,0).
        val occupied = listOf(CellRect(0, 0, 0, 2, 2), CellRect(0, 2, 0, 2, 2))
        val spot = GridPlacement.findFreeSpot(occupied, cols, rows, 1, 1)
        assertEquals(CellRect(0, 0, 2, 1, 1), spot)
    }

    @Test
    fun wideWidgetNeedsAFullFreeRectangle() {
        val occupied = listOf(CellRect(0, 0, 0, 2, 2), CellRect(0, 2, 0, 2, 2))
        val spot = GridPlacement.findFreeSpot(occupied, cols, rows, cols, 2)
        assertEquals(CellRect(0, 0, 2, 4, 2), spot)
    }

    @Test
    fun oneBlockedCellForcesWidgetToTheNextRowOrPage() {
        val occupied = listOf(CellRect(0, 3, 2)) // single app at the end of row 2
        val spot = GridPlacement.findFreeSpot(occupied, cols, rows, cols, 1)
        assertEquals(CellRect(0, 0, 0, 4, 1), spot) // row 0 is free, so it lands there
        val full = (0 until rows).map { CellRect(0, 0, it, cols, 1) }
        val next = GridPlacement.findFreeSpot(full, cols, rows, 1, 1)
        assertEquals(1, next?.page)
    }

    @Test
    fun spansLargerThanTheGridAreClamped() {
        val spot = GridPlacement.findFreeSpot(emptyList(), 3, 3, 9, 9)
        assertEquals(CellRect(0, 0, 0, 3, 3), spot)
    }

    @Test
    fun returnsNullWhenEveryPageIsFull() {
        val pages = 2
        val occupied = (0 until pages).map { CellRect(it, 0, 0, cols, rows) }
        assertNull(GridPlacement.findFreeSpot(occupied, cols, rows, 1, 1, maxPages = pages))
        assertNotNull(GridPlacement.findFreeSpot(occupied, cols, rows, 1, 1, maxPages = pages + 1))
    }

    @Test
    fun overlapDetectionIgnoresOtherPagesAndTouchingEdges() {
        assertEquals(false, CellRect(0, 0, 0, 2, 2).overlaps(CellRect(1, 0, 0, 2, 2)))
        assertEquals(false, CellRect(0, 0, 0, 2, 2).overlaps(CellRect(0, 2, 0, 2, 2)))
        assertEquals(true, CellRect(0, 0, 0, 2, 2).overlaps(CellRect(0, 1, 1, 1, 1)))
    }
}
