package de.firetvstick2k2.nebulastream.vault

import de.firetvstick2k2.nebulastream.NebulaIadbBridge
import de.firetvstick2k2.nebulastream.NebulaExplorerArchive
import de.firetvstick2k2.nebulastream.R

import android.app.Activity
import android.content.Context
import androidx.compose.ui.res.stringResource
import android.os.Environment
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import coil.compose.AsyncImage
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

private val ExplorerBlack = Color(0xFF000000)
private val ExplorerPanel = Color(0xFF080B12)
private val ExplorerBlue = Color(0xFF00A8FF)
private val ExplorerMuted = Color(0xFF9AA9B8)
private val ExplorerCard = Color(0xFF0B1420)

private data class ExplorerEntry(
    val id: String,
    val name: String,
    val uri: Uri,
    val isDirectory: Boolean,
    val mimeType: String,
    val size: Long,
    val modified: Long
)

private data class ExplorerPaneState(
    val tree: String = "",
    val documentId: String = "",
    val pathNames: List<String> = emptyList(),
    val documentIds: List<String> = emptyList(),
    val rootName: String = "",
    val adbPath: String = "",
    val filePath: String = ""
) {
    val ready: Boolean get() = filePath.isNotBlank() || adbPath.isNotBlank() || (tree.isNotBlank() && documentId.isNotBlank())
    val treeUri: Uri? get() = tree.takeIf { it.isNotBlank() }?.let(Uri::parse)
}

