package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupFileBrowserMode
import com.example.data.backup.BackupLocation
import com.example.data.backup.BackupMessageKind
import com.example.data.backup.BackupOperation
import com.example.data.backup.BackupPreview
import com.example.data.backup.BackupUiState
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitImeAwareDialog
import com.example.ui.touch.rememberTouchFeedbackCheckedChange
import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupManagerDialog(
    settings: LauncherSettings,
    state: BackupUiState,
    onDismiss: () -> Unit,
    onCreateBackup: (Set<String>) -> Unit,
    onChooseRestore: () -> Unit,
    onConfirmRestore: (Set<String>) -> Unit,
    onCancelRestorePreview: () -> Unit,
    onChooseFolder: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onSetRetention: (Int) -> Unit,
    onDismissMessage: () -> Unit,
    usesDirectBrowser: Boolean,
    onCreateBackupFile: (File, Set<String>) -> Unit,
    onPreviewRestoreFile: (File) -> Unit,
    onChooseBackupLocation: (BackupLocation) -> Unit
) {
    val language = settings.language
    var browserMode by remember { mutableStateOf<BackupFileBrowserMode?>(null) }
    var browserPreparing by remember { mutableStateOf(false) }
    var selectedBackup by remember(state.availableModuleIds) {
        mutableStateOf(state.availableModuleIds.toSet())
    }
    var selectedRestore by remember(state.preview?.archiveId) {
        mutableStateOf(state.preview?.moduleInfos?.map { it.id }?.toSet() ?: emptySet())
    }
    var showRestoreConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(browserMode) {
        if (browserMode != null && state.message != null && !state.isBusy) {
            onDismissMessage()
        }
    }
    LaunchedEffect(state.preview?.archiveId) {
        if (state.preview != null && browserMode == BackupFileBrowserMode.RESTORE_FILE) {
            browserMode = null
        }
        if (state.preview == null) showRestoreConfirmation = false
    }

    fun navigateBack() {
        if (state.isBusy || browserPreparing) return
        when {
            browserMode != null -> browserMode = null
            state.preview != null -> {
                showRestoreConfirmation = false
                onCancelRestorePreview()
            }
            else -> onDismiss()
        }
    }

    CockpitImeAwareDialog(
        onDismissRequest = { navigateBack() }
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val dialogMaxHeight = (maxHeight - 20.dp).coerceAtLeast(0.dp).coerceAtMost(366.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .widthIn(max = 610.dp)
                    .heightIn(max = dialogMaxHeight)
                    .testTag("backup_dialog_root"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 8.dp,
                shadowElevation = 12.dp
            ) {
                if (browserMode != null) {
                    BackupFileBrowserContent(
                        mode = requireNotNull(browserMode),
                        settings = settings,
                        state = state,
                        modifier = Modifier.fillMaxWidth().heightIn(max = dialogMaxHeight),
                        onBack = ::navigateBack,
                        onFileSelected = { file ->
                            when (browserMode) {
                                BackupFileBrowserMode.SAVE_FILE -> onCreateBackupFile(file, selectedBackup)
                                BackupFileBrowserMode.RESTORE_FILE -> onPreviewRestoreFile(file)
                                BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER, null -> Unit
                            }
                        },
                        onFolderSelected = onChooseBackupLocation,
                        onDismissOperationMessage = onDismissMessage,
                        onPreparationBusyChange = { browserPreparing = it }
                    )
                } else {
                    BackupManagerPanel(
                        settings = settings,
                        state = state,
                        selectedBackup = selectedBackup,
                        selectedRestore = selectedRestore,
                        showRestoreConfirmation = showRestoreConfirmation,
                        onSelectedBackupChange = { selectedBackup = it },
                        onSelectedRestoreChange = { selectedRestore = it },
                        onShowRestoreConfirmation = { showRestoreConfirmation = it },
                        onDismiss = onDismiss,
                        onCreateBackup = {
                            if (selectedBackup.isNotEmpty()) {
                                if (usesDirectBrowser) {
                                    browserMode = BackupFileBrowserMode.SAVE_FILE
                                } else {
                                    onCreateBackup(selectedBackup)
                                }
                            }
                        },
                        onChooseRestore = {
                            if (usesDirectBrowser) {
                                browserMode = BackupFileBrowserMode.RESTORE_FILE
                            } else {
                                onChooseRestore()
                            }
                        },
                        onChooseFolder = {
                            if (usesDirectBrowser) {
                                browserMode = BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER
                            } else {
                                onChooseFolder()
                            }
                        },
                        onConfirmRestore = { onConfirmRestore(selectedRestore) },
                        onCancelRestorePreview = onCancelRestorePreview,
                        onToggleAutoBackup = onToggleAutoBackup,
                        onSetRetention = onSetRetention,
                        onDismissMessage = onDismissMessage,
                        dialogMaxHeight = dialogMaxHeight
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupManagerPanel(
    settings: LauncherSettings,
    state: BackupUiState,
    selectedBackup: Set<String>,
    selectedRestore: Set<String>,
    showRestoreConfirmation: Boolean,
    onSelectedBackupChange: (Set<String>) -> Unit,
    onSelectedRestoreChange: (Set<String>) -> Unit,
    onShowRestoreConfirmation: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onCreateBackup: () -> Unit,
    onChooseRestore: () -> Unit,
    onChooseFolder: () -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestorePreview: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onSetRetention: (Int) -> Unit,
    onDismissMessage: () -> Unit,
    dialogMaxHeight: androidx.compose.ui.unit.Dp
) {
    val language = settings.language
    fun text(ar: String, en: String, fa: String = ar): String = localizedBackupText(language, ar, en, fa)
    val preview = state.preview

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = dialogMaxHeight)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = if (preview == null) {
                        text("النسخ الاحتياطي والاستعادة", "Backup and restore", "پشتیبان‌گیری و بازیابی")
                    } else {
                        text("معاينة النسخة الاحتياطية", "Backup preview", "پیش‌نمایش نسخه پشتیبان")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (preview == null) {
                        text("إدارة النسخ اليدوية والتلقائية", "Manage manual and automatic backups", "مدیریت پشتیبان‌گیری دستی و خودکار")
                    } else {
                        text("راجع المحتويات قبل استبدال البيانات الحالية", "Review its contents before replacing current data", "پیش از جایگزینی داده‌های فعلی، محتویات را بررسی کنید")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                enabled = !state.isBusy,
                modifier = Modifier.size(38.dp).testTag("backup_dialog_close")
            ) {
                Icon(Icons.Filled.Close, contentDescription = text("إغلاق", "Close", "بستن"))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (preview == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCreateBackup,
                        enabled = !state.isBusy && selectedBackup.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = 42.dp).testTag("backup_create_action"),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) {
                        Text(text("إنشاء نسخة", "Create backup", "ایجاد نسخه"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onChooseRestore,
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 42.dp).testTag("backup_restore_action"),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) {
                        Text(text("اختيار ملف للاستعادة", "Choose restore file", "انتخاب فایل بازیابی"), maxLines = 1)
                    }
                }

                SectionCaption(text("البيانات التي ستُحفظ", "Data included in the backup", "داده‌های داخل نسخه پشتیبان"))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(
                        text(
                            "تنبيه: الأرشيف غير مشفر. قد يحتوي على أرقام هواتف ومواقع وروابط خاصة. لا تُنقل ملفات الخلفية المخصصة أو صلاحيات أندرويد.",
                            "Privacy: the archive is not encrypted. It may contain phone numbers, locations and private links. Custom background files and Android permission grants are not portable.",
                            "توجه: بایگانی رمزگذاری نشده است و ممکن است شامل شماره تلفن، موقعیت مکانی و پیوندهای خصوصی باشد. فایل‌های پس‌زمینه و مجوزهای Android منتقل نمی‌شوند."
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedBackup.size} / ${state.availableModuleIds.size} " + text("وحدة محددة", "modules selected", "بخش انتخاب‌شده"),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { onSelectedBackupChange(state.availableModuleIds.toSet()) },
                        enabled = !state.isBusy,
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) {
                        Text(text("تحديد الكل", "Select all", "انتخاب همه"))
                    }
                    TextButton(
                        onClick = { onSelectedBackupChange(emptySet()) },
                        enabled = !state.isBusy,
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) {
                        Text(text("إلغاء", "Clear", "پاک کردن"))
                    }
                }

                state.availableModuleIds.forEach { id ->
                    val checked = id in selectedBackup
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (checked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.3f)
                            )
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = !state.isBusy,
                            onCheckedChange = { value ->
                                onSelectedBackupChange(if (value) selectedBackup + id else selectedBackup - id)
                            },
                            interactionSource = rememberTouchFeedbackInteractionSource(),
                            modifier = Modifier.size(34.dp).testTag("backup_module_$id")
                        )
                        Text(
                            backupModuleLabel(id, language),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                SectionCaption(text("النسخ التلقائي", "Automatic backup", "پشتیبان‌گیری خودکار"))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                !state.hasDestination -> text("لم يتم تحديد مجلد بعد", "No folder selected yet", "هنوز پوشه‌ای انتخاب نشده است")
                                state.destinationAvailable -> text("المجلد المحدد متاح", "Selected folder is available", "پوشه انتخاب‌شده در دسترس است")
                                else -> text("المجلد المحفوظ غير متاح حالياً", "Saved folder is currently unavailable", "پوشه ذخیره‌شده اکنون در دسترس نیست")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.hasDestination && !state.destinationAvailable) {
                                MaterialTheme.colorScheme.error
                            } else MaterialTheme.colorScheme.onSurface
                        )
                        state.destinationLabel?.let { label ->
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onChooseFolder,
                            enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
                            Text(text("اختيار مجلد النسخ التلقائي", "Choose automatic backup folder", "انتخاب پوشه پشتیبان خودکار"))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text("تفعيل النسخ التلقائي", "Enable automatic backup", "فعال‌سازی پشتیبان‌گیری خودکار"), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text("يوميّاً وبعد التغييرات المهمة عند توصيل الطاقة", "Daily and after important changes while charging", "روزانه و پس از تغییرات مهم هنگام اتصال برق"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.autoBackupEnabled,
                                enabled = !state.isBusy && (state.autoBackupEnabled || (state.hasDestination && state.destinationAvailable)),
                                onCheckedChange = rememberTouchFeedbackCheckedChange(onToggleAutoBackup)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text("الاحتفاظ بالنسخ", "Keep backups", "نگهداری نسخه‌ها"),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            listOf(5, 10, 20).forEach { count ->
                                TextButton(
                                    onClick = { onSetRetention(count) },
                                    enabled = !state.isBusy,
                                    interactionSource = rememberTouchFeedbackInteractionSource()
                                ) {
                                    Text(
                                        count.toString(),
                                        fontWeight = if (state.retentionCount == count) FontWeight.Bold else FontWeight.Normal,
                                        color = if (state.retentionCount == count) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (state.lastBackupAtMs > 0L) {
                            Text(
                                text("آخر نسخة تلقائية: ", "Last automatic backup: ", "آخرین نسخه خودکار: ") +
                                    DateFormat.getDateTimeInstance().format(Date(state.lastBackupAtMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                BackupRestorePreviewContent(
                    preview = preview,
                    selectedRestore = selectedRestore,
                    enabled = !state.isBusy && !showRestoreConfirmation,
                    language = language,
                    onSelectedRestoreChange = onSelectedRestoreChange
                )
                if (showRestoreConfirmation) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text("تأكيد استبدال البيانات", "Confirm data replacement", "تأیید جایگزینی داده‌ها"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text(
                                    "ستُستبدل بيانات الوحدات المحددة بمحتوى النسخة. سينشئ التطبيق لقطة أمان قبل البدء.",
                                    "The selected modules will be replaced by the backup contents. A safety snapshot is created first.",
                                    "داده‌های بخش‌های انتخاب‌شده با محتوای نسخه جایگزین می‌شوند. پیش از شروع، یک نسخه ایمنی ایجاد می‌شود."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "${selectedRestore.size} " + text("وحدة ستُستعاد", "modules will be restored", "بخش بازیابی می‌شود"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        BackupStatusPanel(
            operation = state.operation,
            isBusy = state.isBusy,
            message = state.message,
            messageKind = state.messageKind,
            language = language,
            onDismissMessage = onDismissMessage
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (preview == null) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(text("إغلاق", "Close", "بستن"))
                }
            } else if (showRestoreConfirmation) {
                OutlinedButton(
                    onClick = { onShowRestoreConfirmation(false) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(text("رجوع", "Back", "بازگشت"))
                }
                Button(
                    onClick = onConfirmRestore,
                    enabled = !state.isBusy && selectedRestore.isNotEmpty(),
                    modifier = Modifier.weight(1.35f).heightIn(min = 40.dp).testTag("backup_restore_confirm"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(text("تأكيد الاستعادة", "Confirm restore", "تأیید بازیابی"))
                }
            } else {
                OutlinedButton(
                    onClick = onCancelRestorePreview,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(text("العودة", "Back", "بازگشت"))
                }
                Button(
                    onClick = { onShowRestoreConfirmation(true) },
                    enabled = !state.isBusy && selectedRestore.isNotEmpty(),
                    modifier = Modifier.weight(1.35f).heightIn(min = 40.dp).testTag("backup_restore_selected"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(text("استعادة المحدد", "Restore selected", "بازیابی انتخاب‌شده"))
                }
            }
        }
    }
}

@Composable
private fun BackupRestorePreviewContent(
    preview: BackupPreview,
    selectedRestore: Set<String>,
    enabled: Boolean,
    language: AppLanguage,
    onSelectedRestoreChange: (Set<String>) -> Unit
) {
    fun text(ar: String, en: String, fa: String = ar): String = localizedBackupText(language, ar, en, fa)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text("تاريخ الإنشاء: ", "Created: ", "تاریخ ایجاد: ") +
                DateFormat.getDateTimeInstance().format(Date(preview.createdAtMs)),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text("إصدار التطبيق: ", "App version: ", "نسخه برنامه: ") + preview.appVersion,
            style = MaterialTheme.typography.bodySmall
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${selectedRestore.size} " + text("وحدة محددة للاستعادة", "modules selected for restore", "بخش برای بازیابی انتخاب شده"),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = { onSelectedRestoreChange(preview.moduleInfos.map { it.id }.toSet()) },
                enabled = enabled,
                interactionSource = rememberTouchFeedbackInteractionSource()
            ) {
                Text(text("تحديد الكل", "Select all", "انتخاب همه"))
            }
            TextButton(
                onClick = { onSelectedRestoreChange(emptySet()) },
                enabled = enabled,
                interactionSource = rememberTouchFeedbackInteractionSource()
            ) {
                Text(text("إلغاء", "Clear", "پاک کردن"))
            }
        }
        preview.moduleInfos.forEach { info ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = info.id in selectedRestore,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onSelectedRestoreChange(if (checked) selectedRestore + info.id else selectedRestore - info.id)
                    },
                    interactionSource = rememberTouchFeedbackInteractionSource(),
                    modifier = Modifier.size(34.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(backupModuleLabel(info.id, language), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${info.recordCount} " + text("سجل", "records", "رکورد") +
                            " • ${formatBackupBytes(info.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (preview.unknownModuleIds.isNotEmpty()) {
            Text(
                text = "${preview.unknownModuleIds.size} " + text("وحدة اختيارية غير مدعومة في هذا الإصدار", "optional modules are not supported by this version", "بخش اختیاری در این نسخه پشتیبانی نمی‌شود"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        preview.warnings.forEach { warning ->
            Text(
                localizedBackupWarning(warning, language),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Text(
            text("سيُنشئ التطبيق نسخة أمان من البيانات الحالية قبل الاستعادة.", "A safety snapshot of current data is created before restoring.", "پیش از بازیابی، نسخه‌ای ایمن از داده‌های فعلی ساخته می‌شود."),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun BackupStatusPanel(
    operation: BackupOperation?,
    isBusy: Boolean,
    message: String?,
    messageKind: BackupMessageKind?,
    language: AppLanguage,
    onDismissMessage: () -> Unit
) {
    if (!isBusy && message.isNullOrBlank()) return
    val isError = messageKind == BackupMessageKind.ERROR
    val isWarning = messageKind == BackupMessageKind.WARNING
    val container = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isWarning -> MaterialTheme.colorScheme.secondaryContainer
        messageKind == BackupMessageKind.SUCCESS -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        isWarning -> MaterialTheme.colorScheme.onSecondaryContainer
        messageKind == BackupMessageKind.SUCCESS -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (operation) {
        BackupOperation.CREATE_BACKUP -> localizedBackupText(language, "جارٍ إنشاء النسخة والتحقق منها…", "Creating and verifying backup…", "در حال ایجاد و بررسی نسخه پشتیبان…")
        BackupOperation.CHECK_RESTORE_FILE -> localizedBackupText(language, "جارٍ فحص ملف النسخة…", "Checking backup file…", "در حال بررسی فایل پشتیبان…")
        BackupOperation.RESTORE_BACKUP -> localizedBackupText(language, "جارٍ استعادة البيانات والتحقق منها…", "Restoring and verifying data…", "در حال بازیابی و بررسی داده‌ها…")
        BackupOperation.CONFIGURE_DESTINATION -> localizedBackupText(language, "جارٍ التحقق من مجلد النسخ وحفظه…", "Verifying and saving backup folder…", "در حال بررسی و ذخیره پوشه پشتیبان…")
        null -> localizedBackupText(language, "جارٍ تنفيذ العملية…", "Working…", "در حال انجام عملیات…")
    }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("backup_status_panel"),
        shape = RoundedCornerShape(11.dp),
        color = container
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = foreground)
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = foreground)
            } else {
                val icon = when (messageKind) {
                    BackupMessageKind.SUCCESS -> Icons.Filled.CheckCircle
                    BackupMessageKind.ERROR -> Icons.Filled.Error
                    BackupMessageKind.WARNING -> Icons.Filled.Warning
                    else -> Icons.Filled.Info
                }
                Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(18.dp))
                Text(
                    message.orEmpty(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = foreground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDismissMessage, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = localizedBackupText(language, "إخفاء الرسالة", "Dismiss message", "بستن پیام"), tint = foreground)
                }
            }
        }
    }
}

@Composable
private fun SectionCaption(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

private fun backupModuleLabel(id: String, language: AppLanguage): String {
    val labels = mapOf(
        "settings" to Triple("إعدادات التطبيق", "App settings", "تنظیمات برنامه"),
        "trips" to Triple("سجل الرحلات", "Trip history", "سوابق سفر"),
        "fuel_logs" to Triple("سجلات الوقود", "Fuel logs", "سوابق سوخت"),
        "maintenance" to Triple("الصيانة وسجلها", "Maintenance and history", "سرویس و سوابق"),
        "notification_events" to Triple("أرشيف التنبيهات", "Notification archive", "بایگانی هشدارها"),
        "tpms_history" to Triple("سجل ضغط الإطارات", "Tyre pressure history", "سوابق فشار تایر"),
        "radio_favorites" to Triple("محطات الراديو المفضلة", "Radio favorites", "ایستگاه‌های رادیویی"),
        "app_preferences" to Triple("مفضلة التطبيقات", "App favorites", "برگزیده‌های برنامه‌ها"),
        "custom_streams" to Triple("روابط البث المخصصة", "Custom stream links", "پیوندهای پخش سفارشی"),
        "manual_contacts" to Triple("جهات الاتصال اليدوية", "Manual contacts", "مخاطبین دستی"),
        "navigation" to Triple("الوجهات المحفوظة", "Saved destinations", "مقصدهای ذخیره‌شده"),
        "phone_favorites" to Triple("مفضلة الهاتف", "Phone favorites", "مخاطبین برگزیده")
    )
    val value = labels[id] ?: return id
    return when (language) {
        AppLanguage.AR -> value.first
        AppLanguage.EN -> value.second
        AppLanguage.FA -> value.third
    }
}

private fun localizedBackupWarning(value: String, language: AppLanguage): String {
    val messages = when {
        value.startsWith("Some optional archive modules") ->
            Triple("تحتوي النسخة على وحدات اختيارية لا يدعمها هذا الإصدار.", "Some optional archive modules are not supported by this version.", "این نسخه از برخی بخش‌های اختیاری آرشیو پشتیبانی نمی‌کند.")
        value.startsWith("The archive was created by a newer app version") ->
            Triple("أُنشئت النسخة بإصدار أحدث من التطبيق.", "The backup was created by a newer app version.", "این نسخه پشتیبان با نسخه جدیدتری از برنامه ساخته شده است.")
        value.startsWith("The archive contains phone numbers") ->
            Triple("تحتوي النسخة على أرقام هواتف، والملف غير محمي بكلمة مرور.", "The archive contains phone numbers and is not password-protected.", "این بایگانی شامل شماره تلفن است و با گذرواژه محافظت نمی‌شود.")
        value.startsWith("Trip or saved-destination coordinates") ->
            Triple("قد تتضمن النسخة إحداثيات الرحلات والوجهات المحفوظة.", "The backup may include trip and saved-destination coordinates.", "نسخه پشتیبان ممکن است مختصات سفرها و مقصدهای ذخیره‌شده را دربرگیرد.")
        value.startsWith("Custom stream URLs") ->
            Triple("تتضمن النسخة روابط بث مخصصة قد تحتوي على بيانات وصول خاصة.", "Custom stream URLs may contain private access details.", "نشانی‌های پخش سفارشی ممکن است اطلاعات دسترسی خصوصی داشته باشند.")
        value.startsWith("Custom background image files") ->
            Triple("لا تنتقل ملفات الخلفية المخصصة وصلاحيات أندرويد ضمن هذه النسخة.", "Custom background files and Android permission grants are not portable.", "فایل‌های پس‌زمینه سفارشی و مجوزهای Android قابل انتقال نیستند.")
        else -> Triple(value, value, value)
    }
    return when (language) {
        AppLanguage.AR -> messages.first
        AppLanguage.EN -> messages.second
        AppLanguage.FA -> messages.third
    }
}

internal fun localizedBackupText(language: AppLanguage, ar: String, en: String, fa: String): String = when (language) {
    AppLanguage.AR -> ar
    AppLanguage.EN -> en
    AppLanguage.FA -> fa
}

private fun formatBackupBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
