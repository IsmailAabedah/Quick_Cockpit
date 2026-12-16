package com.example.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Full-window dialog host for text-entry forms on short landscape displays.
 *
 * A full-width dialog must disable decor fitting so its window delivers IME insets to Compose.
 * [DialogProperties] then selects the platform-compatible soft-input mode (adjustResize on
 * Android R and below, adjustNothing on Android S and above). Do not override that mode manually:
 * doing so conflicts with Compose's inset handling. Callers should cap their surface to [maxHeight]
 * and keep long form content scrollable.
 */
@Composable
fun CockpitImeAwareDialog(
    onDismissRequest: () -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}