@Composable
fun NebulaVaultExplorerScreen() {
    val context = LocalContext.current
    val hostActivity = context as? Activity
    val selectionMode = remember(context) { (hostActivity?.intent?.getBooleanExtra("vault_selection_mode", false) == true) }
    val vaultCategory = remember(context) { hostActivity?.intent?.getStringExtra("vault_category") ?: "Dateien" }
    val vaultTargetPath = remember(context) { hostActivity?.intent?.getStringExtra("vault_target_path").orEmpty() }
    val prefs = remember(context) { context.getSharedPreferences("nebula_vault_explorer", Context.MODE_PRIVATE) }
    val directStorageUsable = remember(context) { canUseDirectInternalStorage(context) }
    val defaultInternalPane = remember(context) {
        if (directStorageUsable) defaultExplorerInternalPane() else ExplorerPaneState()
    }
    fun validSavedPane(key: String): ExplorerPaneState? =
        loadExplorerPane(prefs, key).takeIf { pane ->
            pane.ready && (pane.filePath.isBlank() || directStorageUsable || pane.adbPath.isNotBlank())
        }
    var left by remember { mutableStateOf(validSavedPane("left") ?: defaultInternalPane) }
    var right by remember { mutableStateOf(validSavedPane("right") ?: ExplorerPaneState()) }
    var activePane by rememberSaveable { mutableIntStateOf(0) }
    var leftItems by remember { mutableStateOf<List<ExplorerEntry>>(emptyList()) }
    var rightItems by remember { mutableStateOf<List<ExplorerEntry>>(emptyList()) }
    var leftLoading by remember { mutableStateOf(false) }
    var rightLoading by remember { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    var clipboardEntries by remember { mutableStateOf<List<Pair<ExplorerPaneState, ExplorerEntry>>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("Name") }
    var descending by rememberSaveable { mutableStateOf(false) }
    var foldersFirst by rememberSaveable { mutableStateOf(true) }
    var gridView by rememberSaveable { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var nameValue by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showAdbRoots by remember { mutableStateOf(false) }
    var adbRoots by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var archiveName by rememberSaveable { mutableStateOf("RockyMediaCenter_Archiv") }
    var compressionLevel by rememberSaveable { mutableIntStateOf(6) }
    var archiveFormat by rememberSaveable { mutableStateOf("ZIP") }
    var archivePassword by remember { mutableStateOf("") }
    var editorEntry by remember { mutableStateOf<ExplorerEntry?>(null) }
    var editorPane by remember { mutableStateOf<ExplorerPaneState?>(null) }
    var editorText by remember { mutableStateOf("") }
    var editorPreview by remember { mutableStateOf(false) }
    var imageEntry by remember { mutableStateOf<ExplorerEntry?>(null) }
    var infoEntry by remember { mutableStateOf<ExplorerEntry?>(null) }
    var infoPane by remember { mutableStateOf<ExplorerPaneState?>(null) }
    var infoDirectorySize by remember { mutableStateOf<Long?>(null) }
    var infoSizeLoading by remember { mutableStateOf(false) }
    val iadbStatus by NebulaIadbBridge.status.collectAsState()
    var storagePermissionGranted by remember { mutableStateOf(hasExplorerStorageAccess(context)) }
    val scope = rememberCoroutineScope()
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val active = if (activePane == 0) left else right
    val activeItems = if (activePane == 0) leftItems else rightItems
    fun categoryMatches(entry: ExplorerEntry): Boolean {
        if (entry.isDirectory) return true
        val ext = entry.name.substringAfterLast('.', "").lowercase()
        val image = entry.mimeType.startsWith("image/") || ext in setOf("jpg","jpeg","png","gif","webp","bmp","heic","heif","tif","tiff")
        val video = entry.mimeType.startsWith("video/") || ext in setOf("mp4","mkv","mov","avi","webm","3gp","m4v")
        return when (vaultCategory) {
            "Bilder" -> image
            "Videos" -> video
            else -> !image && !video
        }
    }
    val shownLeftItems = if (selectionMode) leftItems.filter(::categoryMatches) else leftItems
    val shownRightItems = if (selectionMode) rightItems.filter(::categoryMatches) else rightItems
    val destination = if (activePane == 0) right else left
    val activeLoading = if (activePane == 0) leftLoading else rightLoading

    fun savePane(key: String, pane: ExplorerPaneState) {
        prefs.edit().putString("${key}_tree", pane.tree)
            .putString("${key}_doc", pane.documentId)
            .putString("${key}_names", JSONArray(pane.pathNames).toString())
            .putString("${key}_ids", JSONArray(pane.documentIds).toString())
            .putString("${key}_root", pane.rootName)
            .putString("${key}_adb", pane.adbPath)
            .putString("${key}_file", pane.filePath).apply()
    }
    fun setPane(index: Int, pane: ExplorerPaneState) {
        if (index == 0) left = pane else right = pane
        savePane(if (index == 0) "left" else "right", pane)
        selectedIds = emptySet()
    }
    fun refreshPane(index: Int, pane: ExplorerPaneState) {
        if (!pane.ready) return
        if (index == 0) leftLoading = true else rightLoading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { listExplorerChildren(context, pane) }
            }
            if (index == 0) {
                leftItems = result.getOrDefault(emptyList())
                leftLoading = false
            } else {
                rightItems = result.getOrDefault(emptyList())
                rightLoading = false
            }
            result.exceptionOrNull()?.let { status = context.getString(R.string.explorer_status_folder_read_failed) }
        }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val rootId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
            val root = ExplorerPaneState(tree = uri.toString(), documentId = rootId, documentIds = listOf(rootId), rootName = uri.lastPathSegment?.substringAfterLast(':') ?: context.getString(R.string.explorer_storage))
            setPane(activePane, root)
            refreshPane(activePane, root)
        }
    }

    LaunchedEffect(directStorageUsable, left.ready) {
        if (!directStorageUsable && !left.ready) {
            status = context.getString(R.string.explorer_status_storage_unreadable)
            treePicker.launch(null)
        }
    }

    val requestManageStorage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        storagePermissionGranted = hasExplorerStorageAccess(context)
        if (canUseDirectInternalStorage(context)) {
            status = context.getString(R.string.explorer_status_storage_granted)
            val root = defaultExplorerInternalPane()
            setPane(activePane, root)
            refreshPane(activePane, root)
        } else {
            status = context.getString(R.string.explorer_status_storage_unavailable)
            treePicker.launch(active.treeUri)
        }
    }

    fun requestAllFilesAccessOrSaf() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + context.packageName))
            runCatching { requestManageStorage.launch(intent) }
                .onFailure {
                    status = context.getString(R.string.explorer_status_settings_unavailable)
                    treePicker.launch(active.treeUri)
                }
        } else if (canUseDirectInternalStorage(context)) {
            storagePermissionGranted = hasExplorerStorageAccess(context)
            val root = defaultExplorerInternalPane()
            setPane(activePane, root)
            refreshPane(activePane, root)
            status = context.getString(R.string.explorer_status_storage_available)
        } else {
            storagePermissionGranted = hasExplorerStorageAccess(context)
            status = context.getString(R.string.explorer_status_storage_denied)
            treePicker.launch(active.treeUri)
        }
    }

    LaunchedEffect(left.tree, left.documentId, left.adbPath, left.filePath) { refreshPane(0, left) }
    LaunchedEffect(right.tree, right.documentId, right.adbPath, right.filePath) { refreshPane(1, right) }

    fun runOperation(label: String, onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block() } }
            busy = false
            status = result.fold({ context.getString(R.string.explorer_status_operation_success, label) }, { context.getString(R.string.explorer_status_operation_failed, label) })
            if (result.isSuccess) onSuccess()
            refreshPane(activePane, active)
            if (destination.ready) refreshPane(1 - activePane, destination)
            selectedIds = emptySet()
        }
    }

    fun openEntry(entry: ExplorerEntry, pane: ExplorerPaneState) {
        if (entry.isDirectory) return
        val extension = entry.name.substringAfterLast('.', "").lowercase()
        val isImage = entry.mimeType.startsWith("image/") || extension in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
        val isText = entry.mimeType.startsWith("text/") || extension in setOf(
            "txt", "log", "ini", "cfg", "conf", "xml", "json", "csv", "md", "html", "htm",
            "css", "js", "kt", "java", "cpp", "h", "c", "py", "sh", "yaml", "yml", "properties"
        )
        when {
            isImage -> imageEntry = entry
            isText -> scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        require(entry.size <= 2L * 1024L * 1024L || entry.size == 0L) {
                            context.getString(R.string.explorer_status_file_too_large)
                        }
                        openExplorerSourceInput(context, pane, entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                    }
                }
                result.onSuccess {
                    editorEntry = entry
                    editorPane = pane
                    editorText = it
                    editorPreview = false
                }.onFailure { status = context.getString(R.string.explorer_status_file_open_failed) }
            }
            else -> status = context.getString(R.string.explorer_status_preview_unavailable, entry.name)
        }
    }

    fun transferVaultSelection(moveAfterCopy: Boolean) {
        if (busy || !selectionMode) return
        val target = File(vaultTargetPath)
        val chosen = activeItems.filter { it.id in selectedIds && !it.isDirectory && categoryMatches(it) }
        if (chosen.isEmpty()) return
        busy = true
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) {
                val created = mutableListOf<File>()
                try {
                    check(target.isDirectory || target.mkdirs()) { "Vault-Zielordner ist nicht verfügbar." }
                    chosen.forEach { entry ->
                        val clean = entry.name.substringAfterLast('/').substringAfterLast('\\')
                            .map { character ->
                                if (character.code < 32 || character in charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')) '_' else character
                            }.joinToString("").trim().trim('.')
                            .ifBlank { "Datei_${System.currentTimeMillis()}" }
                        val base = clean.substringBeforeLast('.', clean)
                        val ext = clean.substringAfterLast('.', "").let { if (it.isBlank() || it == clean) "" else ".$it" }
                        var dest = File(target, clean)
                        var suffix = 1
                        while (dest.exists()) { dest = File(target, "$base (Kopie $suffix)$ext"); suffix++ }
                        created += dest
                        val digestSource = MessageDigest.getInstance("SHA-256")
                        var sourceBytes = 0L
                        openExplorerSourceInput(context, active, entry).use { input ->
                            dest.outputStream().buffered().use { output ->
                                val buffer = ByteArray(1024 * 1024)
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                    digestSource.update(buffer, 0, count)
                                    sourceBytes += count
                                }
                            }
                        }
                        check(dest.length() == sourceBytes) { "Größenprüfung fehlgeschlagen: ${entry.name}" }
                        val digestTarget = MessageDigest.getInstance("SHA-256")
                        dest.inputStream().buffered().use { input ->
                            val buffer = ByteArray(1024 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                digestTarget.update(buffer, 0, count)
                            }
                        }
                        check(digestSource.digest().contentEquals(digestTarget.digest())) { "Prüfsummen stimmen nicht: ${entry.name}" }
                    }
                } catch (copyFailure: Throwable) {
                    created.forEach { runCatching { it.delete() } }
                    throw copyFailure
                }
                var deletionFailures = 0
                if (moveAfterCopy) {
                    chosen.forEach { entry ->
                        if (!runCatching { deleteExplorerEntryFromPane(context, active, entry) }.isSuccess) {
                            deletionFailures++
                        }
                    }
                }
                Triple(created.size, deletionFailures, created)
            } }
            busy = false
            result.onSuccess { (count, deletionFailures, _) ->
                status = when {
                    !moveAfterCopy -> "$count Datei(en) mit SHA-256 geprüft in den Tresor kopiert."
                    deletionFailures == 0 -> "$count Datei(en) geprüft übertragen; alle Originale gelöscht."
                    else -> "$count Datei(en) geprüft kopiert. $deletionFailures Original(e) konnten nicht gelöscht werden; die Tresorkopien bleiben erhalten."
                }
                hostActivity?.setResult(Activity.RESULT_OK)
                hostActivity?.finish()
            }.onFailure { failure ->
                status = "Kopieren fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}. Alle Originale blieben unangetastet."
                selectedIds = emptySet()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(ExplorerBlack).statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (isLandscape) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.explorer_title), color = ExplorerBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text(stringResource(R.string.explorer_file_management), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = ExplorerPanel, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ExplorerBlue.copy(alpha = .45f))) {
                        Row(Modifier.clickable { requestAllFilesAccessOrSaf() }.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storage, null, tint = ExplorerBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.explorer_storage), color = Color.White, fontSize = 11.sp)
                        }
                    }
                    Surface(color = ExplorerPanel, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ExplorerBlue.copy(alpha = .45f))) {
                        Row(Modifier.clickable {
                            if (NebulaIadbBridge.isConnected()) {
                                showAdbRoots = true
                                scope.launch {
                                    val roots = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val array = JSONArray(NebulaIadbBridge.listAccessibleRootsJson())
                                            (0 until array.length()).mapNotNull { index ->
                                                val item = array.optJSONObject(index) ?: return@mapNotNull null
                                                item.optString("name") to item.optString("path")
                                            }
                                        }
                                    }
                                    adbRoots = roots.getOrDefault(emptyList())
                                    roots.exceptionOrNull()?.let { status = context.getString(R.string.explorer_status_adb_failed) }
                                }
                            } else NebulaIadbBridge.connect(context)
                        }.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, null, tint = ExplorerBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("iAdb", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                Text(iadbStatus, color = ExplorerMuted, fontSize = 8.sp, maxLines = 1)
            }
            Spacer(Modifier.width(7.dp))
            TextButton(onClick = { gridView = !gridView }) {
                Text(if (gridView) stringResource(R.string.explorer_list) else stringResource(R.string.explorer_tiles), color = ExplorerBlue, fontSize = 11.sp)
            }
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.explorer_action_sort_options), tint = ExplorerMuted)
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false },
                    modifier = Modifier.background(ExplorerPanel)) {
                    Text(stringResource(R.string.explorer_sort_order), color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    listOf("Name" to stringResource(R.string.explorer_name), "Date" to stringResource(R.string.explorer_date), "Size" to stringResource(R.string.explorer_size), "Type" to stringResource(R.string.explorer_type_label)).forEach { (key, label) ->
                        DropdownMenuItem(text = { Text(label, color = if (sortMode == key) ExplorerBlue else Color.White) },
                            onClick = { sortMode = key; descending = false; selectedIds = emptySet(); showSortMenu = false })
                    }
                    HorizontalDivider(color = ExplorerBlue.copy(alpha = .25f))
                    DropdownMenuItem(text = { Text(stringResource(R.string.explorer_descending), color = Color.White) },
                        trailingIcon = { Checkbox(checked = descending, onCheckedChange = { descending = it }, colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                        onClick = { descending = !descending })
                    DropdownMenuItem(text = { Text(stringResource(R.string.explorer_folders_first), color = Color.White) },
                        trailingIcon = { Checkbox(checked = foldersFirst, onCheckedChange = { foldersFirst = it }, colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                        onClick = { foldersFirst = !foldersFirst })

                }
            }
        }

        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.explorer_title), color = ExplorerBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text(stringResource(R.string.explorer_file_management), color = Color.White, fontSize = 21.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.explorer_action_sort_options), tint = ExplorerMuted)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(ExplorerPanel)) {
                        Text(stringResource(R.string.explorer_sort_order), color = Color.White, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        listOf("Name" to stringResource(R.string.explorer_name), "Date" to stringResource(R.string.explorer_date),
                            "Size" to stringResource(R.string.explorer_size), "Type" to stringResource(R.string.explorer_type_label)).forEach { (key, label) ->
                            DropdownMenuItem(text = { Text(label, color = if (sortMode == key) ExplorerBlue else Color.White) },
                                onClick = { sortMode = key; descending = false; selectedIds = emptySet(); showSortMenu = false })
                        }
                        HorizontalDivider(color = ExplorerBlue.copy(alpha = .25f))
                        DropdownMenuItem(text = { Text(stringResource(R.string.explorer_descending), color = Color.White) },
                            trailingIcon = { Checkbox(checked = descending, onCheckedChange = { descending = it },
                                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                            onClick = { descending = !descending })
                        DropdownMenuItem(text = { Text(stringResource(R.string.explorer_folders_first), color = Color.White) },
                            trailingIcon = { Checkbox(checked = foldersFirst, onCheckedChange = { foldersFirst = it },
                                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                            onClick = { foldersFirst = !foldersFirst })
                    }
                }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = ExplorerPanel, shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ExplorerBlue.copy(alpha = .45f))) {
                        Row(Modifier.clickable { requestAllFilesAccessOrSaf() }.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storage, null, tint = ExplorerBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.explorer_storage), color = Color.White, fontSize = 11.sp)
                        }
                    }
                    Surface(color = ExplorerPanel, shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ExplorerBlue.copy(alpha = .45f))) {
                        Row(Modifier.clickable {
                            if (NebulaIadbBridge.isConnected()) {
                                showAdbRoots = true
                                scope.launch {
                                    val roots = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val array = JSONArray(NebulaIadbBridge.listAccessibleRootsJson())
                                            (0 until array.length()).mapNotNull { index ->
                                                val item = array.optJSONObject(index) ?: return@mapNotNull null
                                                item.optString("name") to item.optString("path")
                                            }
                                        }
                                    }
                                    adbRoots = roots.getOrDefault(emptyList())
                                    roots.exceptionOrNull()?.let { status = context.getString(R.string.explorer_status_adb_failed) }
                                }
                            } else NebulaIadbBridge.connect(context)
                        }.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, null, tint = ExplorerBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("iAdb", color = Color.White, fontSize = 11.sp)
                        }
                    }
                    TextButton(onClick = { gridView = !gridView }) {
                        Text(if (gridView) stringResource(R.string.explorer_list) else stringResource(R.string.explorer_tiles),
                            color = ExplorerBlue, fontSize = 11.sp)
                    }
                }
                Text(iadbStatus, color = ExplorerMuted, fontSize = 8.sp, maxLines = 1,
                    modifier = Modifier.align(Alignment.End))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (isLandscape) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExplorerPane(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = stringResource(R.string.explorer_window_one), pane = left, items = shownLeftItems, loading = leftLoading,
                    active = activePane == 0, selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                    onActivate = { activePane = 0; selectedIds = emptySet() },
                    onOpen = { entry -> if (entry.isDirectory) {
                        val next = openExplorerFolder(left, entry)
                        setPane(0, next); refreshPane(0, next)
                    } else openEntry(entry, left) },
                    onBack = {
                        val next = parentExplorerFolder(left)
                        if (next != left) { setPane(0, next); refreshPane(0, next) }
                    },
                    onSelect = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                    onRefresh = { refreshPane(0, left) },
                    onPickRoot = { activePane = 0; treePicker.launch(left.treeUri) }
                )
                ExplorerPane(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = stringResource(R.string.explorer_window_two), pane = right, items = shownRightItems, loading = rightLoading,
                    active = activePane == 1, selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                    onActivate = { activePane = 1; selectedIds = emptySet() },
                    onOpen = { entry -> if (entry.isDirectory) {
                        val next = openExplorerFolder(right, entry)
                        setPane(1, next); refreshPane(1, next)
                    } else openEntry(entry, right) },
                    onBack = {
                        val next = parentExplorerFolder(right)
                        if (next != right) { setPane(1, next); refreshPane(1, next) }
                    },
                    onSelect = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                    onRefresh = { refreshPane(1, right) },
                    onPickRoot = { activePane = 1; treePicker.launch(right.treeUri) }
                )
            }
        } else {
            ExplorerPane(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                title = if (activePane == 0) stringResource(R.string.explorer_window_one) else stringResource(R.string.explorer_window_two),
                pane = active, items = if (selectionMode) activeItems.filter(::categoryMatches) else activeItems, loading = activeLoading, active = true,
                selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                onActivate = {}, onOpen = { entry -> if (entry.isDirectory) {
                    val next = openExplorerFolder(active, entry)
                    setPane(activePane, next); refreshPane(activePane, next)
                } else openEntry(entry, active) },
                onBack = {
                    val next = parentExplorerFolder(active)
                    if (next != active) { setPane(activePane, next); refreshPane(activePane, next) }
                },
                onSelect = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                onRefresh = { refreshPane(activePane, active) },
                onPickRoot = { treePicker.launch(active.treeUri) }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { activePane = 0; selectedIds = emptySet() }) { Text(stringResource(R.string.explorer_window_one), color = if (activePane == 0) ExplorerBlue else ExplorerMuted) }
                TextButton(onClick = { activePane = 1; selectedIds = emptySet() }) { Text(stringResource(R.string.explorer_window_two), color = if (activePane == 1) ExplorerBlue else ExplorerMuted) }
            }
        }
        Spacer(Modifier.height(7.dp))
        if (selectionMode) {
            val selectableFiles = activeItems.filter { !it.isDirectory && categoryMatches(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    selectedIds = if (selectedIds.containsAll(selectableFiles.map { it.id }) && selectableFiles.isNotEmpty()) emptySet()
                    else selectableFiles.map { it.id }.toSet()
                }, enabled = selectableFiles.isNotEmpty() && !busy) {
                    Text(if (selectableFiles.isNotEmpty() && selectedIds.containsAll(selectableFiles.map { it.id })) "Auswahl aufheben" else "Alle markieren", color = ExplorerBlue)
                }
                Spacer(Modifier.weight(1f))
                Text("${selectedIds.intersect(selectableFiles.map { it.id }.toSet()).size} ausgewählt", color = ExplorerMuted, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { transferVaultSelection(moveAfterCopy = false) },
                    enabled = selectedIds.any { id -> selectableFiles.any { it.id == id } } && !busy && vaultTargetPath.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Kopieren") }
                Button(
                    onClick = { transferVaultSelection(moveAfterCopy = true) },
                    enabled = selectedIds.any { id -> selectableFiles.any { it.id == id } } && !busy && vaultTargetPath.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Verschieben") }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            ExplorerAction(stringResource(R.string.explorer_action_new), Icons.Default.CreateNewFolder, enabled = active.ready && !busy) { nameValue = ""; dialog = "new" }
            ExplorerAction(stringResource(R.string.explorer_rename), Icons.Default.Edit, enabled = selectedIds.size == 1 && !busy) {
                nameValue = activeItems.firstOrNull { it.id in selectedIds }?.name.orEmpty(); dialog = "rename"
            }
            ExplorerAction(stringResource(R.string.explorer_action_copy), Icons.Default.ContentCopy, enabled = selectedIds.isNotEmpty() && !busy) {
                clipboardEntries = activeItems.filter { it.id in selectedIds }.map { active to it }
                status = context.getString(R.string.explorer_status_clipboard_copied, clipboardEntries.size)
            }
            ExplorerAction(stringResource(R.string.explorer_action_paste), Icons.Default.ContentCopy, enabled = clipboardEntries.isNotEmpty() && active.ready && !busy) {
                runOperation(context.getString(R.string.explorer_action_paste)) {
                    clipboardEntries.forEach { (sourcePane, entry) -> copyExplorerEntryBetween(context, sourcePane, entry, active) }
                }
            }
            ExplorerAction(stringResource(R.string.explorer_action_move), Icons.Default.DriveFileMove, enabled = selectedIds.isNotEmpty() && destination.ready && !busy) {
                runOperation(context.getString(R.string.explorer_action_move)) {
                    activeItems.filter { it.id in selectedIds }.forEach {
                        copyExplorerEntryBetween(context, active, it, destination)
                        deleteExplorerEntryFromPane(context, active, it)
                    }
                }
            }
            ExplorerAction(stringResource(R.string.explorer_action_info), Icons.Default.InsertDriveFile, enabled = selectedIds.size == 1) {
                infoPane = active; infoDirectorySize = null; infoEntry = activeItems.firstOrNull { it.id in selectedIds }
            }
            ExplorerAction(stringResource(R.string.menu_delete), Icons.Default.Delete, enabled = selectedIds.isNotEmpty() && !busy) { dialog = "delete" }
            ExplorerAction(stringResource(R.string.explorer_action_archive), Icons.Default.Folder, enabled = selectedIds.isNotEmpty() && !busy) {
                archiveName = activeItems.firstOrNull { it.id in selectedIds }?.name?.substringBeforeLast('.')?.ifBlank { "RockyMediaCenter_Archiv" } ?: "RockyMediaCenter_Archiv"
                dialog = "archive"
            }
            }
        }
        if (busy) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = ExplorerBlue, trackColor = ExplorerPanel)
        }
        status?.let {
            Text(it, color = ExplorerMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 5.dp).clickable { status = null })
        }
    }

    if (editorEntry != null && editorPane != null) {
        val currentEntry = editorEntry!!
        val currentPane = editorPane!!
        val isHtml = currentEntry.name.endsWith(".html", true) || currentEntry.name.endsWith(".htm", true)
        Dialog(onDismissRequest = { editorEntry = null; editorPane = null; editorPreview = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize().padding(10.dp), color = ExplorerBlack, shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ExplorerBlue.copy(alpha = .55f))) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(currentEntry.name, color = ExplorerBlue, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (editorPreview && isHtml) stringResource(R.string.explorer_html_preview) else stringResource(R.string.explorer_editor_text_utf8), color = ExplorerMuted, fontSize = 10.sp)
                        }
                        if (isHtml) TextButton(onClick = { editorPreview = !editorPreview }) {
                            Text(if (editorPreview) stringResource(R.string.explorer_source) else stringResource(R.string.explorer_preview), color = ExplorerBlue)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (editorPreview && isHtml) {
                        AndroidView(
                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                            factory = { viewContext ->
                                WebView(viewContext).apply {
                                    webViewClient = WebViewClient()
                                    settings.javaScriptEnabled = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.domStorageEnabled = false
                                }
                            },
                            update = { web -> web.loadDataWithBaseURL(null, editorText, "text/html", "UTF-8", null) }
                        )
                    } else {
                        BasicTextField(
                            value = editorText,
                            onValueChange = { editorText = it },
                            modifier = Modifier.weight(1f).fillMaxWidth().background(ExplorerPanel, RoundedCornerShape(8.dp)).padding(10.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFFE5EDF5), fontSize = 13.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                            decorationBox = { inner -> Box(Modifier.fillMaxSize()) { if (editorText.isEmpty()) Text(stringResource(R.string.explorer_file_content), color = ExplorerMuted); inner() } }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editorEntry = null; editorPane = null; editorPreview = false }) {
                            Text(stringResource(R.string.action_close), color = ExplorerMuted)
                        }
                        TextButton(enabled = !editorPreview, onClick = {
                            val content = editorText
                            runOperation(context.getString(R.string.action_save), onSuccess = { editorEntry = null; editorPane = null }) {
                                if (currentPane.filePath.isNotBlank()) {
                                    File(currentEntry.id).outputStream().use { it.write(content.toByteArray(Charsets.UTF_8)) }
                                } else if (currentPane.adbPath.isNotBlank()) {
                                    val descriptor = NebulaIadbBridge.openFile(currentEntry.id,
                                        ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
                                        ?: error("Datei kann nicht zum Schreiben geöffnet werden.")
                                    ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { it.write(content.toByteArray(Charsets.UTF_8)) }
                                } else {
                                    context.contentResolver.openOutputStream(currentEntry.uri, "wt")?.use {
                                        it.write(content.toByteArray(Charsets.UTF_8))
                                    } ?: error("Datei kann nicht gespeichert werden.")
                                }
                            }
                        }) { Text(stringResource(R.string.action_save), color = ExplorerBlue) }
                    }
                }
            }
        }
    }

    imageEntry?.let { entry ->
        Dialog(onDismissRequest = { imageEntry = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize().background(Color.Black), color = Color.Black) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(model = entry.uri, contentDescription = entry.name, modifier = Modifier.fillMaxSize())
                    TextButton(onClick = { imageEntry = null }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                        Text(stringResource(R.string.action_close), color = Color.White)
                    }
                    Text(entry.name, color = Color.White, fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = .65f)).fillMaxWidth().padding(10.dp))
                }
            }
        }
    }

    LaunchedEffect(infoEntry?.id, infoPane) {
        val entry = infoEntry
        val pane = infoPane
        if (entry?.isDirectory == true && pane != null) {
            infoSizeLoading = true
            infoDirectorySize = null
            val result = withContext(Dispatchers.IO) {
                runCatching { explorerEntryTotalSize(context, pane, entry) }
            }
            infoDirectorySize = result.getOrNull()
            infoSizeLoading = false
            result.exceptionOrNull()?.let { status = context.getString(R.string.explorer_status_directory_size_failed) }
        } else {
            infoDirectorySize = entry?.size
            infoSizeLoading = false
        }
    }

    infoEntry?.let { entry ->
        val displaySize = if (entry.isDirectory) infoDirectorySize else entry.size
        val infoPath = infoPane?.let { pane ->
            pane.filePath.ifBlank { pane.adbPath.ifBlank { pane.pathNames.joinToString("/") } }
        }.orEmpty()
        AlertDialog(
            onDismissRequest = { infoEntry = null; infoPane = null },
            containerColor = ExplorerPanel,
            title = { Text(stringResource(R.string.explorer_file_info), color = ExplorerBlue) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.explorer_type_label) + ": ${if (entry.isDirectory) stringResource(R.string.explorer_folder) else entry.mimeType}", color = ExplorerMuted)
                    Text(
                        stringResource(R.string.explorer_size_label) + ": " + when {
                            infoSizeLoading -> stringResource(R.string.explorer_calculating)
                            displaySize != null -> Formatter.formatFileSize(context, displaySize)
                            else -> stringResource(R.string.explorer_unavailable)
                        },
                        color = ExplorerMuted
                    )
                    Text("${stringResource(R.string.explorer_modified)} ${if (entry.modified > 0) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.modified)) else stringResource(R.string.explorer_unknown_date)}", color = ExplorerMuted)
                    Text("${stringResource(R.string.explorer_path)} $infoPath", color = ExplorerMuted, fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { infoEntry = null; infoPane = null }) { Text(stringResource(R.string.action_close), color = ExplorerBlue) } }
        )
    }

    if (showAdbRoots) {
        AlertDialog(onDismissRequest = { showAdbRoots = false }, containerColor = ExplorerPanel,
            title = { Text(stringResource(R.string.explorer_adb_open), color = Color.White) },
            text = { Column {
                if (adbRoots.isEmpty()) Text(stringResource(R.string.explorer_adb_empty), color = ExplorerMuted)
                adbRoots.forEach { (label, path) ->
                    TextButton(onClick = { showAdbRoots = false; val root = ExplorerPaneState(documentId = path, rootName = label, adbPath = path); setPane(activePane, root); refreshPane(activePane, root) }) { Text(label, color = ExplorerBlue) }
                }
            } },
            confirmButton = { TextButton(onClick = { showAdbRoots = false }) { Text(stringResource(R.string.action_close), color = ExplorerMuted) } })
    }

    if (dialog == "new" || dialog == "rename") {
        AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = ExplorerPanel,
            title = { Text(if (dialog == "new") stringResource(R.string.explorer_new_folder) else stringResource(R.string.explorer_rename), color = Color.White) },
            text = { OutlinedTextField(value = nameValue, onValueChange = { nameValue = it }, singleLine = true,
                label = { Text(stringResource(R.string.explorer_name)) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ExplorerBlue, focusedLabelColor = ExplorerBlue)) },
            confirmButton = {
                TextButton(onClick = {
                    val action = dialog
                    val value = nameValue.trim()
                    dialog = null
                    if (value.isNotBlank()) runOperation(context.getString(if (action == "new") R.string.explorer_new_folder else R.string.explorer_rename)) {
                        if (action == "new") {
                            when {
                                active.filePath.isNotBlank() -> check(File(active.filePath, value).mkdirs()) { "Ordner konnte nicht angelegt werden" }
                                active.adbPath.isNotBlank() -> check(NebulaIadbBridge.createDirectory(File(active.adbPath, value).absolutePath)) { "Ordner konnte nicht angelegt werden" }
                                else -> DocumentsContract.createDocument(context.contentResolver, explorerParentUri(active), DocumentsContract.Document.MIME_TYPE_DIR, value)
                                    ?: error("Ordner konnte nicht angelegt werden")
                            }
                        } else {
                            val entry = activeItems.firstOrNull { it.id in selectedIds } ?: error("Keine Datei ausgewählt")
                            when {
                                active.filePath.isNotBlank() -> check(File(entry.id).renameTo(File(File(entry.id).parentFile, value))) { "Umbenennen fehlgeschlagen" }
                                active.adbPath.isNotBlank() -> check(NebulaIadbBridge.rename(entry.id, value)) { "Umbenennen fehlgeschlagen" }
                                else -> DocumentsContract.renameDocument(context.contentResolver, entry.uri, value)
                                    ?: error("Umbenennen wurde vom Speicheranbieter abgelehnt")
                            }
                        }
                    }
                }) { Text(stringResource(R.string.action_save), color = ExplorerBlue) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel), color = ExplorerMuted) } }
        )
    }
    if (dialog == "archive") {
        val selected = activeItems.filter { it.id in selectedIds }
        val selectedArchive = selected.singleOrNull()?.takeIf { !it.isDirectory && (it.name.endsWith(".zip", true) || it.name.endsWith(".7z", true) || it.name.endsWith(".rar", true)) }
        AlertDialog(
            onDismissRequest = { dialog = null; archivePassword = "" },
            containerColor = ExplorerPanel,
            title = { Text(stringResource(R.string.explorer_archive_manage), color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.explorer_pack_selection), color = ExplorerBlue, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf("ZIP", "7Z").forEach { format ->
                            Row(Modifier.clickable { archiveFormat = format }.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = archiveFormat == format, onClick = { archiveFormat = format }, colors = RadioButtonDefaults.colors(selectedColor = ExplorerBlue))
                                Text(format, color = Color.White)
                            }
                        }
                    }
                    OutlinedTextField(value = archiveName, onValueChange = { archiveName = it }, singleLine = true, label = { Text(stringResource(R.string.explorer_archive_name)) })
                    Text(stringResource(R.string.explorer_compression_level, compressionLevel, when (compressionLevel) { 0 -> stringResource(R.string.explorer_compression_store); 1, 2 -> stringResource(R.string.explorer_compression_fast); 3, 4, 5, 6 -> stringResource(R.string.explorer_compression_normal); 7, 8 -> stringResource(R.string.explorer_compression_high); else -> stringResource(R.string.explorer_compression_max) }), color = ExplorerMuted, fontSize = 12.sp)
                    Slider(value = compressionLevel.toFloat(), onValueChange = { compressionLevel = it.toInt().coerceIn(0, 9) }, valueRange = 0f..9f, steps = 8)
                    OutlinedTextField(value = archivePassword, onValueChange = { archivePassword = it }, singleLine = true, label = { Text(stringResource(R.string.explorer_password_optional)) })
                    if (archiveFormat == "7Z") Text(stringResource(R.string.explorer_7z_encryption_notice), color = ExplorerMuted, fontSize = 10.sp)
                    if (selectedArchive != null) {
                        Divider(color = ExplorerBlue.copy(alpha = .25f))
                        TextButton(onClick = {
                            dialog = null
                            runOperation(context.getString(R.string.explorer_extract_here)) {
                                val password = archivePassword.takeIf { it.isNotEmpty() }
                                when {
                                    selectedArchive.name.endsWith(".7z", true) -> extractExplorerSevenZip(context, active, selectedArchive, password?.toCharArray())
                                    selectedArchive.name.endsWith(".rar", true) -> extractExplorerRar(context, active, selectedArchive, password)
                                    else -> extractExplorerZip(context, active, selectedArchive, password?.toCharArray())
                                }
                            }
                        }) { Text(stringResource(R.string.explorer_extract_here), color = ExplorerBlue) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                val extension = if (archiveFormat == "7Z") ".7z" else ".zip"
                val name = archiveName.trim().removeSuffix(".zip").removeSuffix(".7z").ifBlank { "RockyMediaCenter_Archiv" } + extension
                dialog = null
                runOperation(context.getString(R.string.explorer_pack) + " " + archiveFormat) {
                    if (archiveFormat == "7Z") createExplorerSevenZip(context, active, selected, name, compressionLevel)
                    else createExplorerZip(context, active, selected, name, compressionLevel, archivePassword.takeIf { it.isNotEmpty() }?.toCharArray())
                }
            }) { Text(stringResource(R.string.explorer_pack), color = ExplorerBlue) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_close), color = ExplorerMuted) } }
        )
    }
    if (dialog == "delete") {
        AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = ExplorerPanel,
            title = { Text(stringResource(R.string.explorer_delete_selected), color = Color.White) },
            text = { Text(stringResource(R.string.explorer_delete_confirm), color = ExplorerMuted) },
            confirmButton = { TextButton(onClick = {
                dialog = null
                runOperation(context.getString(R.string.menu_delete)) {
                    activeItems.filter { it.id in selectedIds }.forEach { deleteExplorerEntryFromPane(context, active, it) }
                }
            }) { Text(stringResource(R.string.menu_delete), color = Color(0xFFFF6B6B)) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel), color = ExplorerMuted) } }
        )
    }
}

