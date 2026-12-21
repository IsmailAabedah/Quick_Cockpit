package com.example.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * Returns the scroll offset that places an item at the centre of the list's usable viewport.
 *
 * A null result means the item is too large (or the viewport is not measured), so it should
 * remain start-aligned instead of being forced into an impossible centring position.
 */
internal fun canAdjustLazyListToItemStart(
    currentItemStart: Int,
    desiredItemStart: Int,
    canScrollForward: Boolean,
    canScrollBackward: Boolean
): Boolean = when {
    currentItemStart > desiredItemStart -> canScrollForward
    currentItemStart < desiredItemStart -> canScrollBackward
    else -> true
}

internal fun centeredLazyListScrollOffset(
    itemSize: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int
): Int? {
    val viewportSize = viewportEndOffset - viewportStartOffset
    if (itemSize <= 0 || viewportSize <= 0 || itemSize >= viewportSize) return null

    val desiredItemStart = viewportStartOffset + (viewportSize - itemSize) / 2
    return -desiredItemStart
}

/**
 * Brings the requested lazy item into view, then centres it only when its measured size permits.
 *
 * LazyColumn may clamp the final scroll at the beginning/end of its content. That is intentional:
 * visibility and valid content bounds take priority over an exact centre position.
 */
internal suspend fun LazyListState.animateScrollToItemCenteredWhenPossible(index: Int) {
    if (index < 0) return

    val itemCount = snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    val targetIndex = index.coerceIn(0, itemCount - 1)

    animateScrollToItem(targetIndex)

    val targetItem = snapshotFlow {
        layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    }.filterNotNull().first()

    val targetScrollOffset = centeredLazyListScrollOffset(
        itemSize = targetItem.size,
        viewportStartOffset = layoutInfo.viewportStartOffset,
        viewportEndOffset = layoutInfo.viewportEndOffset
    ) ?: return

    val desiredItemStart = -targetScrollOffset
    val canReachDesiredStart = canAdjustLazyListToItemStart(
        currentItemStart = targetItem.offset,
        desiredItemStart = desiredItemStart,
        canScrollForward = canScrollForward,
        canScrollBackward = canScrollBackward
    )

    // At the content boundaries, centring may be physically impossible. Do not issue
    // an animation toward an unreachable offset; leave the target naturally edge-aligned.
    if (targetScrollOffset != 0 && canReachDesiredStart) {
        animateScrollToItem(targetIndex, scrollOffset = targetScrollOffset)
    }
}
