package de.firetvstick2k2.nebulastream.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
import java.net.URLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val VaultPickerBackground = Color(0xFF05080D)
private val VaultPickerCard = Color(0xFF0B1420)
private val VaultPickerAccent = Color(0xFF00A8FF)
private val VaultPickerText = Color(0xFFEAF4FC)
private val VaultPickerMuted = Color(0xFF91A4B5)

/** A source selected in the Vault picker. No source is modified by this component. */
data class VaultPickedFile(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val size: Long,
    val isDirectory: Boolean = false
)

private data class VaultPickerLocation(
    val filePath: String = "",
    val treeUri: Uri? = null,
    val documentId: String = "",
    val rootDocumentId: String = "",
    val names: List<String> = emptyList(),
    val documentIds: List<String> = emptyList()
)

private data class VaultPickerEntry(
    val id: String,
    val name: String,
    val uri: Uri,
    val mimeType: String,
    val size: Long,
    val directory: Boolean
)

/**
 * Independent, read-only Vault file browser.
 *
 * It intentionally does not call or modify NebulaExplorerScreen and contains no iADB
 * integration or file-management actions. Import/move and source deletion belong to a
 * later authenticated container transaction, not to this picker.
 */
@Composable
fun VaultFilePickerScreen(
    onCancel: () -> Unit,
    onFilesSelected: (List<VaultPickedFile>) -> Unit,
    onExternalPickerLaunched: () -> Unit = {},
    onExternalPickerReturned: () -> Unit = {}
) {
    val context = LocalContext.current
    val directRoot = remember(context) {
        val root = File("/storage/emulated/0")
        if (hasVaultDirectStorageAccess(context) && root.isDirectory && root.canRead()) {
            runCatching { root.canonicalPath }.getOrNull()
        } else null
    }
    var location by remember {
        mutableStateOf(directRoot?.let {
            VaultPickerLocation(filePath = it, documentId = it, rootDocumentId = it, names = listOf("Interner Speicher"), documentIds = listOf(it))
        } ?: VaultPickerLocation())
    }
    var entries by remember { mutableStateOf<List<VaultPickerEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<Map<String, VaultPickedFile>>(emptyMap()) }
    var submitting by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onExternalPickerReturned()
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                val rootId = DocumentsContract.getTreeDocumentId(uri)
                location = VaultPickerLocation(
                    treeUri = uri,
                    documentId = rootId,
                    rootDocumentId = rootId,
                    names = listOf("Freigegebener Ordner"),
                    documentIds = listOf(rootId)
                )
                selected = emptyMap()
                error = null
            }.onFailure { error = "Der Ordnerzugriff konnte nicht übernommen werden: ${it.message}" }
        }
    }

    fun refresh(target: VaultPickerLocation) {
        loading = true
        error = null
        runCatching { listVaultPickerEntries(context, target) }
            .onSuccess { entries = it; location = target }
            .onFailure { error = it.message ?: "Ordner kann nicht gelesen werden."; entries = emptyList() }
        loading = false
    }

    LaunchedEffect(location.filePath, location.treeUri, location.documentId) {
        if (location.filePath.isNotBlank() || location.treeUri != null) refresh(location)
    }

    val canGoBack = location.names.size > 1
    Column(Modifier.fillMaxSize().background(VaultPickerBackground).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = if (canGoBack) {
                {
                    val parent = vaultPickerParent(location)
                    refresh(parent)
                }
            } else onCancel) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Zurück", tint = VaultPickerText)
            }
            Column(Modifier.weight(1f)) {
                Text("VAULT-EXPLORER", color = VaultPickerAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(location.names.lastOrNull() ?: "Speicher auswählen", color = VaultPickerText, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${selected.size} gewählt", color = VaultPickerMuted, style = MaterialTheme.typography.labelMedium)
        }
        if (location.filePath.isBlank() && location.treeUri == null) {
            Spacer(Modifier.height(20.dp))
            Text("Wähle den internen Speicher oder einen freigegebenen Ordner aus.", color = VaultPickerMuted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                onExternalPickerLaunched()
                treePicker.launch(null)
            }) { Text("Ordnerzugriff auswählen") }
        }
        error?.let {
            Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(vertical = 8.dp))
        }
        if (entries.any { !it.directory }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    selected = selected + entries.filter { !it.directory }.associate { entry ->
                        entry.uri.toString() to VaultPickedFile(entry.uri, entry.name, entry.mimeType, entry.size)
                    }
                }) { Text("Alle markieren") }
                TextButton(onClick = { selected = emptyMap() }) { Text("Auswahl aufheben") }
            }
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = VaultPickerAccent)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(entries, key = { it.id }) { entry ->
                val key = entry.uri.toString()
                val isSelected = selected.containsKey(key)
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) Color(0xFF12314A) else VaultPickerCard)
                        .clickable {
                            if (entry.directory) {
                                refresh(vaultPickerOpen(location, entry))
                            } else {
                                selected = if (isSelected) selected - key else selected + (key to
                                    VaultPickedFile(entry.uri, entry.name, entry.mimeType, entry.size))
                            }
                        }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.Center) {
                        when {
                            entry.directory -> Icon(Icons.Default.Folder, null, tint = VaultPickerAccent, modifier = Modifier.size(48.dp))
                            entry.mimeType.startsWith("image/") -> AsyncImage(
                                model = entry.uri, contentDescription = entry.name,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                            )
                            entry.mimeType.startsWith("video/") -> Icon(Icons.Default.VideoLibrary, null, tint = VaultPickerAccent, modifier = Modifier.size(42.dp))
                            else -> Icon(Icons.Default.InsertDriveFile, null, tint = VaultPickerMuted, modifier = Modifier.size(42.dp))
                        }
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = "Ausgewählt", tint = Color.White,
                                modifier = Modifier.align(Alignment.TopEnd).background(VaultPickerAccent, RoundedCornerShape(50)).padding(3.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(entry.name, color = VaultPickerText, style = MaterialTheme.typography.labelMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!entry.directory) Text(formatVaultPickerSize(entry.size), color = VaultPickerMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (submitting) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = VaultPickerAccent)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, enabled = !submitting, modifier = Modifier.weight(1f)) { Text("Abbrechen") }
            Button(
                onClick = {
                    if (!submitting && selected.isNotEmpty()) {
                        submitting = true
                        onFilesSelected(selected.values.toList())
                    }
                },
                enabled = selected.isNotEmpty() && !submitting,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = VaultPickerAccent)
            ) { Text("Auswahl übernehmen") }
        }
    }
}

