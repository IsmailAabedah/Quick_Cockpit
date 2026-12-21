package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LazyListNavigationTest {

    @Test
    fun centresAnItemOnlyWhenItFitsInsideTheUsableViewport() {
        assertEquals(
            -110,
            centeredLazyListScrollOffset(
                itemSize = 80,
                viewportStartOffset = 0,
                viewportEndOffset = 300
            )
        )
    }

    @Test
    fun centresAnItemThatNearlyFillsTheViewportWithoutOvercorrecting() {
        assertEquals(
            -5,
            centeredLazyListScrollOffset(
                itemSize = 290,
                viewportStartOffset = 0,
                viewportEndOffset = 300
            )
        )
    }

    @Test
    fun accountsForTheMeasuredViewportStartOffset() {
        assertEquals(
            -94,
            centeredLazyListScrollOffset(
                itemSize = 80,
                viewportStartOffset = -16,
                viewportEndOffset = 284
            )
        )
    }

    @Test
    fun leavesAnItemThatFillsOrExceedsTheViewportStartAligned() {
        assertNull(centeredLazyListScrollOffset(300, 0, 300))
        assertNull(centeredLazyListScrollOffset(340, 0, 300))
    }

    @Test
    fun declinesToCalculateWithUnmeasuredOrInvalidBounds() {
        assertNull(centeredLazyListScrollOffset(80, 0, 0))
        assertNull(centeredLazyListScrollOffset(0, 0, 300))
    }
}