@Composable
private fun ExplorerPane(
    modifier: Modifier,
    title: String,
    pane: ExplorerPaneState,
    items: List<ExplorerEntry>,
    loading: Boolean,
    active: Boolean,
    selected: Set<String>,
    query: String,
    sortMode: String,
    descending: Boolean,
    foldersFirst: Boolean,
    gridView: Boolean,
    onActivate: () -> Unit,
    onOpen: (ExplorerEntry) -> Unit,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onPickRoot: () -> Unit
) {
    val visible = items.filter { it.name.contains(query, true) }.let { list ->
        val sorted = when (sortMode) {
            "Size" -> list.sortedBy { it.size }
            "Date" -> list.sortedBy { it.modified }
            "Type" -> list.sortedBy { it.mimeType.substringBefore('/').lowercase() + "/" + it.name.substringAfterLast('.', "").lowercase() }
            else -> list.sortedBy { it.name.lowercase() }
        }
        val grouped = if (foldersFirst) sorted.sortedBy { !it.isDirectory } else sorted
        if (descending) grouped.reversed() else grouped
    }
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(ExplorerPanel)
        .border(BorderStroke(if (active) 1.5.dp else 1.dp, if (active) ExplorerBlue else ExplorerBlue.copy(alpha = .22f)), RoundedCornerShape(12.dp))
    ) {
        Row(Modifier.fillMaxWidth().background(ExplorerCard).clickable { onActivate() }.padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = ExplorerBlue, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onBack, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.ArrowBack, stringResource(R.string.explorer_action_back), tint = ExplorerMuted, modifier = Modifier.size(17.dp)) }
            IconButton(onClick = onRefresh, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.Refresh, stringResource(R.string.explorer_action_refresh), tint = ExplorerMuted, modifier = Modifier.size(17.dp)) }
            IconButton(onClick = onPickRoot, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.Storage, stringResource(R.string.explorer_action_choose_storage), tint = ExplorerBlue, modifier = Modifier.size(17.dp)) }
        }
        Text(
            if (!pane.ready) stringResource(R.string.explorer_status_no_storage_selected) else listOf(pane.rootName).plus(pane.pathNames).filter { it.isNotBlank() }.joinToString("  ›  "),
            color = ExplorerMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)
        )
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ExplorerBlue) }
            !pane.ready -> Box(Modifier.fillMaxSize().clickable(onClick = onPickRoot), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Storage, null, tint = ExplorerBlue, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.explorer_select_storage), color = Color.White, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.explorer_storage_options), color = ExplorerMuted, fontSize = 10.sp)
                }
            }
            visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (query.isBlank()) stringResource(R.string.explorer_folder_empty) else stringResource(R.string.explorer_no_results), color = ExplorerMuted, fontSize = 12.sp)
            }
            else -> if (gridView) {
                LazyVerticalGrid(columns = GridCells.Adaptive(112.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)) {
                    gridItems(visible, key = { it.id }) { entry ->
                        ExplorerEntryCard(entry, selected = entry.id in selected, grid = true,
                            onOpen = { onOpen(entry) }, onSelect = { onSelect(entry.id) })
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp), contentPadding = PaddingValues(vertical = 5.dp)) {
                    items(visible, key = { it.id }) { entry ->
                        ExplorerEntryCard(entry, selected = entry.id in selected, grid = false,
                            onOpen = { onOpen(entry) }, onSelect = { onSelect(entry.id) })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(ExplorerCard).padding(horizontal = 9.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.explorer_items_count, visible.size), color = ExplorerMuted, fontSize = 9.sp)
            Text(Formatter.formatFileSize(androidx.compose.ui.platform.LocalContext.current, visible.sumOf { it.size }), color = ExplorerBlue, fontSize = 9.sp)
        }
    }
}

