package com.kgceffect.launcher

import com.kgceffect.storage.ItemType
import kotlin.math.min

/** One thing already sitting on a home page. */
data class Occupant(val id: Long, val type: String, val rect: CellRect)

/** What happens when a dragged item is released. */
sealed interface DropResult {
    data class Move(val page: Int, val x: Int, val y: Int) : DropResult
    /** Dropped an app onto another app: make a folder holding both. */
    data class MakeFolder(val targetId: Long) : DropResult
    /** Dropped an app onto a folder. */
    data class IntoFolder(val folderId: Long) : DropResult
    data class ToDock(val index: Int) : DropResult
    data object Reject : DropResult
}

/** Pure drop rules (no Android), unit-tested. */
object DropLogic {

    /**
     * @param wantX/wantY the grid cell the dragged item's top-left corner is nearest to.
     * @param others everything on [page] (the dragged item itself is ignored if present).
     */
    fun resolveOnGrid(
        draggedId: Long,
        draggedType: String,
        spanX: Int,
        spanY: Int,
        others: List<Occupant>,
        page: Int,
        wantX: Int,
        wantY: Int,
        cols: Int,
        rows: Int,
    ): DropResult {
        val w = min(spanX, cols).coerceAtLeast(1)
        val h = min(spanY, rows).coerceAtLeast(1)
        val x = wantX.coerceIn(0, cols - w)
        val y = wantY.coerceIn(0, rows - h)
        val candidate = CellRect(page, x, y, w, h)
        val hits = others.filter { it.id != draggedId && it.rect.overlaps(candidate) }
        if (hits.isEmpty()) return DropResult.Move(page, x, y)

        val single = hits.singleOrNull()
        if (single != null && w == 1 && h == 1 && draggedType == ItemType.APP &&
            single.rect.w == 1 && single.rect.h == 1
        ) {
            when (single.type) {
                ItemType.APP -> return DropResult.MakeFolder(single.id)
                ItemType.FOLDER -> return DropResult.IntoFolder(single.id)
            }
        }
        return DropResult.Reject
    }

    /** Which dock slot a drop at [x] lands in, given [slots] icons after the drop. */
    fun dockIndex(x: Float, left: Float, width: Float, slots: Int): Int {
        if (slots <= 1 || width <= 0f) return 0
        return ((x - left) / (width / slots)).toInt().coerceIn(0, slots - 1)
    }
}
