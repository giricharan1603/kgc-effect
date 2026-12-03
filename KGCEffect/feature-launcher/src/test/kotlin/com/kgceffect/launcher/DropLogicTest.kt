package com.kgceffect.launcher

import com.kgceffect.storage.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DropLogicTest {
    private fun app(id: Long, x: Int, y: Int) = Occupant(id, ItemType.APP, CellRect(0, x, y))
    private fun folder(id: Long, x: Int, y: Int) = Occupant(id, ItemType.FOLDER, CellRect(0, x, y))
    private fun widget(id: Long, x: Int, y: Int, w: Int, h: Int) = Occupant(id, ItemType.WIDGET, CellRect(0, x, y, w, h))

    private fun drop(type: String, sx: Int, sy: Int, others: List<Occupant>, x: Int, y: Int, id: Long = 99) =
        DropLogic.resolveOnGrid(id, type, sx, sy, others, 0, x, y, cols = 4, rows = 5)

    @Test fun emptyCellMoves() {
        assertEquals(DropResult.Move(0, 2, 3), drop(ItemType.APP, 1, 1, listOf(app(1, 0, 0)), 2, 3))
    }

    @Test fun appOnAppMakesFolder() {
        assertEquals(DropResult.MakeFolder(1), drop(ItemType.APP, 1, 1, listOf(app(1, 2, 2)), 2, 2))
    }

    @Test fun appOnFolderGoesInside() {
        assertEquals(DropResult.IntoFolder(5), drop(ItemType.APP, 1, 1, listOf(folder(5, 1, 1)), 1, 1))
    }

    @Test fun widgetOnAppIsRejected() {
        assertEquals(DropResult.Reject, drop(ItemType.WIDGET, 2, 2, listOf(app(1, 1, 1)), 1, 1))
    }

    @Test fun folderOnAppIsRejected() {
        assertEquals(DropResult.Reject, drop(ItemType.FOLDER, 1, 1, listOf(app(1, 1, 1)), 1, 1))
    }

    @Test fun appOnWidgetIsRejected() {
        assertEquals(DropResult.Reject, drop(ItemType.APP, 1, 1, listOf(widget(7, 0, 0, 2, 2)), 1, 1))
    }

    @Test fun dropOnSelfIsAMove() {
        assertEquals(DropResult.Move(0, 1, 1), drop(ItemType.APP, 1, 1, listOf(app(99, 1, 1)), 1, 1))
    }

    @Test fun widgetClampsInsideGrid() {
        // Wants x=3 but is 2 wide on a 4-column grid -> shifted to x=2.
        assertEquals(DropResult.Move(0, 2, 0), drop(ItemType.WIDGET, 2, 2, emptyList(), 3, 0))
    }

    @Test fun widgetCanMoveOverItself() {
        assertEquals(DropResult.Move(0, 1, 0), drop(ItemType.WIDGET, 2, 2, listOf(widget(99, 0, 0, 2, 2)), 1, 0))
    }

    @Test fun dockIndexClamps() {
        assertEquals(0, DropLogic.dockIndex(-50f, 0f, 400f, 4))
        assertEquals(3, DropLogic.dockIndex(900f, 0f, 400f, 4))
        assertEquals(1, DropLogic.dockIndex(150f, 0f, 400f, 4))
    }

    @Test fun canPlaceChecksBoundsAndOverlap() {
        val others = listOf(CellRect(0, 0, 0, 2, 2))
        assertTrue(GridPlacement.canPlace(others, CellRect(0, 2, 0, 2, 2), 4, 5))
        assertFalse(GridPlacement.canPlace(others, CellRect(0, 1, 1, 2, 2), 4, 5))
        assertFalse(GridPlacement.canPlace(others, CellRect(0, 3, 0, 2, 2), 4, 5))
    }
}