@Composable
private fun ExplorerEntryCard(entry: ExplorerEntry, selected: Boolean, grid: Boolean, onOpen: () -> Unit, onSelect: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isImage = !entry.isDirectory && (entry.mimeType.startsWith("image/") ||
        entry.name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic"))
    if (grid) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(if (selected) Color(0xFF10263A) else ExplorerCard)
                .clickable(onClick = onOpen).padding(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isImage) AsyncImage(model = entry.uri, contentDescription = entry.name,
                modifier = Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(7.dp)))
            else Icon(if (entry.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile, null,
                tint = if (entry.isDirectory) ExplorerBlue else ExplorerMuted, modifier = Modifier.size(54.dp).padding(8.dp))
            Text(entry.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (entry.isDirectory) stringResource(R.string.explorer_folder) else Formatter.formatFileSize(context, entry.size),
                color = ExplorerMuted, fontSize = 9.sp)
            Checkbox(checked = selected, onCheckedChange = { onSelect() },
                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue, uncheckedColor = ExplorerMuted))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                .background(if (selected) Color(0xFF10263A) else ExplorerCard)
                .clickable(onClick = onOpen).padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isImage) AsyncImage(model = entry.uri, contentDescription = entry.name,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(6.dp)))
            else Icon(if (entry.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile, null,
                tint = if (entry.isDirectory) ExplorerBlue else ExplorerMuted, modifier = Modifier.size(27.dp))
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (entry.isDirectory) stringResource(R.string.explorer_folder) else Formatter.formatFileSize(context, entry.size),
                    color = ExplorerMuted, fontSize = 9.sp)
            }
            Checkbox(checked = selected, onCheckedChange = { onSelect() },
                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue, uncheckedColor = ExplorerMuted))
        }
    }
}

