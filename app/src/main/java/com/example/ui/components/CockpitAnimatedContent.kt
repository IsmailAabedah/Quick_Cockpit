package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Shared, restrained transition for launcher screens and section changes.
 * The short fade keeps motion readable on the compact head-unit display.
 */
@Composable
fun <T> CockpitAnimatedContent(
    targetState: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(220)) + slideInHorizontally(initialOffsetX = { it / 22 })) togetherWith
                (fadeOut(tween(160)) + slideOutHorizontally(targetOffsetX = { -it / 28 }))
        },
        label = "cockpit_soft_transition"
    ) { state ->
        content(state)
    }
}
