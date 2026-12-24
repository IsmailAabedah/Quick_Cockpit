package com.example.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

@Stable
internal class CockpitModalEntry(
    val id: Any,
    initialOnDismiss: () -> Unit,
    initialContent: @Composable BoxWithConstraintsScope.() -> Unit
) {
    var onDismiss by mutableStateOf(initialOnDismiss)
    var content by mutableStateOf(initialContent)
}

@Stable
class CockpitModalHostState {
    internal val entries = mutableStateListOf<CockpitModalEntry>()

    internal val activeEntry: CockpitModalEntry?
        get() = entries.lastOrNull()

    val hasActiveModal: Boolean
        get() = entries.isNotEmpty()

    internal fun attach(entry: CockpitModalEntry) {
        if (entries.none { it.id === entry.id }) {
            entries.add(entry)
        }
    }

    internal fun detach(entry: CockpitModalEntry) {
        entries.removeAll { it.id === entry.id }
    }
}

val LocalCockpitModalHost = staticCompositionLocalOf<CockpitModalHostState?> { null }

/**
 * In-window modal overlay host mounted inside [com.example.CockpitRoot].
 *
 * Rendering text-entry forms inside the Activity's own window avoids separate Dialog-window
 * focus transfers, soft-input mode conflicts, and double IME inset subtraction on compact
 * landscape head units (952x600).
 */
@Composable
fun CockpitModalOverlayHost(
    state: CockpitModalHostState,
    modifier: Modifier = Modifier
) {
    val active = state.activeEntry ?: return

    BackHandler(enabled = true) {
        active.onDismiss()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .testTag("cockpit_modal_scrim")
                .pointerInput(active) {
                    detectTapGestures { active.onDismiss() }
                }
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.pointerInput(active) {
                    detectTapGestures { }
                },
                contentAlignment = Alignment.Center
            ) {
                active.content(this@BoxWithConstraints)
            }
        }
    }
}

/**
 * Shared IME-safe modal host for data-entry forms on short landscape head-unit screens.
 *
 * When mounted under [CockpitModalOverlayHost] (the normal launcher Activity path), it renders
 * inside the Activity's single stable window with live `safeDrawing` (including IME) bounds.
 * When a screen is composed standalone (for example in isolated tests or previews without
 * [CockpitModalOverlayHost]), it falls back to a [Dialog] configured safely per Android API level.
 */
@Composable
fun CockpitImeAwareDialog(
    onDismissRequest: () -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    CockpitImeAwareDialog(
        onDismissRequest = onDismissRequest,
        useHostOverlay = true,
        content = content
    )
}

@Composable
fun CockpitImeAwareDialog(
    onDismissRequest: () -> Unit,
    useHostOverlay: Boolean,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    val modalHost = if (useHostOverlay) LocalCockpitModalHost.current else null
    if (modalHost != null) {
        val currentOnDismiss by rememberUpdatedState(onDismissRequest)
        val currentContent by rememberUpdatedState(content)
        val entry = remember(modalHost) {
            CockpitModalEntry(
                id = Any(),
                initialOnDismiss = { currentOnDismiss() },
                initialContent = { currentContent() }
            )
        }
        DisposableEffect(modalHost, entry) {
            modalHost.attach(entry)
            onDispose {
                modalHost.detach(entry)
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            if (dialogWindow != null) {
                val desiredAdjust = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                } else {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                val currentMode = dialogWindow.attributes.softInputMode
                if ((currentMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) != desiredAdjust) {
                    val preservedBits = currentMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()
                    dialogWindow.setSoftInputMode(preservedBits or desiredAdjust)
                }
            }
            onDispose {}
        }

        // On Android R and below, ADJUST_RESIZE already shrinks the dialog window; only apply
        // explicit imePadding on Android S+ where ADJUST_NOTHING leaves IME inset handling to Compose.
        val insetModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        } else {
            // The dialog window already resizes above the IME on API 23–30. Applying
            // imePadding here as well subtracts the keyboard height twice on legacy units.
            Modifier.fillMaxSize().statusBarsPadding()
        }

        BoxWithConstraints(
            modifier = insetModifier,
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}