@Composable
private fun RowScope.ExplorerAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
            .background(if (enabled) ExplorerCard else ExplorerPanel)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = if (enabled) ExplorerBlue else ExplorerMuted.copy(alpha = .4f), modifier = Modifier.size(18.dp))
        Text(label, color = if (enabled) Color.White else ExplorerMuted.copy(alpha = .4f), fontSize = 7.sp, lineHeight = 8.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

private fun canUseDirectInternalStorage(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) return false
    if (Build.VERSION.SDK_INT in Build.VERSION_CODES.M until Build.VERSION_CODES.R &&
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
    ) return false
    val root = runCatching { Environment.getExternalStorageDirectory().canonicalFile }
        .getOrElse { File("/storage/emulated/0") }
    return root.isDirectory && root.canRead() && runCatching { root.listFiles() != null }.getOrDefault(false)
}

private fun hasExplorerStorageAccess(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager() ||
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

private fun defaultExplorerInternalPane(): ExplorerPaneState {
    val root = runCatching { Environment.getExternalStorageDirectory().canonicalFile }
        .getOrElse { File("/storage/emulated/0") }
    return ExplorerPaneState(
        documentId = root.absolutePath,
        documentIds = listOf(root.absolutePath),
        rootName = "Interner Speicher",
        filePath = root.absolutePath
    )
}

private fun loadExplorerPane(prefs: android.content.SharedPreferences, key: String): ExplorerPaneState {
    val names = runCatching {
        val array = JSONArray(prefs.getString("${key}_names", "[]"))
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())
    return ExplorerPaneState(
        tree = prefs.getString("${key}_tree", "").orEmpty(),
        documentId = prefs.getString("${key}_doc", "").orEmpty(),
        pathNames = names,
        documentIds = runCatching { val ids = JSONArray(prefs.getString("${key}_ids", "[]")); (0 until ids.length()).map { ids.getString(it) } }.getOrDefault(emptyList()),
        rootName = prefs.getString("${key}_root", "").orEmpty(),
        adbPath = prefs.getString("${key}_adb", "").orEmpty(),
        filePath = prefs.getString("${key}_file", "").orEmpty()
    )
}

private fun listExplorerChildren(context: Context, pane: ExplorerPaneState): List<ExplorerEntry> {
    if (pane.filePath.isNotBlank()) {
        val folder = File(pane.filePath)
        check(folder.isDirectory) { "Kein Ordner oder nicht erreichbar: ${pane.filePath}" }
        val children = folder.listFiles() ?: error("Ordner kann nicht gelesen werden: ${pane.filePath}")
        return children.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }).map { file ->
            val mime = if (file.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR
                else java.net.URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"
            ExplorerEntry(file.absolutePath, file.name, Uri.fromFile(file), file.isDirectory, mime,
                if (file.isFile) file.length() else 0L, file.lastModified())
        }
    }
    if (pane.adbPath.isNotBlank()) {
        val array = JSONArray(NebulaIadbBridge.listFilesJson(pane.adbPath))
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val path = item.optString("path")
            ExplorerEntry(path, item.optString("name", File(path).name), Uri.fromFile(File(path)), item.optBoolean("directory"),
                if (item.optBoolean("directory")) DocumentsContract.Document.MIME_TYPE_DIR else "application/octet-stream",
                item.optLong("size"), item.optLong("modified"))
        }
    }
    val tree = pane.treeUri ?: return emptyList()
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, pane.documentId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )
    val result = mutableListOf<ExplorerEntry>()
    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        val modifiedIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (cursor.moveToNext()) {
            val id = cursor.getString(idIndex) ?: continue
            val name = cursor.getString(nameIndex) ?: "(Unbenannt)"
            val mime = cursor.getString(mimeIndex) ?: "application/octet-stream"
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            result += ExplorerEntry(id, name, uri, mime == DocumentsContract.Document.MIME_TYPE_DIR, mime,
                if (cursor.isNull(sizeIndex)) 0L else cursor.getLong(sizeIndex),
                if (cursor.isNull(modifiedIndex)) 0L else cursor.getLong(modifiedIndex))
        }
    }
    return result
}

