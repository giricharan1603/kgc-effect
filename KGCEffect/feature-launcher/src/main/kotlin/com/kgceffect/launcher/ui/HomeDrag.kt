package com.kgceffect.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import com.kgceffect.launcher.CellRect
import com.kgceffect.launcher.DropLogic
import com.kgceffect.launcher.DropResult
import com.kgceffect.launcher.HomeCell
import com.kgceffect.launcher.Occupant
import com.kgceffect.storage.ItemType
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** What is under the finger when a long-press fires. */
internal sealed interface LongPressHit {
    data class Item(val cell: HomeCell, val topLeft: Offset, val size: Size, val fromDock: Boolean) : LongPressHit
    data object EmptyHome : LongPressHit
    data object NoTarget : LongPressHit
}

/** An item being carried. All positions are in the home screen's own coordinate space. */
internal data class DragUi(
    val cell: HomeCell,
    val pointer: Offset,
    /** Where the finger first lifted the item. */
    val start: Offset,
    /** Finger position minus the item's top-left corner when it was picked up. */
    val grab: Offset,
    val size: Size,
    val fromDock: Boolean,
    /** False until the finger has really travelled; a long-press-and-release opens the menu instead. */
    val moved: Boolean = false,
)

internal data class DropPreview(val result: DropResult, val rect: Rect?)

/**
 * Where things are on screen right now. Updated from composition (see HomeScreen) and read by
 * the gesture handler, so the handler always sees the latest layout without being restarted.
 */
internal class HomeGeometry {
    var pager: Rect = Rect.Zero
    var dock: Rect = Rect.Zero
    var cols = 4
    var rows = 5
    var page = 0
    var pagePadPx = 0f
    var dockPadPx = 0f
    var dockIconPx = 0f
    var homeCells: List<HomeCell> = emptyList()
    var dockCells: List<HomeCell> = emptyList()
    var pagerBusy = false

    private val gridLeft get() = pager.left + pagePadPx
    private val gridTop get() = pager.top + pagePadPx
    private val cellW get() = (pager.width - 2 * pagePadPx) / cols
    private val cellH get() = (pager.height - 2 * pagePadPx) / rows

    private fun spanOf(c: HomeCell): Pair<Int, Int> =
        c.item.spanX.coerceAtMost((cols - c.item.cellX).coerceAtLeast(1)).coerceAtLeast(1) to
            c.item.spanY.coerceAtMost((rows - c.item.cellY).coerceAtLeast(1)).coerceAtLeast(1)

    fun hit(p: Offset): LongPressHit {
        if (dock.contains(p)) {
            val list = dockCells.sortedBy { it.item.cellX }
            if (list.isEmpty()) return LongPressHit.NoTarget
            val inner = dock.width - 2 * dockPadPx
            val slot = inner / list.size
            val idx = floor((p.x - dock.left - dockPadPx) / slot).toInt().coerceIn(0, list.size - 1)
            val cx = dock.left + dockPadPx + slot * (idx + 0.5f)
            val tl = Offset(cx - dockIconPx / 2f, dock.center.y - dockIconPx / 2f)
            return LongPressHit.Item(list[idx], tl, Size(dockIconPx, dockIconPx), fromDock = true)
        }
        if (pager.contains(p)) {
            val cx = floor((p.x - gridLeft) / cellW).toInt()
            val cy = floor((p.y - gridTop) / cellH).toInt()
            if (cx !in 0 until cols || cy !in 0 until rows) return LongPressHit.EmptyHome
            val found = homeCells.firstOrNull { c ->
                val (w, h) = spanOf(c)
                c.item.page == page && cx in c.item.cellX until c.item.cellX + w && cy in c.item.cellY until c.item.cellY + h
            } ?: return LongPressHit.EmptyHome
            val (w, h) = spanOf(found)
            return LongPressHit.Item(
                found,
                Offset(gridLeft + cellW * found.item.cellX, gridTop + cellH * found.item.cellY),
                Size(cellW * w, cellH * h),
                fromDock = false,
            )
        }
        return LongPressHit.NoTarget
    }

    private fun cellRect(x: Int, y: Int, w: Int, h: Int) =
        Rect(gridLeft + cellW * x, gridTop + cellH * y, gridLeft + cellW * (x + w), gridTop + cellH * (y + h))

