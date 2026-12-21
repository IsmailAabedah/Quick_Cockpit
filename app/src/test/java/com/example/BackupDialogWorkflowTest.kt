package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.backup.BackupMessageKind
import com.example.data.backup.BackupOperation
import com.example.data.backup.BackupUiState
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.screens.BackupManagerDialog
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class BackupDialogWorkflowTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    // Exercise the same in-window modal host used by MainActivity: the browser, save progress,
    // and final result must remain stages of one modal instead of stacking Android Dialog windows.
    @Test
    fun directFileSaveKeepsOneDialogOpenThroughProgressAndResult() {
        val backupState = mutableStateOf(
            BackupUiState(availableModuleIds = listOf("settings"))
        )
        val selectedFile = AtomicReference<File?>(null)
        val dismissed = AtomicReference(false)

        composeTestRule.setContent {
            val modalHost = remember { CockpitModalHostState() }
            CompositionLocalProvider(LocalCockpitModalHost provides modalHost) {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        BackupManagerDialog(
                            settings = LauncherSettings(),
                            state = backupState.value,
                            onDismiss = { dismissed.set(true) },
                            onCreateBackup = {},
                            onChooseRestore = {},
                            onConfirmRestore = {},
                            onCancelRestorePreview = {},
                            onChooseFolder = {},
                            onToggleAutoBackup = {},
                            onSetRetention = {},
                            onDismissMessage = {
                                backupState.value = backupState.value.copy(
                                    message = null,
                                    messageKind = null
                                )
                            },
                            usesDirectBrowser = true,
                            onCreateBackupFile = { file, _ ->
                                selectedFile.set(file)
                                backupState.value = backupState.value.copy(
                                    isBusy = true,
                                    operation = BackupOperation.CREATE_BACKUP,
                                    message = null,
                                    messageKind = null
                                )
                            },
                            onPreviewRestoreFile = {},
                            onChooseBackupLocation = {}
                        )
                        CockpitModalOverlayHost(state = modalHost)
                    }
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodesWithTag("backup_dialog_root").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("backup_dialog_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_create_action").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodesWithTag("backup_browser_root").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithTag("backup_dialog_root").assertCountEquals(1)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithTag("backup_new_folder_toggle").assertIsEnabled()
            }.isSuccess
        }
        composeTestRule.onNodeWithTag("backup_new_folder_toggle").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("backup_new_folder_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_new_folder_toggle").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithTag("backup_save_here").assertIsEnabled()
            }.isSuccess
        }
        composeTestRule.onNodeWithTag("backup_save_here").assertIsEnabled().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            selectedFile.get() != null &&
                composeTestRule.onAllNodesWithTag("backup_status_panel").fetchSemanticsNodes().isNotEmpty()
        }
        assertNotNull(selectedFile.get())
        composeTestRule.onNodeWithTag("backup_dialog_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_browser_root").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("backup_dialog_root").assertCountEquals(1)
        composeTestRule.onNodeWithText("جارٍ إنشاء النسخة والتحقق منها…").assertIsDisplayed()
        composeTestRule.onNodeWithText("رجوع").assertIsNotEnabled()

        // Completion feedback must replace progress in the fixed footer without closing the modal.
        composeTestRule.runOnUiThread {
            backupState.value = backupState.value.copy(
                isBusy = false,
                operation = null,
                message = "تم إنشاء النسخة والتحقق منها (0)",
                messageKind = BackupMessageKind.SUCCESS
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodesWithText("تم إنشاء النسخة والتحقق منها (0)")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("backup_browser_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_dialog_root").assertIsDisplayed()
        composeTestRule.onNodeWithText("تم").assertIsDisplayed().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            composeTestRule.onAllNodesWithTag("backup_create_action").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithTag("backup_dialog_root").assertCountEquals(1)
        composeTestRule.onNodeWithText("تم إنشاء النسخة والتحقق منها (0)").assertIsDisplayed()
        assertTrue(!dismissed.get())
    }
}