private fun explorerEntryTotalSize(context: Context, pane: ExplorerPaneState, entry: ExplorerEntry): Long {
    if (!entry.isDirectory) return entry.size

    val childPane = when {
        pane.filePath.isNotBlank() -> pane.copy(documentId = entry.id, filePath = entry.id)
        pane.adbPath.isNotBlank() -> pane.copy(documentId = entry.id, adbPath = entry.id)
        else -> pane.copy(documentId = entry.id)
    }

    return listExplorerChildren(context, childPane).sumOf { child ->
        if (child.isDirectory) explorerEntryTotalSize(context, childPane, child) else child.size
    }
}

private fun explorerParentUri(pane: ExplorerPaneState): Uri =
    DocumentsContract.buildDocumentUriUsingTree(pane.treeUri!!, pane.documentId)

private fun openExplorerFolder(pane: ExplorerPaneState, entry: ExplorerEntry): ExplorerPaneState =
    when {
        pane.filePath.isNotBlank() -> pane.copy(documentId = entry.id, filePath = entry.id, pathNames = pane.pathNames + entry.name)
        pane.adbPath.isNotBlank() -> pane.copy(documentId = entry.id, adbPath = entry.id, pathNames = pane.pathNames + entry.name)
        else -> pane.copy(documentId = entry.id, pathNames = pane.pathNames + entry.name, documentIds = pane.documentIds + entry.id)
    }