private fun hasVaultDirectStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
    else context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

private fun listVaultPickerEntries(context: Context, location: VaultPickerLocation): List<VaultPickerEntry> {
    if (location.filePath.isNotBlank()) {
        val folder = File(location.filePath)
        check(folder.isDirectory && folder.canRead()) { "Ordner ist nicht erreichbar: ${folder.path}" }
        return (folder.listFiles() ?: error("Ordner kann nicht aufgelistet werden."))
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { file ->
                val mime = if (file.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR
                    else URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"
                VaultPickerEntry(file.absolutePath, file.name, Uri.fromFile(file), mime,
                    if (file.isFile) file.length() else 0L, file.isDirectory)
            }
    }
    val tree = location.treeUri ?: return emptyList()
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, location.documentId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE
    )
    val result = mutableListOf<VaultPickerEntry>()
    context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
            val id = cursor.getString(idColumn) ?: continue
            val name = cursor.getString(nameColumn) ?: "(Unbenannt)"
            val mime = cursor.getString(mimeColumn) ?: "application/octet-stream"
            result += VaultPickerEntry(
                id, name, DocumentsContract.buildDocumentUriUsingTree(tree, id), mime,
                if (cursor.isNull(sizeColumn)) 0L else cursor.getLong(sizeColumn),
                mime == DocumentsContract.Document.MIME_TYPE_DIR
            )
        }
    } ?: error("Der Dokumentanbieter hat keine Ordnerliste geliefert.")
    return result.sortedWith(compareBy<VaultPickerEntry> { !it.directory }.thenBy { it.name.lowercase() })
}

private fun vaultPickerOpen(location: VaultPickerLocation, entry: VaultPickerEntry): VaultPickerLocation =
    if (location.filePath.isNotBlank()) {
        location.copy(filePath = entry.id, documentId = entry.id, names = location.names + entry.name,
            documentIds = location.documentIds + entry.id)
    } else {
        location.copy(documentId = entry.id, names = location.names + entry.name,
            documentIds = location.documentIds + entry.id)
    }

private fun vaultPickerParent(location: VaultPickerLocation): VaultPickerLocation {
    if (location.names.size <= 1) return location
    if (location.filePath.isNotBlank()) {
        val parent = File(location.filePath).parentFile?.canonicalPath ?: location.filePath
        val root = location.rootDocumentId
        if (parent != root && !parent.startsWith(root + File.separator)) return location
        return location.copy(filePath = parent, documentId = parent, names = location.names.dropLast(1),
            documentIds = location.documentIds.dropLast(1))
    }
    val ids = location.documentIds.dropLast(1)
    return location.copy(documentId = ids.lastOrNull() ?: location.rootDocumentId,
        names = location.names.dropLast(1), documentIds = ids)
}

private fun formatVaultPickerSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024L * 1024L -> "${bytes / (1024 * 1024)} MB"
    else -> "${bytes / (1024L * 1024L * 1024L)} GB"
}
