package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import com.example.ui.touch.rememberTouchFeedbackCheckedChange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupUiState
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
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
    onDismissMessage: () -> Unit
) {
    val lang = settings.language
    var selectedBackup by remember(state.availableModuleIds) {
        mutableStateOf(state.availableModuleIds.toSet())
    }
    var selectedRestore by remember(state.preview?.archiveId) {
        mutableStateOf(state.preview?.moduleInfos?.map { it.id }?.toSet() ?: emptySet())
    }
    var showRestoreConfirmation by remember { mutableStateOf(false) }

    val moduleNames = mapOf(
        "settings" to Triple("إعدادات التطبيق", "App settings", "تنظیمات برنامه"),
        "trips" to Triple("سجل الرحلات", "Trip history", "سوابق سفر"),
        "fuel_logs" to Triple("سجلات الوقود", "Fuel logs", "سوابق سوخت"),
        "maintenance" to Triple("الصيانة وسجلها", "Maintenance", "سرویس و نگهداری"),
        "notification_events" to Triple("أرشيف التنبيهات", "Notification archive", "بایگانی هشدارها"),
        "tpms_history" to Triple("سجل ضغط الإطارات", "Tyre pressure history", "سوابق فشار تایر"),
        "radio_favorites" to Triple("محطات الراديو المفضلة", "Radio favorites", "ایستگاه‌های رادیویی"),
        "app_preferences" to Triple("مفضلة التطبيقات", "App favorites", "برگزیده‌های برنامه‌ها"),
        "custom_streams" to Triple("روابط البث المخصصة", "Custom streams", "پخش‌های سفارشی"),
        "manual_contacts" to Triple("جهات الاتصال اليدوية", "Manual contacts", "مخاطبین دستی"),
        "navigation" to Triple("الوجهات المحفوظة", "Saved destinations", "مقصدهای ذخیره‌شده"),
        "phone_favorites" to Triple("مفضلة الهاتف", "Phone favorites", "مخاطبین برگزیده")
    )
    fun label(id: String): String {
        val names = moduleNames[id] ?: return id
        return when (lang) {
            AppLanguage.AR -> names.first
            AppLanguage.EN -> names.second
            AppLanguage.FA -> names.third
        }
    }
    fun text(ar: String, en: String, fa: String = ar): String = when (lang) {
        AppLanguage.AR -> ar
        AppLanguage.EN -> en
        AppLanguage.FA -> fa
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text("النسخ الاحتياطي والاستعادة", "Backup and restore", "پشتیبان‌گیری و بازیابی"))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (state.isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                        Text(text("جارٍ تنفيذ العملية والتحقق من البيانات…", "Working and validating data…", "در حال اجرا و بررسی داده‌ها…"))
                    }
                }

                if (state.preview == null) {
                    Text(
                        text("اختر البيانات التي تريد تضمينها في النسخة:", "Select data to include:", "داده‌های موردنظر را انتخاب کنید:"),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text(
                            "تنبيه: ملف الأرشيف غير مشفر. عند تضمين جهات الاتصال أو الوجهات أو الرحلات قد يحتوي على أرقام ومواقع وروابط خاصة. كما لا تُنقل صورة الخلفية المخصصة وصلاحيات أندرويد.",
                            "Note: Archives are not encrypted. Contacts, saved destinations, trip GPS data or stream links may be personal; custom background files and Android permissions are not portable."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    state.availableModuleIds.forEach { id ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = id in selectedBackup,
                                enabled = !state.isBusy,
                                onCheckedChange = { checked ->
                                    selectedBackup = if (checked) selectedBackup + id else selectedBackup - id
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                            Text(label(id), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text(
                            when {
                                !state.hasDestination -> "لم يُحدد مجلد للنسخ التلقائي."
                                state.destinationAvailable -> "مجلد النسخ التلقائي محدد ومتاح."
                                else -> "المجلد محفوظ، لكنه غير متاح حالياً. تحقق من توصيل وحدة التخزين."
                            },
                            when {
                                !state.hasDestination -> "No automatic backup folder selected."
                                state.destinationAvailable -> "Automatic backup folder selected and available."
                                else -> "The saved folder is currently unavailable. Check the storage connection."
                            },
                            when {
                                !state.hasDestination -> "پوشه پشتیبان خودکار انتخاب نشده است."
                                state.destinationAvailable -> "پوشه پشتیبان خودکار انتخاب و در دسترس است."
                                else -> "پوشه ذخیره شده اما اکنون در دسترس نیست؛ اتصال حافظه را بررسی کنید."
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.hasDestination && !state.destinationAvailable) {
                            MaterialTheme.colorScheme.error
                        } else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onChooseFolder,
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Text(text("اختيار مجلد النسخ التلقائي", "Choose automatic backup folder", "انتخاب پوشه پشتیبان"))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text("النسخ التلقائي", "Automatic backup", "پشتیبان‌گیری خودکار"), style = MaterialTheme.typography.bodySmall)
                            Text(
                                text("يومي وبعد التغييرات المهمة، عند توصيل الطاقة", "Daily and after important changes while charging"),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text("الاحتفاظ بالنسخ:", "Keep backups:", "نگهداری نسخه‌ها:"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        listOf(5, 10, 20).forEach { count ->
                            TextButton(
                                onClick = { onSetRetention(count) },
                                enabled = !state.isBusy,
                            interactionSource = rememberTouchFeedbackInteractionSource()) {
                                Text(
                                    text = count.toString(),
                                    color = if (state.retentionCount == count) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (state.lastBackupAtMs > 0L) {
                        Text(
                            text("آخر نسخة تلقائية: ", "Last automatic backup: ") +
                                DateFormat.getDateTimeInstance().format(Date(state.lastBackupAtMs)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val preview = state.preview
                    Text(
                        text("معاينة النسخة", "Backup preview", "پیش‌نمایش نسخه"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text("تاريخ الإنشاء: ", "Created: ") +
                            DateFormat.getDateTimeInstance().format(Date(preview.createdAtMs)),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text("إصدار التطبيق: ", "App version: ") + preview.appVersion,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text("اختر الوحدات التي تريد استعادتها:", "Select modules to restore:", "بخش‌های موردنظر برای بازیابی:"),
                        style = MaterialTheme.typography.bodySmall
                    )
                    preview.moduleInfos.forEach { info ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = info.id in selectedRestore,
                                enabled = !state.isBusy,
                                onCheckedChange = { checked ->
                                    selectedRestore = if (checked) selectedRestore + info.id else selectedRestore - info.id
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label(info.id), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    info.recordCount.toString() + " " + text("سجل", "records", "رکورد"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    preview.warnings.forEach { warning ->
                        Text(
                            warning,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text("سيُنشئ التطبيق نسخة أمان من البيانات الحالية قبل الاستعادة.", "A safety snapshot of current data is created before restoring."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                state.message?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            if (state.preview != null) {
                Button(
                    onClick = { showRestoreConfirmation = true },
                    enabled = !state.isBusy && selectedRestore.isNotEmpty(),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(text("استعادة المحدد", "Restore selected", "بازیابی انتخاب‌شده"))
                }
            } else {
                Button(
                    onClick = { onCreateBackup(selectedBackup) },
                    enabled = !state.isBusy && selectedBackup.isNotEmpty(),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(text("إنشاء نسخة", "Create backup", "ایجاد نسخه"))
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.preview == null) {
                    TextButton(onClick = onChooseRestore, enabled = !state.isBusy, interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Text(text("اختيار ملف للاستعادة", "Choose restore file", "انتخاب فایل بازیابی"))
                    }
                } else {
                    TextButton(onClick = onCancelRestorePreview, enabled = !state.isBusy, interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Text(text("إلغاء المعاينة", "Cancel preview", "لغو پیش‌نمایش"))
                    }
                }
                TextButton(onClick = onDismiss, enabled = !state.isBusy, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(text("إغلاق", "Close", "بستن"))
                }
            }
        }
    )

    if (showRestoreConfirmation && state.preview != null) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmation = false },
            title = { Text(text("تأكيد الاستعادة", "Confirm restore", "تأیید بازیابی")) },
            text = {
                Text(
                    text(
                        "ستُستبدل البيانات الحالية للوحدات المحددة بمحتوى النسخة. هل تريد المتابعة؟",
                        "Current data in the selected modules will be replaced. Continue?"
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    showRestoreConfirmation = false
                    onConfirmRestore(selectedRestore)
                }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(text("تأكيد", "Confirm", "تأیید"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(text("رجوع", "Back", "بازگشت"))
                }
            }
        )
    }
}