private fun parentExplorerFolder(pane: ExplorerPaneState): ExplorerPaneState =
    if (pane.filePath.isNotBlank()) {
        val parent = File(pane.filePath).parentFile?.absolutePath ?: pane.filePath
        val root = pane.documentIds.firstOrNull() ?: pane.filePath
        if (pane.filePath == root || (parent != root && !parent.startsWith(root + File.separator))) pane
        else pane.copy(documentId = parent, filePath = parent, pathNames = pane.pathNames.dropLast(1))
    } else if (pane.adbPath.isNotBlank()) {
        if (pane.pathNames.isEmpty()) pane
        else {
            val parent = File(pane.adbPath).parentFile?.absolutePath ?: pane.adbPath
            pane.copy(documentId = parent, adbPath = parent, pathNames = pane.pathNames.dropLast(1))
        }
    } else {
        val ids = pane.documentIds.dropLast(1)
        val parentId = ids.lastOrNull() ?: pane.documentId
        pane.copy(documentId = parentId, pathNames = pane.pathNames.dropLast(1), documentIds = ids)
    }

private fun copyExplorerEntry(context: Context, sourceTree: Uri, entry: ExplorerEntry, targetTree: Uri, targetParentId: String) {
    val targetParent = DocumentsContract.buildDocumentUriUsingTree(targetTree, targetParentId)
    if (entry.isDirectory) {
        val created = DocumentsContract.createDocument(context.contentResolver, targetParent,
            DocumentsContract.Document.MIME_TYPE_DIR, entry.name) ?: error("Zielordner konnte nicht angelegt werden: ${entry.name}")
        val newId = DocumentsContract.getDocumentId(created)
        val childPane = ExplorerPaneState(tree = sourceTree.toString(), documentId = entry.id, rootName = entry.name)
        listExplorerChildren(context, childPane).forEach { child ->
            copyExplorerEntry(context, sourceTree, child, targetTree, newId)
        }
    } else {
        val created = DocumentsContract.createDocument(context.contentResolver, targetParent, entry.mimeType, entry.name)
            ?: error("Zieldatei konnte nicht angelegt werden: ${entry.name}")
        context.contentResolver.openInputStream(entry.uri)?.use { input ->
            context.contentResolver.openOutputStream(created, "w")?.use { output -> input.copyTo(output) }
                ?: error("Zieldatei kann nicht beschrieben werden: ${entry.name}")
        } ?: error("Quelldatei kann nicht gelesen werden: ${entry.name}")
    }
}

private fun deleteExplorerEntry(context: Context, tree: Uri, entry: ExplorerEntry) {
    if (entry.isDirectory) {
        val pane = ExplorerPaneState(tree = tree.toString(), documentId = entry.id, rootName = entry.name)
        listExplorerChildren(context, pane).forEach { child -> deleteExplorerEntry(context, tree, child) }
    }
    check(DocumentsContract.deleteDocument(context.contentResolver, entry.uri)) {
        "Löschen fehlgeschlagen: ${entry.name}"
    }
}

