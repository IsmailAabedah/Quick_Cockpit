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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.backup.BackupFileBrowserMode
import com.example.data.backup.BackupLocation
import com.example.data.backup.BackupMessageKind
import com.example.data.backup.BackupUiState
import com.example.data.backup.BackupStorageEntry
import com.example.data.backup.BackupStorageRepository
import com.example.data.backup.BackupStorageRoot
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupFileBrowserContent(
    mode: BackupFileBrowserMode,
    settings: LauncherSettings,
    state: BackupUiState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onFileSelected: (File) -> Unit,
    onFolderSelected: (BackupLocation) -> Unit,
    onDismissOperationMessage: () -> Unit,
    onPreparationBusyChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { BackupStorageRepository(context) }
    val language = settings.language
    val sharedStoragePermissionRequired = Build.VERSION.SDK_INT in 23..28

    fun hasSharedStoragePermission(): Boolean {
        if (!sharedStoragePermissionRequired) return true
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        val canWrite = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        return if (mode == BackupFileBrowserMode.RESTORE_FILE) canRead else canRead && canWrite
    }

    val requestedStoragePermissions = remember(mode) {
        if (mode == BackupFileBrowserMode.RESTORE_FILE) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    var permissionGranted by remember(mode) { mutableStateOf(hasSharedStoragePermission()) }
    var permissionRequestCompleted by remember(mode) {
        mutableStateOf(!sharedStoragePermissionRequired || hasSharedStoragePermission())
    }
    var roots by remember { mutableStateOf(emptyList<BackupStorageRoot>()) }
    var entries by remember { mutableStateOf(emptyList<BackupStorageEntry>()) }
    var activeRootId by rememberSaveable { mutableStateOf("internal") }
    var hasResolvedInitialRoot by remember { mutableStateOf(false) }
    var relativePath by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var isPreparing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var localMessage by remember { mutableStateOf<String?>(null) }
    var localMessageKind by remember { mutableStateOf<BackupMessageKind?>(null) }
    var currentDirectory by remember { mutableStateOf<File?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showNewFolderEditor by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }
    var fileName by rememberSaveable {
        mutableStateOf("QuickCockpit-Backup-" + System.currentTimeMillis() + ".qcbak")
    }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionGranted = hasSharedStoragePermission()
        permissionRequestCompleted = true
        refreshToken++
    }

    LaunchedEffect(mode) {
        if (sharedStoragePermissionRequired && !hasSharedStoragePermission()) {
            permissionLauncher.launch(requestedStoragePermissions)
        } else {
            permissionGranted = true
            permissionRequestCompleted = true
        }
    }

    LaunchedEffect(permissionRequestCompleted, permissionGranted, refreshToken, activeRootId, relativePath) {
        if (!permissionRequestCompleted) {
            isLoading = true
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        val snapshot = withContext(Dispatchers.IO) {
            val availableRoots = runCatching { repository.roots() }.getOrElse { emptyList() }
            val selected = availableRoots.firstOrNull { it.id == activeRootId }
            val resolved = selected ?: if (!hasResolvedInitialRoot) {
                availableRoots.firstOrNull { it.id == "internal" } ?: availableRoots.firstOrNull()
            } else null
            val directory = resolved?.let { root ->
                runCatching {
                    repository.resolveDirectory(root.id, if (root.id == activeRootId) relativePath else "")
                }.getOrNull()
            }
            val listing = if (directory == null || resolved == null) {
                emptyList<BackupStorageEntry>() to false
            } else {
                runCatching {
                    repository.listEntries(resolved.id, if (resolved.id == activeRootId) relativePath else "")
                }.fold(
                    onSuccess = { it to false },
                    onFailure = { emptyList<BackupStorageEntry>() to true }
                )
            }
            Triple(availableRoots, resolved, Triple(directory, listing.first, listing.second))
        }
        roots = snapshot.first
        currentDirectory = snapshot.third.first
        val resolvedRoot = snapshot.second
        if (resolvedRoot == null) {
            currentDirectory = null
            entries = emptyList()
            errorMessage = if (hasResolvedInitialRoot) {
                browserText(language, "وحدة التخزين المحددة غير متصلة أو لم تعد متاحة. أعد توصيلها أو اختر مساحة أخرى.", "The selected storage volume is disconnected or unavailable. Reconnect it or choose another location.", "حافظه انتخاب‌شده جدا شده یا در دسترس نیست؛ آن را دوباره وصل کنید یا فضای دیگری انتخاب کنید.")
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
                    browserText(language, "تعذر قراءة هذا المجلد. تحقق من توصيل وحدة التخزين وصلاحياتها.", "This folder cannot be read. Check the storage connection and permissions.", "خواندن این پوشه ممکن نیست. اتصال حافظه و مجوزها را بررسی کنید.")
                } else null
            }
        }
        isLoading = false
    }

    LaunchedEffect(state.operation, state.message, state.isBusy) {
        if (!state.isBusy && state.message != null && mode == BackupFileBrowserMode.SAVE_FILE) {
            refreshToken++
        }
    }

    val activeRoot = roots.firstOrNull { it.id == activeRootId }
    val isSaveMode = mode == BackupFileBrowserMode.SAVE_FILE
    val isRestoreMode = mode == BackupFileBrowserMode.RESTORE_FILE
    val isFolderMode = mode == BackupFileBrowserMode.SELECT_AUTO_BACKUP_FOLDER
    val operationBusy = state.isBusy || isPreparing
    val canWriteCurrentRoot = activeRoot?.isAppPrivate == true || permissionGranted
    val completedSuccessfully = !state.isBusy &&
        state.messageKind == BackupMessageKind.SUCCESS &&
        !state.message.isNullOrBlank() &&
        (isSaveMode || isFolderMode)

    fun setLocalError(message: String) {
        localMessage = message
        localMessageKind = BackupMessageKind.ERROR
    }

    fun clearPreviousOperationMessage() {
        if (state.message != null && !state.isBusy) {
            onDismissOperationMessage()
        }
    }

    fun createNewFolder() {
        val root = activeRoot ?: return
        if (operationBusy || !canWriteCurrentRoot) return
        scope.launch {
            isPreparing = true
            onPreparationBusyChange(true)
            try {
                clearPreviousOperationMessage()
                localMessage = null
                localMessageKind = null
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        repository.createDirectory(root.id, relativePath, newFolderName)
                    }
                }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                result.fold(
                    onSuccess = { created ->
                        newFolderName = ""
                        showNewFolderEditor = false
                        localMessage = browserText(language, "تم إنشاء المجلد: ${created.name}", "Folder created: ${created.name}", "پوشه ایجاد شد: ${created.name}")
                        localMessageKind = BackupMessageKind.SUCCESS
                        refreshToken++
                    },
                    onFailure = {
                        setLocalError(
                            when {
                                newFolderName.isBlank() -> browserText(language, "أدخل اسماً للمجلد.", "Enter a folder name.", "نام پوشه را وارد کنید.")
                                it is IllegalArgumentException || it is SecurityException ->
                                    browserText(language, "اسم المجلد غير صالح أو يتجاوز حدود التخزين.", "The folder name is invalid or unsafe.", "نام پوشه نامعتبر یا ناامن است.")
                                else -> browserText(language, "تعذر إنشاء المجلد أو التحقق من صلاحيته.", "The folder could not be created or verified.", "ایجاد یا بررسی پوشه ممکن نشد.")
                            }
                        )
                    }
                )
            } finally {
                isPreparing = false
                onPreparationBusyChange(false)
            }
        }
    }

    fun prepareSaveDestination() {
        val directory = currentDirectory
        if (directory == null || operationBusy || !canWriteCurrentRoot || completedSuccessfully) return
        scope.launch {
            isPreparing = true
            onPreparationBusyChange(true)
            try {
                clearPreviousOperationMessage()
                localMessage = null
                localMessageKind = null
                val destination = runCatching {
                    withContext(Dispatchers.IO) { repository.createManualBackupFile(directory, fileName) }
                }
                destination.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                destination.fold(
                    onSuccess = onFileSelected,
                    onFailure = {
                        setLocalError(browserText(language, "تعذر استخدام الاسم أو المجلد. قد يكون الملف موجوداً أو لا يملك المجلد صلاحية الكتابة.", "The name or folder cannot be used. The file may already exist or the folder may not be writable.", "نام یا پوشه قابل استفاده نیست؛ شاید فایل از قبل وجود دارد یا پوشه مجوز نوشتن ندارد."))
                    }
                )
            } finally {
                isPreparing = false
                onPreparationBusyChange(false)
            }
        }
    }

    fun confirmFolderSelection() {
        val root = activeRoot
        val directory = currentDirectory
        if (directory == null || root == null || operationBusy || !canWriteCurrentRoot || completedSuccessfully) return
        scope.launch {
            isPreparing = true
            onPreparationBusyChange(true)
            try {
                clearPreviousOperationMessage()
                localMessage = null
                localMessageKind = null
                val location = runCatching {
                    withContext(Dispatchers.IO) {
                        if (!repository.probeWriteAccess(directory)) throw IllegalStateException("Selected folder is not writable")
                        repository.locationFor(root.id, directory)
                    }
                }
                location.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                location.fold(
                    onSuccess = onFolderSelected,
                    onFailure = {
                        setLocalError(browserText(language, "لا يمكن الكتابة فعلياً في هذا المجلد. اختر مجلداً آخر أو تحقق من توصيل USB.", "A real write test failed for this folder. Choose another folder or check the USB connection.", "آزمون واقعی نوشتن در این پوشه ناموفق بود. پوشه دیگری انتخاب یا اتصال USB را بررسی کنید."))
                    }
                )
            } finally {
                isPreparing = false
                onPreparationBusyChange(false)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 366.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("backup_browser_root"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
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
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    browserText(language, "الذاكرة الداخلية ووحدات USB المتاحة", "Internal storage and available USB volumes", "حافظه داخلی و درایوهای USB موجود"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onBack, enabled = !operationBusy, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Filled.ArrowBack, contentDescription = browserText(language, "العودة", "Back", "بازگشت"))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("backup_browser_entries"),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (sharedStoragePermissionRequired && !permissionGranted) {
                item(key = "permission") {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                browserText(
                                    language,
                                    "اسمح بالوصول إلى التخزين لإظهار الذاكرة وUSB. تبقى مساحة التطبيق الخاصة متاحة دون هذه الصلاحية.",
                                    "Allow storage access to show shared storage and USB. App-private storage remains available without it.",
                                    "برای نمایش حافظه مشترک و USB اجازه دسترسی بدهید. فضای خصوصی برنامه بدون این مجوز در دسترس است."
                                ),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            TextButton(
                                onClick = { permissionLauncher.launch(requestedStoragePermissions) },
                                enabled = !operationBusy
                            ) {
                                Text(browserText(language, "سماح", "Allow", "اجازه"))
                            }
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
                                if (!operationBusy) {
                                    activeRootId = root.id
                                    relativePath = ""
                                    errorMessage = null
                                    localMessage = null
                                    clearPreviousOperationMessage()
                                }
                            },
                            enabled = !operationBusy,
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
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!operationBusy && relativePath.isNotEmpty()) {
                                relativePath = relativePath.substringBeforeLast('/', "")
                                errorMessage = null
                                localMessage = null
                                clearPreviousOperationMessage()
                            }
                        },
                        enabled = !operationBusy && relativePath.isNotEmpty(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Filled.ArrowBack,
                            contentDescription = browserText(language, "المجلد الأعلى", "Parent folder", "پوشه بالاتر")
                        )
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
                    if (isSaveMode || isFolderMode) {
                        IconButton(
                            onClick = {
                                if (!operationBusy) {
                                    showNewFolderEditor = !showNewFolderEditor
                                    newFolderName = ""
                                    localMessage = null
                                    clearPreviousOperationMessage()
                                }
                            },
                            enabled = !operationBusy && currentDirectory != null,
                            modifier = Modifier.size(34.dp).testTag("backup_new_folder_toggle")
                        ) {
                            Icon(
                                Icons.Filled.CreateNewFolder,
                                contentDescription = browserText(language, "مجلد جديد", "New folder", "پوشه جدید")
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!operationBusy) refreshToken++ },
                        enabled = !operationBusy,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = browserText(language, "تحديث", "Refresh", "تازه‌سازی")
                        )
                    }
                }
            }

            if (activeRoot?.isAppPrivate == true) {
                item(key = "private_warning") {
                    Text(
                        browserText(
                            language,
                            "هذه مساحة خاصة بالتطبيق؛ قد تُحذف النسخ عند إزالة اللانشر.",
                            "This is app-private storage; backups here may be deleted when the launcher is uninstalled.",
                            "این فضا خصوصی برنامه است؛ با حذف لانچر ممکن است نسخه‌ها پاک شوند."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoading || !permissionRequestCompleted) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            } else if (errorMessage != null) {
                item(key = "listing_error") {
                    Text(
                        errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            } else if (entries.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                        Text(
                            browserText(
                                language,
                                "هذا المجلد فارغ أو لا يحتوي على نسخ مدعومة.",
                                "This folder is empty or contains no supported backups.",
                                "این پوشه خالی است یا نسخه پشتیبان پشتیبانی‌شده‌ای ندارد."
                            ),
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
                        enabled = !operationBusy && (entry.isDirectory || isRestoreMode),
                        onClick = {
                            if (entry.isDirectory) {
                                val root = activeRoot
                                if (root != null) {
                                    val next = runCatching {
                                        repository.locationFor(root.id, entry.file).relativePath
                                    }.getOrNull()
                                    if (next != null) {
                                        relativePath = next
                                        localMessage = null
                                        errorMessage = null
                                    }
                                }
                            } else if (isRestoreMode) {
                                localMessage = null
                                onFileSelected(entry.file)
                            }
                        }
                    )
                }
            }
        }

        if (showNewFolderEditor && (isSaveMode || isFolderMode)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(64) },
                    modifier = Modifier.weight(1f).testTag("backup_new_folder_name"),
                    singleLine = true,
                    enabled = !operationBusy,
                    label = {
                        Text(browserText(language, "اسم المجلد الجديد", "New folder name", "نام پوشه جدید"))
                    }
                )
                Button(
                    onClick = ::createNewFolder,
                    enabled = !operationBusy && newFolderName.isNotBlank(),
                    modifier = Modifier.height(46.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(browserText(language, "إنشاء", "Create", "ایجاد"))
                }
            }
        }

        if (isSaveMode && !showNewFolderEditor) {
            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it.take(120) },
                modifier = Modifier.fillMaxWidth().testTag("backup_file_name"),
                singleLine = true,
                enabled = !operationBusy && !completedSuccessfully,
                label = { Text(browserText(language, "اسم ملف النسخة", "Backup file name", "نام فایل پشتیبان")) },
                supportingText = {
                    Text(browserText(language, "سيُضاف الامتداد .qcbak تلقائياً.", "The .qcbak extension is added automatically.", "پسوند .qcbak به‌صورت خودکار افزوده می‌شود."))
                }
            )
        }

        val displayedMessage = state.message ?: localMessage
        val displayedKind = if (state.message != null) state.messageKind else localMessageKind
        BackupStatusPanel(
            operation = state.operation,
            isBusy = operationBusy,
            message = if (isPreparing && !state.isBusy) {
                browserText(language, "جارٍ التحقق من المجلد وتجهيز العملية…", "Verifying the folder and preparing the operation…", "در حال بررسی پوشه و آماده‌سازی عملیات…")
            } else displayedMessage,
            messageKind = displayedKind,
            language = language,
            onDismissMessage = {
                localMessage = null
                localMessageKind = null
                if (state.message != null && !state.isBusy) {
                    onDismissOperationMessage()
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                enabled = !operationBusy,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                interactionSource = rememberTouchFeedbackInteractionSource()
            ) {
                Text(if (completedSuccessfully) browserText(language, "تم", "Done", "انجام شد") else browserText(language, "رجوع", "Back", "بازگشت"))
            }
            if (isSaveMode) {
                Button(
                    onClick = ::prepareSaveDestination,
                    enabled = !operationBusy && currentDirectory != null && canWriteCurrentRoot && !completedSuccessfully,
                    modifier = Modifier.weight(1.2f).heightIn(min = 40.dp).testTag("backup_save_here"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(browserText(language, "حفظ هنا", "Save here", "ذخیره در اینجا"))
                }
            } else if (isFolderMode) {
                Button(
                    onClick = ::confirmFolderSelection,
                    enabled = !operationBusy && currentDirectory != null && canWriteCurrentRoot && !completedSuccessfully,
                    modifier = Modifier.weight(1.2f).heightIn(min = 40.dp),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(browserText(language, "استخدام هذا المجلد", "Use this folder", "استفاده از این پوشه"))
                }
            } else {
                Text(
                    browserText(language, "اختر ملفاً من القائمة", "Select a file from the list", "یک فایل از فهرست انتخاب کنید"),
                    modifier = Modifier.weight(1.2f).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .clickable(
                enabled = enabled && (entry.isDirectory || BackupStorageRepository.isSupportedBackupFile(entry.file)),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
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
                    formatBackupSize(entry.sizeBytes) + " • " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(entry.modifiedAtMs)),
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

private fun browserText(language: AppLanguage, ar: String, en: String, fa: String): String =
    localizedBackupText(language, ar, en, fa)