    /** What would happen if the finger lifted right now, and which rectangle to highlight. */
    fun preview(d: DragUi): DropPreview {
        if (pagerBusy) return DropPreview(DropResult.Reject, null)
        val item = d.cell.item
        val p = d.pointer

        if (dock.contains(p)) {
            if (item.type != ItemType.APP) return DropPreview(DropResult.Reject, null)
            val others = dockCells.filter { it.item.id != item.id }
            if (others.size >= 5) return DropPreview(DropResult.Reject, null)
            val idx = DropLogic.dockIndex(p.x, dock.left + dockPadPx, dock.width - 2 * dockPadPx, others.size + 1)
            return DropPreview(DropResult.ToDock(idx), dock)
        }

        if (pager.contains(p)) {
            val left = p.x - d.grab.x
            val top = p.y - d.grab.y
            val wantX = ((left - gridLeft) / cellW).roundToInt()
            val wantY = ((top - gridTop) / cellH).roundToInt()
            val others = homeCells
                .filter { it.item.id != item.id && it.item.page == page }
                .map { c ->
                    val (w, h) = spanOf(c)
                    Occupant(c.item.id, c.item.type, CellRect(page, c.item.cellX, c.item.cellY, w, h))
                }
            val result = DropLogic.resolveOnGrid(
                draggedId = item.id, draggedType = item.type,
                spanX = item.spanX, spanY = item.spanY,
                others = others, page = page, wantX = wantX, wantY = wantY, cols = cols, rows = rows,
            )
            val rect = when (result) {
                is DropResult.Move -> cellRect(result.x, result.y, min(item.spanX, cols), min(item.spanY, rows))
                is DropResult.MakeFolder -> others.firstOrNull { it.id == result.targetId }?.rect?.let { cellRect(it.x, it.y, it.w, it.h) }
                is DropResult.IntoFolder -> others.firstOrNull { it.id == result.folderId }?.rect?.let { cellRect(it.x, it.y, it.w, it.h) }
                else -> null
            }
            return DropPreview(result, rect)
        }
        return DropPreview(DropResult.Reject, null)
    }

    /** -1 near the left screen edge, +1 near the right edge, else 0. Used to flip pages mid-drag. */
    fun edgeOf(p: Offset, edgePx: Float): Int = when {
        p.y < pager.top || p.y > dock.top -> 0
        p.x < pager.left + edgePx -> -1
        p.x > pager.right - edgePx -> 1
        else -> 0
    }
}

/**
 * Callbacks the gesture handler calls. The handler is created once, so these are plain
 * mutable fields that HomeScreen refreshes on every composition; the handler always calls
 * the latest version.
 */
internal class HomeDragCallbacks {
    var active: () -> Boolean = { false }
    var hit: (Offset) -> LongPressHit = { LongPressHit.NoTarget }
    var onLift: (LongPressHit.Item, Offset) -> Unit = { _, _ -> }
    var onEmptyLongPress: () -> Unit = {}
    var onMove: (Offset) -> Unit = {}
    var onDrop: (Offset) -> Unit = {}
    var onCancel: () -> Unit = {}
}

/**
 * One gesture handler for the whole home screen (so a drag survives page changes):
 * press and hold on an icon/widget lifts it; moving carries it; lifting the finger drops it.
 * Holding on empty space reports [onEmptyLongPress]. Plain taps and swipes are left alone.
 *
 * It watches events in the Initial pass (before the icons see them) and only starts
 * consuming once the long-press has fired, so ordinary taps, scrolls and the pull-down
 * gestures keep working exactly as before.
 */
internal fun Modifier.homeLongPressDrag(cb: HomeDragCallbacks): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!cb.active()) return@awaitEachGesture
        val target = cb.hit(down.position)
        if (target is LongPressHit.NoTarget) return@awaitEachGesture

        val slop = viewConfiguration.touchSlop
        val longPressed = try {
            withTimeout<Boolean>(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    if (ev.changes.size > 1) return@withTimeout false
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeout false
                    if (!c.pressed || (c.position - down.position).getDistance() > slop) return@withTimeout false
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }
        } catch (_: PointerEventTimeoutCancellationException) {
            true
        }
        if (!longPressed) return@awaitEachGesture

        when (target) {
            is LongPressHit.EmptyHome -> cb.onEmptyLongPress()
            is LongPressHit.Item -> {
                cb.onLift(target, down.position)
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null) { cb.onCancel(); break }
                    ev.changes.forEach { it.consume() }
                    if (!c.pressed) { cb.onDrop(c.position); break }
                    cb.onMove(c.position)
                }
            }
            else -> Unit
        }
    }
}
