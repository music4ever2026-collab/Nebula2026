package de.firetvstick2k2.nebulastream

import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import coil.compose.AsyncImage
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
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
import java.io.IOException

private val ExplorerBlack = Color(0xFF000000)
private val ExplorerPanel = Color(0xFF080B12)
private val ExplorerBlue = Color(0xFF00A8FF)
private val ExplorerMuted = Color(0xFF9AA9B8)
private val ExplorerCard = Color(0xFF0B1420)

private const val ExplorerParentEntryId = "__nebula_parent__"

private data class ExplorerEntry(
    val id: String,
    val name: String,
    val uri: Uri,
    val isDirectory: Boolean,
    val mimeType: String,
    val size: Long,
    val modified: Long,
    val isSymbolicLink: Boolean = false
)

internal data class ExplorerPaneState(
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

// Beide Commander-Fenster benutzen dieselbe Start- und Zugriffslogik.
internal fun resolveExplorerInitialPane(
    saved: ExplorerPaneState,
    directRoot: ExplorerPaneState?
): ExplorerPaneState =
    saved.takeIf { it.ready && (it.filePath.isBlank() || directRoot != null || it.adbPath.isNotBlank()) }
        ?: directRoot ?: ExplorerPaneState()

@Composable
fun NebulaExplorerScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("nebula_explorer", Context.MODE_PRIVATE) }
    var directStorageUsable by remember(context) { mutableStateOf(canUseDirectInternalStorage(context)) }
    val defaultInternalPane = remember(context) {
        if (directStorageUsable) defaultExplorerInternalPane() else null
    }
    var left by remember { mutableStateOf(resolveExplorerInitialPane(loadExplorerPane(prefs, "left"), defaultInternalPane)) }
    var right by remember { mutableStateOf(resolveExplorerInitialPane(loadExplorerPane(prefs, "right"), defaultInternalPane)) }
    var activePane by rememberSaveable { mutableIntStateOf(0) }
    var storageChooserPane by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingTreePane by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingManagePane by rememberSaveable { mutableStateOf<Int?>(null) }
    var leftItems by remember { mutableStateOf<List<ExplorerEntry>>(emptyList()) }
    var rightItems by remember { mutableStateOf<List<ExplorerEntry>>(emptyList()) }
    var leftLoading by remember { mutableStateOf(false) }
    var rightLoading by remember { mutableStateOf(false) }
    var leftRefreshGeneration by remember { mutableIntStateOf(0) }
    var rightRefreshGeneration by remember { mutableIntStateOf(0) }
    var leftReadError by remember { mutableStateOf<String?>(null) }
    var rightReadError by remember { mutableStateOf<String?>(null) }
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
        val requestGeneration = if (index == 0) {
            ++leftRefreshGeneration
        } else {
            ++rightRefreshGeneration
        }
        if (index == 0) leftLoading = true else rightLoading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { listExplorerChildren(context, pane) }
            }
            val error = result.exceptionOrNull()?.let { failure ->
                when (failure) {
                    is SecurityException -> "Android verweigert den Zugriff auf diesen Ordner."
                    else -> failure.message?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.explorer_status_folder_read_failed)
                }
            }
            // Ein älterer Leseauftrag darf weder neuere Ergebnisse überschreiben
            // noch den Ladezustand eines inzwischen geöffneten Ordners zurücksetzen.
            val isLatestRequest = if (index == 0) {
                requestGeneration == leftRefreshGeneration && pane == left
            } else {
                requestGeneration == rightRefreshGeneration && pane == right
            }
            if (!isLatestRequest) return@launch
            if (index == 0) {
                leftItems = result.getOrDefault(emptyList())
                leftReadError = error
                leftLoading = false
            } else {
                rightItems = result.getOrDefault(emptyList())
                rightReadError = error
                rightLoading = false
            }
            error?.let { status = context.getString(R.string.explorer_status_folder_read_failed) + ": " + it }
        }
    }

    val lifecycleOwner = remember(context) { context.findExplorerLifecycleOwner() }
    DisposableEffect(lifecycleOwner, left, right) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val hasDirectAccess = canUseDirectInternalStorage(context)
                directStorageUsable = hasDirectAccess
                storagePermissionGranted = hasExplorerStorageAccess(context)
                if (hasDirectAccess && !left.ready) {
                    val root = defaultExplorerInternalPane()
                    setPane(0, root)
                    refreshPane(0, root)
                } else if (left.ready) {
                    // SAF- und iADB-Panes haben ebenfalls gültige Zustände,
                    // obwohl filePath leer bleibt. Nach ON_RESUME alle Backends refreshen.
                    refreshPane(0, left)
                }
                if (hasDirectAccess && !right.ready) {
                    val root = defaultExplorerInternalPane()
                    setPane(1, root)
                    refreshPane(1, root)
                } else if (right.ready) {
                    refreshPane(1, right)
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val targetPane = pendingTreePane
        pendingTreePane = null
        if (uri != null && targetPane != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val rootId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
            val root = ExplorerPaneState(tree = uri.toString(), documentId = rootId, documentIds = listOf(rootId), rootName = uri.lastPathSegment?.substringAfterLast(':') ?: context.getString(R.string.explorer_storage))
            setPane(targetPane, root)
            refreshPane(targetPane, root)
        }
    }

    LaunchedEffect(directStorageUsable, left.ready, right.ready) {
        if (!directStorageUsable && (!left.ready || !right.ready)) {
            // Kein automatischer SAF-Dialog: Zugriffsmethode bleibt eine bewusste Nutzerentscheidung.
            status = context.getString(R.string.explorer_status_storage_unreadable)
        }
    }

    val requestManageStorage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val targetPane = pendingManagePane
        pendingManagePane = null
        storagePermissionGranted = hasExplorerStorageAccess(context)
        directStorageUsable = canUseDirectInternalStorage(context)
        if (directStorageUsable) {
            status = context.getString(R.string.explorer_status_storage_granted)
            val root = defaultExplorerInternalPane()
            // Die Android-Berechtigung gilt für die App, nicht für ein einzelnes Fenster.
            // Vorhandene, bewusst ausgewählte Ordner im anderen Fenster bleiben erhalten.
            if (targetPane == 0 || !left.ready) {
                setPane(0, root)
                refreshPane(0, root)
            }
            if (targetPane == 1 || !right.ready) {
                setPane(1, root)
                refreshPane(1, root)
            }
        } else {
            status = context.getString(R.string.explorer_status_storage_unavailable)
        }
    }

    fun requestDirectStorage(index: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + context.packageName))
            pendingManagePane = index
            runCatching { requestManageStorage.launch(intent) }
                .onFailure {
                    pendingManagePane = null
                    status = context.getString(R.string.explorer_status_settings_unavailable)
                }
        } else if (canUseDirectInternalStorage(context)) {
            storagePermissionGranted = hasExplorerStorageAccess(context)
            directStorageUsable = true
            val root = defaultExplorerInternalPane()
            setPane(index, root)
            refreshPane(index, root)
            status = context.getString(R.string.explorer_status_storage_available)
        } else {
            storagePermissionGranted = hasExplorerStorageAccess(context)
            directStorageUsable = false
            status = context.getString(R.string.explorer_status_storage_denied)
        }
    }

    fun chooseStorage(index: Int) {
        if (activePane != index) selectedIds = emptySet()
        activePane = index
        storageChooserPane = index
    }

    fun requestSafStorage(index: Int) {
        val pane = if (index == 0) left else right
        pendingTreePane = index
        runCatching { treePicker.launch(pane.treeUri) }
            .onFailure {
                pendingTreePane = null
                status = context.getString(R.string.explorer_status_storage_unavailable)
            }
    }

    fun openAdbRoots() {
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
    }

    PublishNebulaHeaderActions(
        owner = "Explorer",
        actions = listOf(
            NebulaHeaderAction("explorer-storage") {
                IconButton(onClick = { chooseStorage(activePane) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Storage, contentDescription = stringResource(R.string.explorer_storage), tint = ExplorerBlue)
                }
            },
            NebulaHeaderAction("explorer-grid-toggle") {
                IconButton(onClick = { gridView = !gridView }, modifier = Modifier.size(36.dp)) {
                    Text(if (gridView) "☷" else "▦", color = ExplorerBlue, fontSize = 23.sp)
                }
            },
            NebulaHeaderAction("explorer-sort") {
                Box {
                    IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.explorer_action_sort_options), tint = ExplorerMuted)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(ExplorerPanel)
                    ) {
                        Text(stringResource(R.string.explorer_sort_order), color = Color.White, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        listOf(
                            "Name" to stringResource(R.string.explorer_name),
                            "Date" to stringResource(R.string.explorer_date),
                            "Size" to stringResource(R.string.explorer_size),
                            "Type" to stringResource(R.string.explorer_type_label)
                        ).forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label, color = if (sortMode == key) ExplorerBlue else Color.White) },
                                onClick = { sortMode = key; descending = false; selectedIds = emptySet(); showSortMenu = false }
                            )
                        }
                        HorizontalDivider(color = ExplorerBlue.copy(alpha = .25f))
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.explorer_descending), color = Color.White) },
                            trailingIcon = { Checkbox(checked = descending, onCheckedChange = { descending = it },
                                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                            onClick = { descending = !descending }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.explorer_folders_first), color = Color.White) },
                            trailingIcon = { Checkbox(checked = foldersFirst, onCheckedChange = { foldersFirst = it },
                                colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue)) },
                            onClick = { foldersFirst = !foldersFirst }
                        )
                    }
                }
            }
        )
    )

    LaunchedEffect(left.tree, left.documentId, left.adbPath, left.filePath) { refreshPane(0, left) }
    LaunchedEffect(right.tree, right.documentId, right.adbPath, right.filePath) { refreshPane(1, right) }

    fun runOperation(label: String, onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        // Quelle/Ziel beim Start festhalten: Ein späterer Fensterwechsel darf
        // weder die Rückmeldung noch die Aktualisierung auf andere Pfade lenken.
        val sourceIndex = activePane
        val targetIndex = 1 - sourceIndex
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block() } }
            busy = false
            status = result.fold(
                { context.getString(R.string.explorer_status_operation_success, label) },
                { error ->
                    val detail = error.message?.takeIf { it.isNotBlank() }
                    context.getString(R.string.explorer_status_operation_failed, label) +
                        (detail?.let { ": $it" } ?: "")
                }
            )
            if (result.isSuccess) onSuccess()
            // Immer die aktuellen Zustände der beiden ursprünglich beteiligten
            // Fenster neu einlesen – auch wenn währenddessen das aktive Fenster wechselt.
            val sourceNow = if (sourceIndex == 0) left else right
            val targetNow = if (targetIndex == 0) left else right
            refreshPane(sourceIndex, sourceNow)
            if (targetNow.ready) refreshPane(targetIndex, targetNow)
            selectedIds = emptySet()
        }
    }

    fun openEntry(entry: ExplorerEntry, pane: ExplorerPaneState) {
        if (entry.isDirectory) return
        if (entry.isSymbolicLink) {
            status = "Symbolische Links werden aus Sicherheitsgründen nicht geöffnet."
            return
        }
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

    Column(
        Modifier.fillMaxSize()
            .background(ExplorerBlack)
            .padding(
                horizontal = if (isLandscape) 6.dp else 10.dp,
                vertical = if (isLandscape) 0.dp else 8.dp
            )
    ) {
        // Im Commander beginnt die Dateiverwaltung ohne zusätzlichen oberen Leerraum.
        // Der Eintrag „..“ für den übergeordneten Ordner bleibt Teil der Dateiliste.
        if (!isLandscape) Spacer(Modifier.height(8.dp))

        if (isLandscape) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExplorerPane(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = stringResource(R.string.explorer_window_one), pane = left, items = leftItems, loading = leftLoading,
                    active = activePane == 0, selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                    readError = leftReadError,
                    onIadbFallback = { activePane = 0; openAdbRoots() },
                    onActivate = { activePane = 0; selectedIds = emptySet() },
                    onOpen = { entry -> activePane = 0; selectedIds = emptySet(); if (entry.id == ExplorerParentEntryId) {
                        val next = parentExplorerFolder(left)
                        if (next != left) { setPane(0, next); refreshPane(0, next) }
                    } else if (entry.isDirectory) {
                        val next = openExplorerFolder(left, entry)
                        setPane(0, next); refreshPane(0, next)
                    } else openEntry(entry, left) },
                    showParentEntry = true,
                    onBack = {
                        val next = parentExplorerFolder(left)
                        if (next != left) { setPane(0, next); refreshPane(0, next) }
                    },
                    onSelect = { id -> selectedIds = if (activePane == 0) { if (id in selectedIds) selectedIds - id else selectedIds + id } else setOf(id); activePane = 0 },
                    onRefresh = { refreshPane(0, left) },
                    onPickRoot = { chooseStorage(0) }
                )
                ExplorerPane(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = stringResource(R.string.explorer_window_two), pane = right, items = rightItems, loading = rightLoading,
                    active = activePane == 1, selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                    readError = rightReadError,
                    onIadbFallback = { activePane = 1; openAdbRoots() },
                    onActivate = { activePane = 1; selectedIds = emptySet() },
                    onOpen = { entry -> activePane = 1; selectedIds = emptySet(); if (entry.id == ExplorerParentEntryId) {
                        val next = parentExplorerFolder(right)
                        if (next != right) { setPane(1, next); refreshPane(1, next) }
                    } else if (entry.isDirectory) {
                        val next = openExplorerFolder(right, entry)
                        setPane(1, next); refreshPane(1, next)
                    } else openEntry(entry, right) },
                    showParentEntry = true,
                    onBack = {
                        val next = parentExplorerFolder(right)
                        if (next != right) { setPane(1, next); refreshPane(1, next) }
                    },
                    onSelect = { id -> selectedIds = if (activePane == 1) { if (id in selectedIds) selectedIds - id else selectedIds + id } else setOf(id); activePane = 1 },
                    onRefresh = { refreshPane(1, right) },
                    onPickRoot = { chooseStorage(1) }
                )
            }
        } else {
            ExplorerPane(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                title = if (activePane == 0) stringResource(R.string.explorer_window_one) else stringResource(R.string.explorer_window_two),
                pane = active, items = activeItems, loading = activeLoading, active = true,
                selected = selectedIds, query = query, sortMode = sortMode, descending = descending, foldersFirst = foldersFirst, gridView = gridView,
                readError = if (activePane == 0) leftReadError else rightReadError,
                onIadbFallback = { openAdbRoots() },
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
                onPickRoot = { chooseStorage(activePane) }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { activePane = 0; selectedIds = emptySet() }) { Text(stringResource(R.string.explorer_window_one), color = if (activePane == 0) ExplorerBlue else ExplorerMuted) }
                TextButton(onClick = { activePane = 1; selectedIds = emptySet() }) { Text(stringResource(R.string.explorer_window_two), color = if (activePane == 1) ExplorerBlue else ExplorerMuted) }
            }
        }
        Spacer(Modifier.height(7.dp))
        if (isLandscape) {
            // Die Touch-Aktionsleiste erscheint nur bei einer aktiven Dateiauswahl.
            if (selectedIds.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().background(ExplorerCard).padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExplorerAction("Info", Icons.Default.InsertDriveFile, enabled = selectedIds.size == 1) {
                        infoPane = active
                        infoDirectorySize = null
                        infoEntry = activeItems.firstOrNull { it.id in selectedIds }
                    }
                    ExplorerAction("Name", Icons.Default.Edit, enabled = selectedIds.size == 1 && !busy) {
                        nameValue = activeItems.firstOrNull { it.id in selectedIds }?.name.orEmpty(); dialog = "rename"
                    }
                    ExplorerAction("Kop.", Icons.Default.ContentCopy, enabled = destination.ready && !busy) {
                        val entriesToCopy = activeItems.filter { it.id in selectedIds }
                        val sourcePane = active
                        val targetPane = destination
                        runOperation("Kopieren") {
                            copyExplorerEntriesTransactionally(context, sourcePane, entriesToCopy, targetPane)
                        }
                    }
                    ExplorerAction("Vers.", Icons.Default.DriveFileMove, enabled = destination.ready && !busy) {
                        val entriesToMove = activeItems.filter { it.id in selectedIds }
                        val sourcePane = active
                        val targetPane = destination
                        runOperation("Verschieben") {
                            // Erst alle Ziele vollständig anlegen; Quellen erst danach entfernen.
                            // Schlägt ein Kopiervorgang fehl, bleiben sämtliche Quelldateien erhalten.
                            copyExplorerEntriesTransactionally(context, sourcePane, entriesToMove, targetPane)
                            var deletedSources = 0
                            entriesToMove.forEach { entry ->
                                try {
                                    deleteExplorerEntryFromPane(context, sourcePane, entry)
                                    deletedSources++
                                } catch (failure: Throwable) {
                                    val remaining = entriesToMove.size - deletedSources
                                    throw IOException(
                                        "Teilweise verschoben: $deletedSources von ${entriesToMove.size} Quelleinträgen entfernt. " +
                                            "Beim Löschen von '${entry.name}' trat ein Fehler auf; $remaining Quelleinträge sind noch vorhanden. " +
                                            "Die zugehörigen Zielkopien können bereits existieren.",
                                        failure
                                    )
                                }
                            }
                        }
                    }
                    ExplorerAction("Neu", Icons.Default.CreateNewFolder, enabled = active.ready && !busy) {
                        nameValue = ""; dialog = "new"
                    }
                    ExplorerAction("Lösch.", Icons.Default.Delete, enabled = !busy) { dialog = "delete" }
                }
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
                        clipboardEntries.groupBy { it.first }.forEach { (sourcePane, entries) ->
                            copyExplorerEntriesTransactionally(context, sourcePane, entries.map { it.second }, active)
                        }
                    }
                }
                ExplorerAction(stringResource(R.string.explorer_action_move), Icons.Default.DriveFileMove, enabled = selectedIds.isNotEmpty() && destination.ready && !busy) {
                    val entriesToMove = activeItems.filter { it.id in selectedIds }
                    val sourcePane = active
                    val targetPane = destination
                    runOperation(context.getString(R.string.explorer_action_move)) {
                        // Auch im Hochformat gilt die zweiphasige Verschiebung:
                        // Erst sämtliche Zielkopien fertigstellen, danach Quellen löschen.
                        copyExplorerEntriesTransactionally(context, sourcePane, entriesToMove, targetPane)
                        var deletedSources = 0
                        entriesToMove.forEach { entry ->
                            try {
                                deleteExplorerEntryFromPane(context, sourcePane, entry)
                                deletedSources++
                            } catch (failure: Throwable) {
                                val remaining = entriesToMove.size - deletedSources
                                throw IOException(
                                    "Teilweise verschoben: $deletedSources von ${entriesToMove.size} Quelleinträgen entfernt. " +
                                        "Beim Löschen von '${entry.name}' trat ein Fehler auf; $remaining Quelleinträge sind noch vorhanden. " +
                                        "Die zugehörigen Zielkopien können bereits existieren.",
                                    failure
                                )
                            }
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
        if (isLandscape && selectedIds.isNotEmpty()) {
            val selectedEntries = activeItems.filter { it.id in selectedIds }
            Row(
                Modifier.fillMaxWidth().background(ExplorerPanel).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selectedEntries.size} ausgewählt", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    Formatter.formatFileSize(context, selectedEntries.sumOf { it.size }),
                    color = ExplorerBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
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

    storageChooserPane?.let { index ->
        AlertDialog(
            onDismissRequest = { storageChooserPane = null },
            containerColor = ExplorerPanel,
            title = { Text(stringResource(R.string.explorer_select_storage), color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        storageChooserPane = null
                        requestDirectStorage(index)
                    }) {
                        Text(stringResource(R.string.explorer_storage_direct), color = ExplorerBlue)
                    }
                    TextButton(onClick = {
                        storageChooserPane = null
                        requestSafStorage(index)
                    }) {
                        Text(stringResource(R.string.explorer_storage_saf), color = ExplorerMuted)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { storageChooserPane = null }) {
                    Text(stringResource(R.string.action_close), color = ExplorerMuted)
                }
            }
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
                        val safeName = requireSafeExplorerName(value)
                        val selectedEntry = activeItems.firstOrNull { it.id in selectedIds }
                        val duplicate = activeItems.any { entry ->
                            entry.name.equals(safeName, ignoreCase = true) &&
                                (action == "new" || entry.id != selectedEntry?.id)
                        }
                        require(!duplicate) { "Ein Eintrag mit diesem Namen existiert bereits: $safeName" }
                        if (action == "new") {
                            when {
                                active.filePath.isNotBlank() -> check(File(active.filePath, safeName).mkdir()) { "Ordner konnte nicht angelegt werden (möglicherweise existiert er bereits)." }
                                active.adbPath.isNotBlank() -> check(NebulaIadbBridge.createDirectory(File(active.adbPath, safeName).absolutePath)) { "Ordner konnte nicht angelegt werden" }
                                else -> DocumentsContract.createDocument(context.contentResolver, explorerParentUri(active), DocumentsContract.Document.MIME_TYPE_DIR, safeName)
                                    ?: error("Ordner konnte nicht angelegt werden")
                            }
                        } else {
                            val entry = selectedEntry ?: error("Keine Datei ausgewählt")
                            when {
                                active.filePath.isNotBlank() -> {
                                    val source = File(entry.id)
                                    val target = File(source.parentFile, safeName)
                                    if (source.name != safeName) {
                                        check(!target.exists()) { "Zielname existiert bereits: $safeName" }
                                        check(source.renameTo(target)) { "Umbenennen fehlgeschlagen" }
                                    }
                                }
                                active.adbPath.isNotBlank() -> if (entry.name != safeName) {
                                    check(!File(active.adbPath, safeName).exists()) { "Zielname existiert bereits: $safeName" }
                                    check(NebulaIadbBridge.rename(entry.id, safeName)) { "Umbenennen fehlgeschlagen" }
                                }
                                else -> if (entry.name != safeName) {
                                    DocumentsContract.renameDocument(context.contentResolver, entry.uri, safeName)
                                        ?: error("Umbenennen wurde vom Speicheranbieter abgelehnt")
                                }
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
                val requestedName = archiveName.trim().removeSuffix(".zip").removeSuffix(".7z").ifBlank { "RockyMediaCenter_Archiv" }
                val name = requireSafeExplorerName(requestedName) + extension
                dialog = null
                runOperation(context.getString(R.string.explorer_pack) + " " + archiveFormat) {
                    require(selected.isNotEmpty()) { "Keine Dateien ausgewählt." }
                    require(activeItems.none { it.name.equals(name, ignoreCase = true) }) {
                        "Ein Eintrag mit diesem Namen existiert bereits: $name"
                    }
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
    onPickRoot: () -> Unit,
    readError: String? = null,
    onIadbFallback: () -> Unit = {},
    showParentEntry: Boolean = false
) {
    val parentEntry = ExplorerEntry(
        id = ExplorerParentEntryId,
        name = "..",
        uri = Uri.EMPTY,
        isDirectory = true,
        mimeType = DocumentsContract.Document.MIME_TYPE_DIR,
        size = 0L,
        modified = 0L
    )
    val visible = items.filter { it.name.contains(query, true) }.let { list ->
        val sorted = when (sortMode) {
            "Size" -> list.sortedBy { it.size }
            "Date" -> list.sortedBy { it.modified }
            "Type" -> list.sortedBy { it.mimeType.substringBefore('/').lowercase() + "/" + it.name.substringAfterLast('.', "").lowercase() }
            else -> list.sortedBy { it.name.lowercase() }
        }
        val grouped = if (foldersFirst) sorted.sortedBy { !it.isDirectory } else sorted
        val ordered = if (descending) grouped.reversed() else grouped
        if (showParentEntry && parentExplorerFolder(pane) != pane) listOf(parentEntry) + ordered else ordered
    }
    Column(modifier.clip(RoundedCornerShape(7.dp)).background(ExplorerPanel)
        .border(BorderStroke(if (active) 2.dp else 1.dp, if (active) ExplorerBlue else ExplorerBlue.copy(alpha = .28f)), RoundedCornerShape(7.dp))
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(if (active) Color(0xFF12314A) else ExplorerCard)
                .clickable { onActivate() }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val paneSide = if (title.contains("1") || title.contains("Eins", true)) "L" else "R"
            Text(
                "$paneSide  ${if (active) "QUELLE" else "ZIEL"}",
                color = if (active) Color.White else ExplorerMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.width(8.dp))
            Text(title, color = if (active) ExplorerBlue else ExplorerMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.ArrowBack, stringResource(R.string.explorer_action_back), tint = ExplorerMuted, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Refresh, stringResource(R.string.explorer_action_refresh), tint = ExplorerMuted, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onPickRoot, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Storage, stringResource(R.string.explorer_action_choose_storage), tint = ExplorerBlue, modifier = Modifier.size(19.dp)) }
        }
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF070E16)).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (!pane.ready) stringResource(R.string.explorer_status_no_storage_selected) else listOf(pane.rootName).plus(pane.pathNames).filter { it.isNotBlank() }.joinToString("  ›  "),
                color = if (active) Color(0xFFB8DFFF) else ExplorerMuted,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ExplorerBlue) }
            readError != null && isKnownProtectedExplorerAccess(pane, readError) -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(
                        Modifier.size(76.dp).border(BorderStroke(2.dp, Color(0xFFFFB74D)), RoundedCornerShape(18.dp))
                            .background(Color(0xFF241B0B), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFFC56E), modifier = Modifier.size(38.dp))
                    }
                    Text("SYSTEMGESCHÜTZT", color = Color(0xFFFFC56E), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Android beschränkt den Zugriff auf diesen Systemordner. Rocky Media Center respektiert diese Schutzgrenze.",
                        color = ExplorerMuted, fontSize = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(readError, color = ExplorerMuted, fontSize = 10.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton(onClick = onRefresh) { Text("Erneut prüfen", color = ExplorerBlue) }
                    TextButton(onClick = onPickRoot) { Text("Anderen Speicher wählen", color = ExplorerMuted) }
                }
            }
            readError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Storage, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Ordner nicht erreichbar", color = Color(0xFFFFCC80), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text(readError, color = ExplorerMuted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onRefresh) { Text("Erneut versuchen", color = ExplorerBlue) }
                    TextButton(onClick = onPickRoot) { Text("Anderen Speicher wählen", color = ExplorerMuted) }
                    TextButton(onClick = onIadbFallback) { Text("iADB als letzte Alternative", color = ExplorerMuted) }
                }
            }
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
            if (entry.id != ExplorerParentEntryId) {
                Checkbox(checked = selected, onCheckedChange = { onSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue, uncheckedColor = ExplorerMuted))
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                .background(if (selected) Color(0xFF153653) else ExplorerCard)
                .border(
                    BorderStroke(if (selected) 2.dp else 1.dp,
                        if (selected) ExplorerBlue else Color.Transparent),
                    RoundedCornerShape(9.dp)
                )
                .clickable(onClick = onOpen).padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isImage) AsyncImage(model = entry.uri, contentDescription = entry.name,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(6.dp)))
            else ExplorerEntryIcon(entry)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val modifiedLabel = if (entry.modified > 0L) {
                    java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(entry.modified))
                } else {
                    stringResource(R.string.explorer_unknown_date)
                }
                val metadataLabel = if (entry.isDirectory) {
                    "${stringResource(R.string.explorer_folder)} · $modifiedLabel"
                } else {
                    "${Formatter.formatFileSize(context, entry.size)} · $modifiedLabel"
                }
                Text(metadataLabel, color = ExplorerMuted, fontSize = 9.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (entry.id != ExplorerParentEntryId) {
                Checkbox(checked = selected, onCheckedChange = { onSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = ExplorerBlue, uncheckedColor = ExplorerMuted))
            }
        }
    }
}


