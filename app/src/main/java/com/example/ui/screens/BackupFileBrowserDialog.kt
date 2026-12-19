package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.backup.BackupFileBrowserMode
import com.example.data.backup.BackupLocation
import com.example.data.backup.BackupStorageEntry
import com.example.data.backup.BackupStorageRepository
import com.example.data.backup.BackupStorageRoot
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitImeAwareDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupFileBrowserDialog(
    mode: BackupFileBrowserMode,
    settings: LauncherSettings,
    onDismissRequest: () -> Unit,
    onFileSelected: (File) -> Unit,
    onFolderSelected: (BackupLocation) -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { BackupStorageRepository(context) }
    val language = settings.language
    val sharedStoragePermissionRequired = Build.VERSION.SDK_INT in 23..28
    fun hasSharedStoragePermission(): Boolean {
        if (!sharedStoragePermissionRequired) return true
        val canRead = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        val canWrite = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        return if (mode == BackupFileBrowserMode.RESTORE_FILE) canRead else canRead && canWrite
    }

    val requestedStoragePermissions = remember(mode) {
        if (mode == BackupFileBrowserMode.RESTORE_FILE) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    var permissionGranted by remember { mutableStateOf(hasSharedStoragePermission()) }
    var roots by remember { mutableStateOf(emptyList<BackupStorageRoot>()) }
    var entries by remember { mutableStateOf(emptyList<BackupStorageEntry>()) }
    var activeRootId by rememberSaveable { mutableStateOf("internal") }
    var hasResolvedInitialRoot by remember { mutableStateOf(false) }
    var relativePath by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentDirectory by remember { mutableStateOf<File?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var fileName by rememberSaveable {
        mutableStateOf("QuickCockpit-Backup-" + System.currentTimeMillis() + ".qcbak")
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionGranted = hasSharedStoragePermission()
        refreshToken++
    }

    LaunchedEffect(Unit) {
        if (sharedStoragePermissionRequired && !hasSharedStoragePermission()) {
            permissionLauncher.launch(requestedStoragePermissions)
        }
    }

    LaunchedEffect(permissionGranted, refreshToken, activeRootId, relativePath) {
        isLoading = true
        errorMessage = null
        val snapshot = withContext(Dispatchers.IO) {
            val rootsResult = runCatching { repository.roots() }
            val availableRoots = rootsResult.getOrElse { emptyList() }
            val active = availableRoots.firstOrNull { it.id == activeRootId }
                ?: if (!hasResolvedInitialRoot) availableRoots.firstOrNull() else null
            val directory = active?.let { root ->
                runCatching {
                    repository.resolveDirectory(
                        root.id,
                        if (root.id == activeRootId) relativePath else ""
                    )
                }.getOrNull()
            }
            val listingResult = if (directory == null || active == null) {
                emptyList<BackupStorageEntry>() to false
            } else {
                runCatching { repository.listEntries(active.id, if (active.id == activeRootId) relativePath else "") }
                    .fold(
                        onSuccess = { it to false },
                        onFailure = { emptyList<BackupStorageEntry>() to true }
                    )
            }
            Triple(availableRoots, active, Triple(directory, listingResult.first, listingResult.second))
        }
        roots = snapshot.first
        currentDirectory = snapshot.third.first
        val resolvedRoot = snapshot.second
        if (resolvedRoot == null) {
            currentDirectory = null
            entries = emptyList()
            errorMessage = if (hasResolvedInitialRoot) {
                browserText(language,
                    "وحدة التخزين المحددة غير متصلة أو لم تعد متاحة. أعد توصيلها أو اختر مساحة أخرى.",
                    "The selected storage volume is disconnected or unavailable. Reconnect it or choose another location.",
                    "حافظه انتخاب‌شده جدا شده یا در دسترس نیست؛ آن را دوباره وصل کنید یا فضای دیگری انتخاب کنید.")
            } else {
                browserText(language, "لم يتم العثور على مساحة تخزين متاحة.", "No storage location is available.", "فضای ذخیره‌سازی در دسترس پیدا نشد.")
            }
        } else {
            hasResolvedInitialRoot = true
            if (resolvedRoot.id != activeRootId) {
                activeRootId = resolvedRoot.id
                relativePath = ""
                entries = emptyList()
            } else {
                entries = snapshot.third.second
                errorMessage = if (snapshot.third.third || snapshot.third.first == null) {
                    browserText(language,
                        "تعذر قراءة هذا المجلد. تحقق من توصيل وحدة التخزين وصلاحياتها.",
                        "This folder cannot be read. Check the storage connection and permissions.",
                        "خواندن این پوشه ممکن نیست. اتصال حافظه و مجوزها را بررسی کنید.")
                } else null
            }
        }
        isLoading = false
    }

    val activeRoot = roots.firstOrNull { it.id == activeRootId }
    val isSaveMode = mode == BackupFileBrowserMode.SAVE_FILE
    val isRestoreMode = mode == BackupFileBrowserMode.RESTORE_FILE
    val isFolderMode = mode == BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER

    CockpitImeAwareDialog(onDismissRequest = onDismissRequest, useHostOverlay = false) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val dialogMaxHeight = (maxHeight - 12.dp).coerceAtLeast(0.dp).coerceAtMost(356.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .widthIn(max = 600.dp)
                    .heightIn(max = dialogMaxHeight)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            browserText(
                                language,
                                when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "حفظ نسخة احتياطية"
                                    BackupFileBrowserMode.RESTORE_FILE -> "اختيار ملف للاستعادة"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "مجلد النسخ التلقائي"
                                },
                                when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "Save backup"
                                    BackupFileBrowserMode.RESTORE_FILE -> "Choose restore file"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "Automatic backup folder"
                                },
                                when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "ذخیره نسخه پشتیبان"
                                    BackupFileBrowserMode.RESTORE_FILE -> "انتخاب فایل بازیابی"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "پوشه پشتیبان خودکار"
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            browserText(language,
                                "استعرض الذاكرة الداخلية أو وحدات USB المتاحة.",
                                "Browse internal storage or available USB volumes.",
                                "حافظه داخلی یا درایوهای USB موجود را مرور کنید."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismissRequest, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = browserText(language, "إغلاق", "Close", "بستن"))
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (sharedStoragePermissionRequired && !permissionGranted) {
                        item(key = "permission") {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        browserText(language,
                                            "اسمح بالوصول إلى التخزين لإظهار الذاكرة وUSB. يمكنك استخدام مساحة التطبيق الخاصة دون هذه الصلاحية.",
                                            "Allow storage access to show internal storage and USB. App-private storage remains available without it.",
                                            "برای نمایش حافظه داخلی و USB اجازه دسترسی بدهید. فضای خصوصی برنامه بدون این مجوز در دسترس است."),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        browserText(language, "سماح", "Allow", "اجازه"),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            permissionLauncher.launch(requestedStoragePermissions)
                                        }.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "storage_roots") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            roots.forEach { root ->
                                FilterChip(
                                    selected = root.id == activeRootId,
                                    onClick = {
                                        activeRootId = root.id
                                        relativePath = ""
                                        errorMessage = null
                                    },
                                    label = {
                                        Text(rootLabel(root, language), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                )
                            }
                        }
                    }

                    item(key = "breadcrumb") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (relativePath.isNotEmpty()) {
                                        relativePath = relativePath.substringBeforeLast('/', "")
                                        errorMessage = null
                                    }
                                },
                                enabled = relativePath.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = browserText(language, "المجلد الأعلى", "Parent folder", "پوشه بالاتر"))
                            }
                            Text(
                                text = buildString {
                                    append(activeRoot?.let { rootLabel(it, language) } ?: "")
                                    if (relativePath.isNotBlank()) append(" / ").append(relativePath.replace('/', '›'))
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { refreshToken++ }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Filled.Refresh, contentDescription = browserText(language, "تحديث", "Refresh", "تازه‌سازی"))
                            }
                        }
                    }

                    if (activeRoot?.isAppPrivate == true) {
                        item(key = "private_warning") {
                            Text(
                                browserText(language,
                                    "هذه مساحة خاصة بالتطبيق؛ قد تُحذف النسخ عند إزالة اللانشر.",
                                    "This is app-private storage; backups here may be deleted when the launcher is uninstalled.",
                                    "این فضا خصوصی برنامه است؛ با حذف لانچر ممکن است نسخه‌ها پاک شوند."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    errorMessage?.let { message ->
                        item(key = "browser_error") {
                            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (isLoading) {
                        item(key = "loading") {
                            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                            }
                        }
                    } else if (entries.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    browserText(language,
                                        "هذا المجلد فارغ أو لا يحتوي على نسخ مدعومة.",
                                        "This folder is empty or contains no supported backups.",
                                        "این پوشه خالی است یا نسخه پشتیبان پشتیبانی‌شده‌ای ندارد."),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(entries, key = { it.file.absolutePath }) { entry ->
                            BackupBrowserEntryRow(
                                entry = entry,
                                language = language,
                                enabled = !isLoading && (entry.isDirectory || isRestoreMode),
                                onClick = {
                                    if (entry.isDirectory) {
                                        val root = activeRoot
                                        if (root != null) {
                                            val next = runCatching {
                                                repository.locationFor(root.id, entry.file).relativePath
                                            }.getOrNull()
                                            if (next != null) {
                                                relativePath = next
                                                errorMessage = null
                                            }
                                        }
                                    } else if (isRestoreMode) {
                                        onFileSelected(entry.file)
                                    }
                                }
                            )
                        }
                    }
                }

                if (isSaveMode) {
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = {
                            Text(browserText(language, "اسم ملف النسخة", "Backup file name", "نام فایل پشتیبان"))
                        },
                        supportingText = {
                            Text(browserText(language, "سيُضاف الامتداد .qcbak تلقائياً.", "The .qcbak extension is added automatically.", "پسوند .qcbak به‌صورت خودکار افزوده می‌شود."))
                        }
                    )
                }

                errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(browserText(language, "إلغاء", "Cancel", "لغو"))
                    }
                    Button(
                        onClick = {
                            val directory = currentDirectory
                            val root = activeRoot
                            if (directory == null || root == null) {
                                errorMessage = browserText(language, "المجلد الحالي غير متاح.", "The current folder is unavailable.", "پوشه فعلی در دسترس نیست.")
                            } else if (isFolderMode) {
                                val location = runCatching {
                                    if (!repository.probeWriteAccess(directory)) throw IllegalStateException("not writable")
                                    repository.locationFor(root.id, directory)
                                }.getOrElse {
                                    errorMessage = browserText(language, "لا يمكن الكتابة فعلياً في هذا المجلد. اختر مجلداً آخر أو تحقق من توصيل USB.", "A real write test failed for this folder. Choose another folder or check the USB connection.", "آزمون واقعی نوشتن در این پوشه ناموفق بود. پوشه دیگری انتخاب یا اتصال USB را بررسی کنید.")
                                    null
                                }
                                if (location != null) onFolderSelected(location)
                            } else if (isSaveMode) {
                                val destination = runCatching {
                                    repository.createManualBackupFile(directory, fileName)
                                }.getOrElse {
                                    errorMessage = browserText(language, "تعذر استخدام الاسم أو المجلد. قد يكون الملف موجوداً أو لا يملك المجلد صلاحية الكتابة.", "The name or folder cannot be used. The file may already exist or the folder may not be writable.", "نام یا پوشه قابل استفاده نیست؛ شاید فایل از قبل وجود دارد یا پوشه مجوز نوشتن ندارد.")
                                    null
                                }
                                if (destination != null) onFileSelected(destination)
                            }
                        },
                        enabled = !isLoading && currentDirectory != null && (isFolderMode || isSaveMode),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Text(
                            when (language) {
                                AppLanguage.AR -> when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "حفظ هنا"
                                    BackupFileBrowserMode.RESTORE_FILE -> "اختر ملفاً من القائمة"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "استخدام هذا المجلد"
                                }
                                AppLanguage.EN -> when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "Save here"
                                    BackupFileBrowserMode.RESTORE_FILE -> "Select a file above"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "Use this folder"
                                }
                                AppLanguage.FA -> when (mode) {
                                    BackupFileBrowserMode.SAVE_FILE -> "ذخیره در اینجا"
                                    BackupFileBrowserMode.RESTORE_FILE -> "فایل را از فهرست انتخاب کنید"
                                    BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER -> "استفاده از این پوشه"
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupBrowserEntryRow(
    entry: BackupStorageEntry,
    language: AppLanguage,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .clickable(enabled = enabled && (entry.isDirectory || BackupStorageRepository.isSupportedBackupFile(entry.file)), onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(21.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.file.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!entry.isDirectory) {
                Text(
                    formatBackupSize(entry.sizeBytes) + " • " +
                        DateFormat.getDateInstance(DateFormat.SHORT).format(Date(entry.modifiedAtMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun rootLabel(root: BackupStorageRoot, language: AppLanguage): String = when (root.id) {
    "internal" -> browserText(language, "الذاكرة الداخلية", "Internal", "حافظه داخلی")
    "usb1" -> "USB 1"
    "usb2" -> "USB 2"
    "app_private" -> browserText(language, "مساحة التطبيق", "App storage", "فضای برنامه")
    else -> root.label
}

private fun formatBackupSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    else -> bytes.toString() + " B"
}

private fun browserText(language: AppLanguage, ar: String, en: String, fa: String): String = when (language) {
    AppLanguage.AR -> ar
    AppLanguage.EN -> en
    AppLanguage.FA -> fa
}
