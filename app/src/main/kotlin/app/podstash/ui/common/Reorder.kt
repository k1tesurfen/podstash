package app.podstash.ui.common

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/**
 * Drag-to-reorder for a LazyColumn (Up Next). The dragged row follows the finger; it swaps with the row under its
 * centre. [onMove] reorders the caller's in-memory list; [onDrop] persists the final order.
 */
@Stable
class ListReorderState(
    private val list: LazyListState,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val onDrop: () -> Unit,
) {
    var draggingIndex by mutableStateOf<Int?>(null)
        private set
    var offsetY by mutableFloatStateOf(0f)
        private set

    fun start(index: Int) {
        draggingIndex = index
        offsetY = 0f
    }

    fun drag(dy: Float) {
        val index = draggingIndex ?: return
        offsetY += dy
        val items = list.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.index == index } ?: return
        val center = current.offset + offsetY + current.size / 2
        val target =
            items.firstOrNull { it.index != index && center.toInt() in it.offset..(it.offset + it.size) && it.key != HEADER_KEY } ?: return
        onMove(index, target.index)
        offsetY += current.offset - target.offset
        draggingIndex = target.index
    }

    fun end() {
        if (draggingIndex != null) onDrop()
        draggingIndex = null
        offsetY = 0f
    }

    companion object {
        const val HEADER_KEY = "header"
    }
}

/** Drag-and-drop for the library grid (sort = Drag & drop): long-press a tile, move it, drop. */
@Stable
class GridReorderState(
    private val grid: LazyGridState,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val onDrop: () -> Unit,
) {
    var draggingIndex by mutableStateOf<Int?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    fun start(index: Int) {
        draggingIndex = index
        offset = Offset.Zero
    }

    fun drag(delta: Offset) {
        val index = draggingIndex ?: return
        offset += delta
        val items = grid.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.index == index } ?: return
        val cx = current.offset.x + offset.x + current.size.width / 2
        val cy = current.offset.y + offset.y + current.size.height / 2
        val target =
            items.firstOrNull {
                it.index != index && cx.toInt() in it.offset.x..(it.offset.x + it.size.width) &&
                    cy.toInt() in it.offset.y..(it.offset.y + it.size.height)
            } ?: return
        onMove(index, target.index)
        offset += Offset((current.offset.x - target.offset.x).toFloat(), (current.offset.y - target.offset.y).toFloat())
        draggingIndex = target.index
    }

    fun end() {
        if (draggingIndex != null) onDrop()
        draggingIndex = null
        offset = Offset.Zero
    }
}
