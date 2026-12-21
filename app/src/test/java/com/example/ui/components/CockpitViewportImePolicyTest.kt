package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CockpitViewportImePolicyTest {

    @Test
    fun imeInsetRestoresThePreKeyboardReferenceHeight() {
        assertEquals(
            400f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 250f,
                imeBottomInsetDp = 150f
            ),
            0.01f
        )
    }

    @Test
    fun hiddenImeLeavesTheMeasuredViewportHeightUnchanged() {
        assertEquals(
            340f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 340f,
                imeBottomInsetDp = 0f
            ),
            0.01f
        )
    }

    @Test
    fun invalidNegativeImeInsetCannotShrinkTheReferenceHeight() {
        assertEquals(
            300f,
            resolveImeStableViewportHeightDp(
                availableHeightDp = 300f,
                imeBottomInsetDp = -24f
            ),
            0.01f
        )
    }
}
