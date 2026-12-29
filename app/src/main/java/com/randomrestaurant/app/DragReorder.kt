package com.randomrestaurant.app

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lets some items of a LazyColumn be dragged into a new order by a handle. It follows where
 * the dragged item should be on screen, and asks for a move each time it passes the middle
 * of a neighbor.
 */
@Stable
class DragReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val canReorder: (key: Any) -> Boolean,
    private val onStart: () -> Unit,
    private val onMove: (key: Any, target: Any, after: Boolean) -> Unit,
    private val onDrop: () -> Unit,
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    /** Where the top of the dragged item should be, in the list's own coordinates. */
    private var top by mutableFloatStateOf(0f)
    private var job: Job? = null

    private fun item(key: Any?): LazyListItemInfo? =
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** How far to draw the item from its place in the list. */
    fun translation(key: Any): Float =
        if (key == draggingKey) item(key)?.let { top - it.offset } ?: 0f else 0f

    fun start(key: Any) {
        val item = item(key) ?: return
        job?.cancel()
        draggingKey = key
        top = item.offset.toFloat()
        // Starting can change the size of other items; this keeps the dragged one where it is.
        listState.requestScrollToItem(item.index, -item.offset)
        onStart()
        job = scope.launch {
            // Scrolls the list while the item is held near its top or bottom edge.
            while (isActive) {
                withFrameNanos { }
                val size = item(key)?.size ?: continue
                val info = listState.layoutInfo
                val above = info.viewportStartOffset - top
                val below = top + size - info.viewportEndOffset
                val step = when {
                    above > 0 -> -above
                    below > 0 -> below
                    else -> 0f
                }.coerceIn(-MAX_SCROLL_PER_FRAME, MAX_SCROLL_PER_FRAME)
                if (step != 0f && listState.scrollBy(step) != 0f) swapIfPassed()
            }
        }
    }

    fun dragBy(delta: Float) {
        if (draggingKey == null) return
        top += delta
        swapIfPassed()
    }

    fun end() {
        val key = draggingKey ?: return
        job?.cancel()
        onDrop()
        job = scope.launch {
            item(key)?.let { slot ->
                animate(top, slot.offset.toFloat()) { value, _ -> top = value }
            }
            draggingKey = null
        }
    }

    private fun swapIfPassed() {
        val key = draggingKey ?: return
        val item = item(key) ?: return
        val others = listState.layoutInfo.visibleItemsInfo.filter { it.key != key && canReorder(it.key) }
        // A place outside the screen would remove the item, and end the drag with it. The list
        // scrolls when the item is at the edge, so such a place comes into view first.
        val info = listState.layoutInfo
        val passedDown = others.lastOrNull {
            it.index > item.index && top + item.size > it.offset + it.size / 2f &&
                it.offset + it.size - item.size < info.viewportEndOffset
        }
        val passedUp = others.firstOrNull {
            it.index < item.index && top < it.offset + it.size / 2f &&
                it.offset + item.size > info.viewportStartOffset
        }
        val target = passedDown ?: passedUp ?: return
        // Otherwise the list would scroll along with its first visible item when that one moves.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        onMove(key, target.key, target === passedDown)
    }

    private companion object {
        const val MAX_SCROLL_PER_FRAME = 24f
    }
}

@Composable
fun rememberDragReorderState(
    listState: LazyListState,
    canReorder: (key: Any) -> Boolean,
    onStart: () -> Unit,
    onMove: (key: Any, target: Any, after: Boolean) -> Unit,
    onDrop: () -> Unit,
): DragReorderState {
    val scope = rememberCoroutineScope()
    val currentCanReorder by rememberUpdatedState(canReorder)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDrop by rememberUpdatedState(onDrop)
    return remember(listState) {
        DragReorderState(
            listState,
            scope,
            { currentCanReorder(it) },
            { currentOnStart() },
            { key, target, after -> currentOnMove(key, target, after) },
            { currentOnDrop() },
        )
    }
}

/** Dragging this moves the item with [key]. */
fun Modifier.dragHandle(state: DragReorderState, key: Any): Modifier = pointerInput(state, key) {
    detectVerticalDragGestures(
        onDragStart = { state.start(key) },
        onDragEnd = { state.end() },
        onDragCancel = { state.end() },
        onVerticalDrag = { change, amount ->
            change.consume()
            state.dragBy(amount)
        },
    )
}