private data class ExplorerFileIconStyle(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val tile: Color
)

@Composable
private fun ExplorerEntryIcon(entry: ExplorerEntry) {
    val extension = entry.name.substringAfterLast('.', "").lowercase()
    val mime = entry.mimeType.lowercase()
    val style = when {
        entry.isDirectory -> ExplorerFileIconStyle(Icons.Default.Folder, Color(0xFFFFD54F), Color(0xFF493A12))
        extension == "apk" || mime.contains("android.package-archive") ->
            ExplorerFileIconStyle(Icons.Default.Android, Color(0xFF72E69A), Color(0xFF123D2B))
        extension == "pdf" || mime == "application/pdf" ->
            ExplorerFileIconStyle(Icons.Default.PictureAsPdf, Color(0xFFFF7777), Color(0xFF4A171B))
        extension in setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz") ->
            ExplorerFileIconStyle(Icons.Default.Archive, Color(0xFF73C7FF), Color(0xFF123653))
        mime.startsWith("audio/") || extension in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "wma") ->
            ExplorerFileIconStyle(Icons.Default.MusicNote, Color(0xFFD69AFF), Color(0xFF35204B))
        mime.startsWith("video/") || extension in setOf("mp4", "mkv", "avi", "mov", "webm", "mpeg", "mpg", "3gp") ->
            ExplorerFileIconStyle(Icons.Default.Movie, Color(0xFFFFB45E), Color(0xFF49301A))
        mime.startsWith("text/") || extension in setOf("kt", "java", "js", "ts", "py", "c", "cpp", "h", "sh", "html", "htm", "css", "json", "xml", "yaml", "yml", "md") ->
            ExplorerFileIconStyle(Icons.Default.Code, Color(0xFF8DD7FF), Color(0xFF153447))
        extension in setOf("doc", "docx", "odt", "rtf", "xls", "xlsx", "ods", "ppt", "pptx", "odp", "txt", "csv") ->
            ExplorerFileIconStyle(Icons.Default.Description, Color(0xFF91B7FF), Color(0xFF1A2E50))
        mime.startsWith("image/") || extension in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg") ->
            ExplorerFileIconStyle(Icons.Default.InsertDriveFile, Color(0xFF8BE0D0), Color(0xFF153C38))
        else -> ExplorerFileIconStyle(Icons.Default.InsertDriveFile, Color(0xFFB7C3D0), Color(0xFF25313D))
    }
    Box(
        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)).background(style.tile),
        contentAlignment = Alignment.Center
    ) {
        Icon(style.icon, contentDescription = null, tint = style.tint, modifier = Modifier.size(23.dp))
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


private tailrec fun Context.findExplorerLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findExplorerLifecycleOwner()
    else -> null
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

private fun highestReadableExplorerRoot(start: File): File {
    var highest = runCatching { start.canonicalFile }.getOrElse { start }
    while (true) {
        val parent = highest.parentFile ?: break
        val parentReadable = runCatching {
            parent.isDirectory && parent.canRead() && parent.listFiles() != null
        }.getOrDefault(false)
        if (!parentReadable) break
        highest = parent
    }
    return highest
}

private fun defaultExplorerInternalPane(): ExplorerPaneState {
    val storageRoot = runCatching { Environment.getExternalStorageDirectory().canonicalFile }
        .getOrElse { File("/storage/emulated/0") }
    val root = highestReadableExplorerRoot(storageRoot)
    return ExplorerPaneState(
        documentId = root.absolutePath,
        documentIds = listOf(root.absolutePath),
        rootName = if (root.absolutePath == "/") "Dateisystem" else "Interner Speicher",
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

private fun isKnownProtectedExplorerAccess(pane: ExplorerPaneState, readError: String): Boolean {
    val location = listOf(
        pane.filePath,
        pane.documentId,
        pane.rootName,
        pane.pathNames.joinToString("/")
    ).filter { it.isNotBlank() }.joinToString("/")
    val protectedAndroidDirectory = Regex(
        """(?:^|[/\\:])Android/(?:data|obb|sandbox)(?:[/\\:]|$)""",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(location)
    val indicatesAccessFailure = listOf("verweigert", "zugriff", "nicht lesbar", "nicht gelesen", "nicht erreichbar")
        .any { readError.contains(it, ignoreCase = true) }
    return protectedAndroidDirectory && indicatesAccessFailure
}

private fun listExplorerChildren(context: Context, pane: ExplorerPaneState): List<ExplorerEntry> {
    if (pane.filePath.isNotBlank()) {
        val folder = File(pane.filePath)
        check(folder.isDirectory) { "Kein Ordner oder nicht erreichbar: ${pane.filePath}" }
        val children = folder.listFiles() ?: error("Ordner kann nicht gelesen werden: ${pane.filePath}")
        return children.sortedWith(compareBy<File> { java.nio.file.Files.isSymbolicLink(it.toPath()) || !it.isDirectory }.thenBy { it.name.lowercase() }).map { file ->
            // File.isDirectory folgt symbolischen Links. Links deshalb vor der
            // Typbestimmung erkennen und im Explorer nicht als Ordner behandeln.
            val symbolicLink = java.nio.file.Files.isSymbolicLink(file.toPath())
            val isDirectory = !symbolicLink && file.isDirectory
            val mime = if (isDirectory) DocumentsContract.Document.MIME_TYPE_DIR
                else java.net.URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"
            ExplorerEntry(file.absolutePath, file.name, Uri.fromFile(file), isDirectory, mime,
                if (!symbolicLink && file.isFile) file.length() else 0L, file.lastModified(),
                isSymbolicLink = symbolicLink)
        }
    }
    if (pane.adbPath.isNotBlank()) {
        val json = try {
            NebulaIadbBridge.listFilesJson(pane.adbPath)
        } catch (failure: Throwable) {
            throw IOException("iADB-Dateizugriff fehlgeschlagen: ${failure.message ?: "Verbindung oder Berechtigung prüfen"}", failure)
        }
        val array = try {
            JSONArray(json)
        } catch (failure: Throwable) {
            throw IOException("iADB hat eine ungültige Ordnerantwort geliefert.", failure)
        }
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val path = item.optString("path")
            val symbolicLink = item.optBoolean("symbolicLink")
            val isDirectory = item.optBoolean("directory") && !symbolicLink
            ExplorerEntry(path, item.optString("name", File(path).name), Uri.fromFile(File(path)), isDirectory,
                if (isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else "application/octet-stream",
                item.optLong("size"), item.optLong("modified"), isSymbolicLink = symbolicLink)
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
    val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
        ?: error("Der Speicheranbieter hat keine Ordnerliste zurückgegeben: ${pane.documentId}")
    cursor.use {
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

private fun openExplorerFolder(pane: ExplorerPaneState, entry: ExplorerEntry): ExplorerPaneState {
    require(!entry.isSymbolicLink) { "Symbolische Links werden aus Sicherheitsgründen nicht als Ordner geöffnet." }
    return when {
        pane.filePath.isNotBlank() -> pane.copy(documentId = entry.id, filePath = entry.id, pathNames = pane.pathNames + entry.name)
        pane.adbPath.isNotBlank() -> pane.copy(documentId = entry.id, adbPath = entry.id, pathNames = pane.pathNames + entry.name)
        else -> pane.copy(documentId = entry.id, pathNames = pane.pathNames + entry.name, documentIds = pane.documentIds + entry.id)
    }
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

private class ExplorerArchiveTransaction {
    private val rollbackActions = mutableListOf<() -> Unit>()
    fun register(action: () -> Unit) { rollbackActions += action }
    fun rollback(cause: Throwable) {
        rollbackActions.asReversed().forEach { action ->
            runCatching { action() }.exceptionOrNull()?.let(cause::addSuppressed)
        }
        rollbackActions.clear()
    }
}

private inline fun <T> withExplorerArchiveTransaction(block: (ExplorerArchiveTransaction) -> T): T {
    val transaction = ExplorerArchiveTransaction()
    return try {
        block(transaction)
    } catch (failure: Throwable) {
        transaction.rollback(failure)
        throw failure
    }
}

private fun createExplorerTransactionalFolder(
    context: Context,
    parent: ExplorerPaneState,
    name: String,
    transaction: ExplorerArchiveTransaction
): ExplorerPaneState {
    return when {
        parent.filePath.isNotBlank() -> {
            val path = File(parent.filePath, name)
            check(path.mkdir()) { "Ordner konnte nicht angelegt werden: ${path.absolutePath}" }
            transaction.register { check(deleteExplorerFileTreeSafely(path)) { "Rollback-Ordner konnte nicht entfernt werden: $path" } }
            parent.copy(documentId = path.absolutePath, filePath = path.absolutePath, rootName = name)
        }
        parent.adbPath.isNotBlank() -> {
            val path = File(parent.adbPath, name).absolutePath
            check(NebulaIadbBridge.createDirectory(path)) { "Ordner konnte nicht angelegt werden: $path" }
            transaction.register { check(NebulaIadbBridge.delete(path)) { "iADB-Rollback-Ordner konnte nicht entfernt werden: $path" } }
            parent.copy(documentId = path, adbPath = path, rootName = name)
        }
        else -> {
            val created = DocumentsContract.createDocument(
                context.contentResolver, explorerParentUri(parent),
                DocumentsContract.Document.MIME_TYPE_DIR, name
            ) ?: error("Ordner konnte nicht angelegt werden: $name")
            transaction.register {
                check(DocumentsContract.deleteDocument(context.contentResolver, created)) {
                    "SAF-Rollback-Ordner konnte nicht entfernt werden: $name"
                }
            }
            parent.copy(documentId = DocumentsContract.getDocumentId(created), rootName = name)
        }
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
        // Alle Header werden vor dem ersten Schreibzugriff geprüft. Link-/Redirect-
        // Einträge werden bewusst nicht übernommen: Sie sind für den Explorer nicht
        // erforderlich und könnten beim Extrahieren Dateisystem-Links erzeugen.
        val canonicalRoot = extractedRoot.canonicalFile.toPath()
        val rarHeaders = if (password.isNullOrEmpty()) {
            com.github.junrar.Archive(archiveFile)
        } else {
            com.github.junrar.Archive(archiveFile, password)
        }
        rarHeaders.use { rar ->
            rar.fileHeaders.forEach { header ->
                val rawName = header.fileName
                    ?: error("RAR-Archiv enthält einen Eintrag ohne Namen.")
                val normalizedName = rawName.replace('\\', '/').trimEnd('/')
                require(normalizedName.isNotBlank() && !normalizedName.startsWith('/')) {
                    "RAR-Eintrag besitzt einen leeren oder absoluten Pfad: $rawName"
                }
                require(!Regex("^[A-Za-z]:").containsMatchIn(normalizedName)) {
                    "Laufwerkspfade werden in RAR-Archiven nicht übernommen: $rawName"
                }
                val pathParts = normalizedName.split('/')
                require(pathParts.none { it == ".." || it == "." || it.isEmpty() }) {
                    "RAR-Eintrag enthält unzulässige Pfadbestandteile: $rawName"
                }
                val candidate = File(extractedRoot, normalizedName).canonicalFile.toPath()
                require(candidate.startsWith(canonicalRoot) && candidate != canonicalRoot) {
                    "RAR-Eintrag liegt außerhalb des temporären Entpackordners: $rawName"
                }
                require(header.redirection == null) {
                    "RAR-Link-/Spezialeinträge werden aus Sicherheitsgründen nicht extrahiert: $rawName"
                }
            }
        }
        // Junrar 8.1.2 enthält zusätzliche Fixes für RAR5-Link-Pfadbehandlung.
        // Die Vorabprüfung verhindert hier zusätzlich, dass Link-/Redirect-Header
        // überhaupt an den Dateisystem-Extractor weitergereicht werden.
        if (password.isNullOrEmpty()) com.github.junrar.Junrar.extract(archiveFile, extractedRoot)
        else com.github.junrar.Junrar.extract(archiveFile, extractedRoot, password)
        withExplorerArchiveTransaction { transaction ->
            fun importFile(file: File, targetPane: ExplorerPaneState) {
                val canonicalRoot = extractedRoot.canonicalFile.toPath()
                val canonicalFile = file.canonicalFile.toPath()
                require(canonicalFile.startsWith(canonicalRoot)) { "RAR-Eintrag liegt außerhalb des Entpackordners." }
                require(!java.nio.file.Files.isSymbolicLink(file.toPath())) { "Symbolische Links werden aus RAR-Archiven nicht übernommen." }
                if (file.isDirectory) {
                    val childPane = createExplorerTransactionalFolder(context, targetPane, file.name, transaction)
                    file.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { importFile(it, childPane) }
                        ?: error("Entpackter Ordner kann nicht gelesen werden: ${file.name}")
                } else if (file.isFile) {
                    openExplorerTargetOutput(
                        context, targetPane, file.name,
                        java.net.URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream",
                        transaction
                    ).use { output ->
                        file.inputStream().use { input -> input.copyTo(output) }
                    }
                }
            }
            extractedRoot.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { importFile(it, pane) }
                ?: error("RAR-Archiv enthält keine lesbaren Einträge.")
        }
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
    withExplorerArchiveTransaction { transaction ->
        openExplorerTargetOutput(context, pane, archiveName, "application/x-7z-compressed", transaction).use { output ->
            NebulaExplorerArchive.createSevenZip(output, context.cacheDir, sources.asSequence(), preset)
        }
    }
}

private fun extractExplorerSevenZip(context: Context, pane: ExplorerPaneState, archive: ExplorerEntry, password: CharArray?) {
    withExplorerArchiveTransaction { transaction ->
        val folders = mutableMapOf("" to pane)
        fun ensureFolder(relative: String): ExplorerPaneState {
            folders[relative]?.let { return it }
            val parentPath = relative.substringBeforeLast("/", "")
            val folderName = relative.substringAfterLast("/")
            val parent = ensureFolder(parentPath)
            val child = createExplorerTransactionalFolder(context, parent, folderName, transaction)
            folders[relative] = child
            return child
        }
        NebulaExplorerArchive.extractSevenZip(
            openExplorerSourceInput(context, pane, archive), context.cacheDir, password,
            createDirectory = { path -> ensureFolder(path) },
            openOutput = { path ->
                val parentPath = path.substringBeforeLast("/", "")
                val fileName = path.substringAfterLast("/")
                openExplorerTargetOutput(context, ensureFolder(parentPath), fileName, "application/octet-stream", transaction)
            }
        )
    }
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
    withExplorerArchiveTransaction { transaction ->
        openExplorerTargetOutput(context, pane, archiveName, "application/zip", transaction).use { output ->
            NebulaExplorerArchive.createZipArchive(output, context.cacheDir, sources.asSequence(), compressionLevel, password)
        }
    }
}

private fun extractExplorerZip(context: Context, pane: ExplorerPaneState, archive: ExplorerEntry, password: CharArray?) {
    require(!archive.isDirectory && archive.name.endsWith(".zip", true)) { "Bitte ein ZIP-Archiv auswählen." }
    withExplorerArchiveTransaction { transaction ->
        val folders = mutableMapOf("" to pane)
        fun ensureFolder(relative: String): ExplorerPaneState {
            folders[relative]?.let { return it }
            val parentPath = relative.substringBeforeLast("/", "")
            val folderName = relative.substringAfterLast("/")
            val parent = ensureFolder(parentPath)
            val child = createExplorerTransactionalFolder(context, parent, folderName, transaction)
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
                    openExplorerTargetOutput(context, ensureFolder(parentPath), fileName, "application/octet-stream", transaction)
                }
            )
        }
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

private fun requireSafeExplorerName(rawName: String): String {
    val name = rawName.trim()
    require(name.isNotEmpty()) { "Bitte einen Namen eingeben." }
    require(name != "." && name != "..") { "Dieser Name ist nicht zulässig." }
    require(name.none { it == '/' || it == '\\' || it == '\u0000' }) {
        "Der Name darf keine Pfadtrenner oder ungültigen Zeichen enthalten."
    }
    return name
}

private fun isExplorerPathSameOrDescendant(candidatePath: String, sourcePath: String): Boolean {
    val candidate = runCatching { File(candidatePath).canonicalFile.toPath().normalize() }
        .getOrElse { File(candidatePath).absoluteFile.toPath().normalize() }
    val source = runCatching { File(sourcePath).canonicalFile.toPath().normalize() }
        .getOrElse { File(sourcePath).absoluteFile.toPath().normalize() }
    return candidate == source || candidate.startsWith(source)
}

private fun copyExplorerEntriesTransactionally(
    context: Context,
    sourcePane: ExplorerPaneState,
    entries: List<ExplorerEntry>,
    targetPane: ExplorerPaneState
) {
    val createdTargets = mutableListOf<ExplorerEntry>()
    try {
        entries.forEach { sourceEntry ->
            // Das Backend liefert den konkreten, in diesem Vorgang neu angelegten
            // Eintrag direkt zurück. Kein nachträgliches Auflisten nötig: SAF-/iADB-
            // Provider dürfen nach einer erfolgreichen Kopie nicht erneut lesbar sein.
            createdTargets += copyExplorerEntryBetween(context, sourcePane, sourceEntry, targetPane)
        }
    } catch (failure: Throwable) {
        createdTargets.asReversed().forEach { targetEntry ->
            runCatching { deleteExplorerEntryFromPane(context, targetPane, targetEntry) }
                .exceptionOrNull()?.let(failure::addSuppressed)
        }
        throw failure
    }
}

private fun copyExplorerFileTreeSafely(source: File, target: File) {
    // File.copyRecursively kann symbolischen Links im Unterbaum folgen.
    // Jede Ebene deshalb vor der Typprüfung explizit auf Links prüfen.
    if (java.nio.file.Files.isSymbolicLink(source.toPath())) {
        throw IOException("Symbolischer Link im Quellordner wird nicht kopiert: $source")
    }
    if (source.isDirectory) {
        check(!target.exists() && target.mkdirs()) { "Zielordner konnte nicht angelegt werden: $target" }
        val children = source.listFiles() ?: throw IOException("Quellordner kann nicht gelesen werden: $source")
        children.forEach { child -> copyExplorerFileTreeSafely(child, File(target, child.name)) }
    } else {
        source.copyTo(target, overwrite = false)
    }
}

private fun deleteExplorerFileTreeSafely(target: File): Boolean {
    // Links selbst löschen, niemals das referenzierte Ziel traversieren.
    if (java.nio.file.Files.isSymbolicLink(target.toPath())) return target.delete()
    if (target.isDirectory) {
        val children = target.listFiles() ?: return false
        if (children.any { !deleteExplorerFileTreeSafely(it) }) return false
    }
    return target.delete()
}

private fun copyExplorerEntryBetween(
    context: Context,
    sourcePane: ExplorerPaneState,
    entry: ExplorerEntry,
    targetPane: ExplorerPaneState
): ExplorerEntry {
    require(!entry.isSymbolicLink) {
        "Symbolische Links werden aus Sicherheitsgründen nicht kopiert oder verschoben: ${entry.name}"
    }
    if (entry.isDirectory) {
        val targetWouldBeInsideSource = when {
            sourcePane.filePath.isNotBlank() && targetPane.filePath.isNotBlank() ->
                isExplorerPathSameOrDescendant(targetPane.filePath, entry.id)
            sourcePane.adbPath.isNotBlank() && targetPane.adbPath.isNotBlank() ->
                isExplorerPathSameOrDescendant(targetPane.adbPath, entry.id)
            sourcePane.tree.isNotBlank() && sourcePane.tree == targetPane.tree -> {
                val sourceId = entry.id.trimEnd('/')
                val targetId = targetPane.documentId.trimEnd('/')
                targetId == sourceId || targetId.startsWith("$sourceId/")
            }
            else -> false
        }
        require(!targetWouldBeInsideSource) {
            "Kopieren oder Verschieben in den eigenen Ordner bzw. einen Unterordner ist nicht möglich."
        }
    }
    val sameBackendFile = sourcePane.filePath.isNotBlank() && targetPane.filePath.isNotBlank()
    val sameBackendAdb = sourcePane.adbPath.isNotBlank() && targetPane.adbPath.isNotBlank()
    if (sameBackendFile) {
        val source = File(entry.id)
        val target = File(targetPane.filePath, entry.name)
        try {
            copyExplorerFileTreeSafely(source, target)
        } catch (failure: Throwable) {
            // copyRecursively/copyTo können vor einem Fehler bereits Teilinhalte angelegt haben.
            // Diese unvollständige Zieldatei bzw. den Teilordner sofort wieder entfernen.
            if (target.exists()) {
                runCatching { check(deleteExplorerFileTreeSafely(target)) { "Teilkopie konnte nicht entfernt werden: ${entry.name}" } }
                    .exceptionOrNull()?.let(failure::addSuppressed)
            }
            throw failure
        }
        return explorerCreatedEntry(targetPane, target, entry.name, entry.mimeType, entry.isDirectory)
    }
    if (sameBackendAdb) {
        val target = File(targetPane.adbPath, entry.name).absoluteFile
        check(NebulaIadbBridge.copy(entry.id, target.absolutePath)) {
            "Kopieren fehlgeschlagen: ${entry.name}"
        }
        return explorerCreatedEntry(targetPane, target, entry.name, entry.mimeType, entry.isDirectory)
    }
    if (entry.isDirectory) {
        val targetChild = createExplorerChildFolder(context, targetPane, entry.name)
        try {
            val sourceChild = openExplorerFolder(sourcePane, entry)
            listExplorerChildren(context, sourceChild).forEach { child ->
                copyExplorerEntryBetween(context, sourceChild, child, targetChild)
            }
        } catch (failure: Throwable) {
            // Der neu angelegte Zielordner ist ein klar abgegrenzter Transaktionsbereich.
            val createdFolderPath = targetChild.filePath.ifBlank { targetChild.adbPath }
            runCatching { deleteExplorerEntryFromPane(context, targetChild, explorerCreatedEntry(
                targetChild, File(createdFolderPath), entry.name,
                DocumentsContract.Document.MIME_TYPE_DIR, true
            )) }.exceptionOrNull()?.let(failure::addSuppressed)
            throw failure
        }
        val createdFolderPath = targetChild.filePath.ifBlank { targetChild.adbPath }
        return explorerCreatedEntry(
            targetChild,
            File(createdFolderPath),
            entry.name,
            DocumentsContract.Document.MIME_TYPE_DIR,
            true
        )
    } else {
        return copyExplorerFileBetween(context, sourcePane, entry, targetPane)
    }
}

private fun copyExplorerFileBetween(
    context: Context,
    sourcePane: ExplorerPaneState,
    entry: ExplorerEntry,
    targetPane: ExplorerPaneState
): ExplorerEntry {
    var createdSafUri: Uri? = null
    var createdAdbPath: String? = null
    var createdFile: File? = null
    try {
        val output = when {
            targetPane.filePath.isNotBlank() -> {
                val target = File(targetPane.filePath, entry.name)
                check(target.createNewFile()) { "Zieldatei existiert bereits oder kann nicht angelegt werden: ${entry.name}" }
                createdFile = target
                target.outputStream()
            }
            targetPane.adbPath.isNotBlank() -> {
                val target = File(targetPane.adbPath, entry.name).absolutePath
                check(!File(target).exists()) { "Zieldatei existiert bereits: ${entry.name}" }
                // Vor dem Öffnen merken: openFile kann eine Datei bereits anlegen,
                // auch wenn das Öffnen anschließend fehlschlägt.
                createdAdbPath = target
                val descriptor = NebulaIadbBridge.openFile(
                    target,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE
                ) ?: error("Zieldatei kann nicht angelegt werden: $target")
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
            }
            else -> {
                val created = DocumentsContract.createDocument(
                    context.contentResolver, explorerParentUri(targetPane), entry.mimeType, entry.name
                ) ?: error("Zieldatei kann nicht angelegt werden: ${entry.name}")
                createdSafUri = created
                context.contentResolver.openOutputStream(created, "w")
                    ?: error("Zieldatei kann nicht beschrieben werden: ${entry.name}")
            }
        }
        output.use { destination ->
            openExplorerSourceInput(context, sourcePane, entry).use { source -> source.copyTo(destination) }
        }
        return when {
            createdFile != null -> explorerCreatedEntry(targetPane, createdFile!!, entry.name, entry.mimeType, false)
            createdAdbPath != null -> explorerCreatedEntry(targetPane, File(createdAdbPath!!), entry.name, entry.mimeType, false)
            createdSafUri != null -> ExplorerEntry(
                id = DocumentsContract.getDocumentId(createdSafUri!!),
                name = entry.name,
                uri = createdSafUri!!,
                isDirectory = false,
                mimeType = entry.mimeType,
                size = 0L,
                modified = 0L
            )
            else -> error("Zielobjekt wurde nicht registriert: ${entry.name}")
        }
    } catch (failure: Throwable) {
        // Nur das in diesem Aufruf neu angelegte Ziel entfernen; vorhandene Dateien bleiben unberührt.
        val rollback = runCatching {
            when {
                createdFile != null -> check(createdFile!!.delete()) {
                    "Unvollständige Zieldatei konnte nicht entfernt werden: ${entry.name}"
                }
                createdAdbPath != null -> check(NebulaIadbBridge.delete(createdAdbPath!!)) {
                    "Unvollständige iADB-Zieldatei konnte nicht entfernt werden: ${entry.name}"
                }
                createdSafUri != null -> check(DocumentsContract.deleteDocument(context.contentResolver, createdSafUri!!)) {
                    "Unvollständige SAF-Zieldatei konnte nicht entfernt werden: ${entry.name}"
                }
            }
        }.exceptionOrNull()
        if (rollback != null) failure.addSuppressed(rollback)
        throw failure
    }
}

private fun explorerCreatedEntry(
    pane: ExplorerPaneState,
    target: File,
    name: String,
    mimeType: String,
    isDirectory: Boolean
): ExplorerEntry {
    val uri = if (pane.tree.isNotBlank()) {
        DocumentsContract.buildDocumentUriUsingTree(pane.treeUri!!, pane.documentId)
    } else Uri.EMPTY
    val id = when {
        pane.filePath.isNotBlank() -> target.absolutePath
        pane.adbPath.isNotBlank() -> target.absolutePath
        else -> pane.documentId
    }
    return ExplorerEntry(
        id = id,
        name = name,
        uri = uri,
        isDirectory = isDirectory,
        mimeType = mimeType,
        size = if (isDirectory) 0L else target.takeIf { pane.filePath.isNotBlank() }?.length() ?: 0L,
        modified = target.takeIf { pane.filePath.isNotBlank() }?.lastModified() ?: 0L
    )
}

private fun openExplorerSourceInput(context: Context, pane: ExplorerPaneState, entry: ExplorerEntry): java.io.InputStream {
    require(!entry.isSymbolicLink) {
        "Symbolische Links werden aus Sicherheitsgründen nicht gelesen oder archiviert: ${entry.name}"
    }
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
    mimeType: String,
    transaction: ExplorerArchiveTransaction
): java.io.OutputStream {
    if (pane.filePath.isNotBlank()) {
        val target = File(pane.filePath, fileName)
        check(target.createNewFile()) { "Zieldatei existiert bereits oder kann nicht angelegt werden: $fileName" }
        transaction.register { check(target.delete()) { "Rollback-Datei konnte nicht entfernt werden: $fileName" } }
        return target.outputStream()
    }
    if (pane.adbPath.isNotBlank()) {
        val target = File(pane.adbPath, fileName).absolutePath
        check(!File(target).exists()) { "Zieldatei existiert bereits: $fileName" }
        transaction.register { check(NebulaIadbBridge.delete(target)) { "iADB-Rollback-Datei konnte nicht entfernt werden: $fileName" } }
        val descriptor = NebulaIadbBridge.openFile(
            target,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE
        ) ?: error("Zieldatei kann nicht angelegt werden: $target")
        return ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
    }
    val created = DocumentsContract.createDocument(
        context.contentResolver, explorerParentUri(pane), mimeType, fileName
    ) ?: error("Zieldatei kann nicht angelegt werden: $fileName")
    transaction.register {
        check(DocumentsContract.deleteDocument(context.contentResolver, created)) {
            "SAF-Rollback-Datei konnte nicht entfernt werden: $fileName"
        }
    }
    return context.contentResolver.openOutputStream(created, "w")
        ?: error("Zieldatei kann nicht beschrieben werden: $fileName")
}

private fun deleteExplorerEntryFromPane(context: Context, pane: ExplorerPaneState, entry: ExplorerEntry) {
    if (pane.filePath.isNotBlank()) {
        val target = File(entry.id)
        val deleted = deleteExplorerFileTreeSafely(target)
        check(deleted) { "Löschen fehlgeschlagen: ${entry.name}" }
    } else if (pane.adbPath.isNotBlank()) {
        check(NebulaIadbBridge.delete(entry.id)) { "Löschen fehlgeschlagen: ${entry.name}" }
    } else {
        deleteExplorerEntry(context, pane.treeUri!!, entry)
    }
}