private fun extractExplorerRar(context: Context, pane: ExplorerPaneState, archive: ExplorerEntry, password: String?) {
    val work = File(context.cacheDir, "nebula-rar-${System.nanoTime()}")
    check(work.mkdirs()) { "Temporärer RAR-Arbeitsordner konnte nicht angelegt werden." }
    try {
        val archiveFile = File(work, archive.name)
        openExplorerSourceInput(context, pane, archive).use { input -> archiveFile.outputStream().use { input.copyTo(it) } }
        val extractedRoot = File(work, "extracted")
        check(extractedRoot.mkdirs()) { "Temporäres Entpackziel konnte nicht angelegt werden." }
        if (password.isNullOrEmpty()) com.github.junrar.Junrar.extract(archiveFile, extractedRoot)
        else com.github.junrar.Junrar.extract(archiveFile, extractedRoot, password)
        fun importFile(file: File, targetPane: ExplorerPaneState) {
            val canonicalRoot = extractedRoot.canonicalFile.toPath()
            val canonicalFile = file.canonicalFile.toPath()
            require(canonicalFile.startsWith(canonicalRoot)) { "RAR-Eintrag liegt außerhalb des Entpackordners." }
            require(!java.nio.file.Files.isSymbolicLink(file.toPath())) { "Symbolische Links werden aus RAR-Archiven nicht übernommen." }
            if (file.isDirectory) {
                val childPane = if (targetPane.filePath.isNotBlank()) {
                    val path = File(targetPane.filePath, file.name)
                    check(path.mkdir()) { "Ordner konnte nicht angelegt werden: ${path.absolutePath}" }
                    targetPane.copy(documentId = path.absolutePath, filePath = path.absolutePath, rootName = file.name)
                } else if (targetPane.adbPath.isNotBlank()) {
                    val path = File(targetPane.adbPath, file.name).absolutePath
                    check(NebulaIadbBridge.createDirectory(path) || File(path).isDirectory) { "Ordner konnte nicht angelegt werden: $path" }
                    targetPane.copy(documentId = path, adbPath = path, rootName = file.name)
                } else {
                    val created = DocumentsContract.createDocument(context.contentResolver, explorerParentUri(targetPane), DocumentsContract.Document.MIME_TYPE_DIR, file.name)
                        ?: error("Ordner konnte nicht angelegt werden: ${file.name}")
                    targetPane.copy(documentId = DocumentsContract.getDocumentId(created), rootName = file.name)
                }
                file.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { importFile(it, childPane) }
                    ?: error("Entpackter Ordner kann nicht gelesen werden: ${file.name}")
            } else if (file.isFile) {
                openExplorerTargetOutput(context, targetPane, file.name, java.net.URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream").use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                }
            }
        }
        extractedRoot.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { importFile(it, pane) }
            ?: error("RAR-Archiv enthält keine lesbaren Einträge.")
    } finally {
        work.deleteRecursively()
    }
}
private fun createExplorerSevenZip(context: Context, pane: ExplorerPaneState, selected: List<ExplorerEntry>, archiveName: String, preset: Int) {
    require(selected.isNotEmpty()) { "Keine Dateien ausgewählt." }
    val sources = mutableListOf<NebulaExplorerArchive.Source>()
    fun add(entry: ExplorerEntry, sourcePane: ExplorerPaneState, prefix: String) {
        val path = if (prefix.isEmpty()) entry.name else "$prefix/${entry.name}"
        if (entry.isDirectory) {
            sources += NebulaExplorerArchive.Source(path, true)
            val childPane = openExplorerFolder(sourcePane, entry)
            listExplorerChildren(context, childPane).forEach { child -> add(child, childPane, path) }
        } else {
            sources += NebulaExplorerArchive.Source(path, false) { openExplorerSourceInput(context, sourcePane, entry) }
        }
    }
    selected.forEach { add(it, pane, "") }
    openExplorerTargetOutput(context, pane, archiveName, "application/x-7z-compressed").use { output ->
        NebulaExplorerArchive.createSevenZip(output, context.cacheDir, sources.asSequence(), preset)
    }
}

private fun extractExplorerSevenZip(context: Context, pane: ExplorerPaneState, archive: ExplorerEntry, password: CharArray?) {
    val folders = mutableMapOf("" to pane)
    fun ensureFolder(relative: String): ExplorerPaneState {
        folders[relative]?.let { return it }
        val parentPath = relative.substringBeforeLast("/", "")
        val folderName = relative.substringAfterLast("/")
        val parent = ensureFolder(parentPath)
        val child = if (parent.filePath.isNotBlank()) {
            val path = File(parent.filePath, folderName)
            check(path.mkdir()) { "Ordner konnte nicht angelegt werden: ${path.absolutePath}" }
            parent.copy(documentId = path.absolutePath, filePath = path.absolutePath, rootName = folderName)
        } else if (parent.adbPath.isNotBlank()) {
            val path = File(parent.adbPath, folderName).absolutePath
            check(NebulaIadbBridge.createDirectory(path) || File(path).isDirectory) { "Ordner konnte nicht angelegt werden: $path" }
            parent.copy(documentId = path, adbPath = path, rootName = folderName)
        } else {
            val created = DocumentsContract.createDocument(context.contentResolver, explorerParentUri(parent), DocumentsContract.Document.MIME_TYPE_DIR, folderName)
                ?: error("Ordner konnte nicht angelegt werden: $folderName")
            parent.copy(documentId = DocumentsContract.getDocumentId(created), rootName = folderName)
        }
        folders[relative] = child
        return child
    }
    NebulaExplorerArchive.extractSevenZip(
        openExplorerSourceInput(context, pane, archive), context.cacheDir, password,
        createDirectory = { path -> ensureFolder(path) },
        openOutput = { path ->
            val parentPath = path.substringBeforeLast("/", "")
            val fileName = path.substringAfterLast("/")
            openExplorerTargetOutput(context, ensureFolder(parentPath), fileName, "application/octet-stream")
        }
    )
}
private fun createExplorerZip(context: Context, pane: ExplorerPaneState, selected: List<ExplorerEntry>, archiveName: String, compressionLevel: Int, password: CharArray?) {
    require(selected.isNotEmpty()) { "Keine Dateien ausgewählt." }
    val sources = mutableListOf<NebulaExplorerArchive.Source>()
    fun add(entry: ExplorerEntry, sourcePane: ExplorerPaneState, prefix: String) {
        val path = if (prefix.isEmpty()) entry.name else "$prefix/${entry.name}"
        if (entry.isDirectory) {
            sources += NebulaExplorerArchive.Source(path, true)
            val childPane = openExplorerFolder(sourcePane, entry)
            listExplorerChildren(context, childPane).forEach { child -> add(child, childPane, path) }
        } else {
            sources += NebulaExplorerArchive.Source(path, false) { openExplorerSourceInput(context, sourcePane, entry) }
        }
    }
    selected.forEach { add(it, pane, "") }
    openExplorerTargetOutput(context, pane, archiveName, "application/zip").use { output ->
        NebulaExplorerArchive.createZipArchive(output, context.cacheDir, sources.asSequence(), compressionLevel, password)
    }
}

private fun extractExplorerZip(context: Context, pane: ExplorerPaneState, archive: ExplorerEntry, password: CharArray?) {
    require(!archive.isDirectory && archive.name.endsWith(".zip", true)) { "Bitte ein ZIP-Archiv auswählen." }
    val folders = mutableMapOf("" to pane)
    fun ensureFolder(relative: String): ExplorerPaneState {
        folders[relative]?.let { return it }
        val parentPath = relative.substringBeforeLast("/", "")
        val folderName = relative.substringAfterLast("/")
        val parent = ensureFolder(parentPath)
        val child = if (parent.filePath.isNotBlank()) {
            val path = File(parent.filePath, folderName)
            check(path.mkdir()) { "Ordner konnte nicht angelegt werden: ${path.absolutePath}" }
            parent.copy(documentId = path.absolutePath, filePath = path.absolutePath, rootName = folderName)
        } else if (parent.adbPath.isNotBlank()) {
            val path = File(parent.adbPath, folderName).absolutePath
            check(NebulaIadbBridge.createDirectory(path) || File(path).isDirectory) { "Ordner konnte nicht angelegt werden: $path" }
            parent.copy(documentId = path, adbPath = path, rootName = folderName)
        } else {
            val created = DocumentsContract.createDocument(context.contentResolver, explorerParentUri(parent), DocumentsContract.Document.MIME_TYPE_DIR, folderName)
                ?: error("Ordner konnte nicht angelegt werden: $folderName")
            parent.copy(documentId = DocumentsContract.getDocumentId(created), rootName = folderName)
        }
        folders[relative] = child
        return child
    }
    openExplorerSourceInput(context, pane, archive).use { input ->
        NebulaExplorerArchive.extractZipArchive(
            input, context.cacheDir, password,
            createDirectory = { path -> ensureFolder(path) },
            openOutput = { path ->
                val parentPath = path.substringBeforeLast("/", "")
                val fileName = path.substringAfterLast("/")
                openExplorerTargetOutput(context, ensureFolder(parentPath), fileName, "application/octet-stream")
            }
        )
    }
}
private fun createExplorerChildFolder(context: Context, parent: ExplorerPaneState, name: String): ExplorerPaneState {
    return when {
        parent.filePath.isNotBlank() -> {
            val path = File(parent.filePath, name)
            check(path.mkdir()) { "Zielordner konnte nicht angelegt werden: ${path.absolutePath}" }
            parent.copy(documentId = path.absolutePath, filePath = path.absolutePath, rootName = name)
        }
        parent.adbPath.isNotBlank() -> {
            val path = File(parent.adbPath, name).absolutePath
            check(NebulaIadbBridge.createDirectory(path)) { "Zielordner konnte nicht angelegt werden: $path" }
            parent.copy(documentId = path, adbPath = path, rootName = name)
        }
        else -> {
            val created = DocumentsContract.createDocument(
                context.contentResolver, explorerParentUri(parent), DocumentsContract.Document.MIME_TYPE_DIR, name
            ) ?: error("Zielordner konnte nicht angelegt werden: $name")
            parent.copy(documentId = DocumentsContract.getDocumentId(created), rootName = name)
        }
    }
}

private fun copyExplorerEntryBetween(
    context: Context,
    sourcePane: ExplorerPaneState,
    entry: ExplorerEntry,
    targetPane: ExplorerPaneState
) {
    val sameBackendFile = sourcePane.filePath.isNotBlank() && targetPane.filePath.isNotBlank()
    val sameBackendAdb = sourcePane.adbPath.isNotBlank() && targetPane.adbPath.isNotBlank()
    if (sameBackendFile) {
        val source = File(entry.id)
        val target = File(targetPane.filePath, entry.name)
        if (source.isDirectory) {
            check(source.copyRecursively(target, overwrite = false)) { "Kopieren fehlgeschlagen: ${entry.name}" }
        } else {
            source.copyTo(target, overwrite = false)
        }
        return
    }
    if (sameBackendAdb) {
        check(NebulaIadbBridge.copy(entry.id, File(targetPane.adbPath, entry.name).absolutePath)) {
            "Kopieren fehlgeschlagen: ${entry.name}"
        }
        return
    }
    if (entry.isDirectory) {
        val targetChild = createExplorerChildFolder(context, targetPane, entry.name)
        val sourceChild = openExplorerFolder(sourcePane, entry)
        listExplorerChildren(context, sourceChild).forEach { child ->
            copyExplorerEntryBetween(context, sourceChild, child, targetChild)
        }
    } else {
        val output = openExplorerTargetOutput(context, targetPane, entry.name, entry.mimeType)
        output.use { destination ->
            openExplorerSourceInput(context, sourcePane, entry).use { source -> source.copyTo(destination) }
        }
    }
}

private fun openExplorerSourceInput(context: Context, pane: ExplorerPaneState, entry: ExplorerEntry): java.io.InputStream {
    if (pane.filePath.isNotBlank()) return File(entry.id).inputStream()
    if (pane.adbPath.isNotBlank()) {
        val descriptor = NebulaIadbBridge.openFile(entry.id, ParcelFileDescriptor.MODE_READ_ONLY)
            ?: error("Datei kann nicht geöffnet werden: ${entry.name}")
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
    }
    return context.contentResolver.openInputStream(entry.uri)
        ?: error("Datei kann nicht gelesen werden: ${entry.name}")
}

private fun openExplorerTargetOutput(
    context: Context,
    pane: ExplorerPaneState,
    fileName: String,
    mimeType: String
): java.io.OutputStream {
    if (pane.filePath.isNotBlank()) {
        val target = File(pane.filePath, fileName)
        check(!target.exists()) { "Zieldatei existiert bereits: $fileName" }
        return target.outputStream()
    }
    if (pane.adbPath.isNotBlank()) {
        val target = File(pane.adbPath, fileName).absolutePath
        check(!File(target).exists()) { "Zieldatei existiert bereits: $fileName" }
        val descriptor = NebulaIadbBridge.openFile(
            target,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE
        ) ?: error("Zieldatei kann nicht angelegt werden: $target")
        return ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
    }
    val created = DocumentsContract.createDocument(
        context.contentResolver, explorerParentUri(pane), mimeType, fileName
    ) ?: error("Zieldatei kann nicht angelegt werden: $fileName")
    return context.contentResolver.openOutputStream(created, "w")
        ?: error("Zieldatei kann nicht beschrieben werden: $fileName")
}

private fun deleteExplorerEntryFromPane(context: Context, pane: ExplorerPaneState, entry: ExplorerEntry) {
    if (pane.filePath.isNotBlank()) {
        check(File(entry.id).deleteRecursively()) { "Löschen fehlgeschlagen: ${entry.name}" }
    } else if (pane.adbPath.isNotBlank()) {
        check(NebulaIadbBridge.delete(entry.id)) { "Löschen fehlgeschlagen: ${entry.name}" }
    } else {
        deleteExplorerEntry(context, pane.treeUri!!, entry)
    }
}
