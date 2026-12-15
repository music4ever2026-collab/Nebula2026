package de.firetvstick2k2.nebulastream.vault

import android.net.Uri
import android.content.Intent
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.os.Bundle
import android.content.res.Configuration
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.R
import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private enum class VaultScreen { HOME, PASSWORD, OPEN, IMAGE, VIDEO }
private enum class VaultPasswordMode { CREATE, OPEN, UPDATE, IMPORT_COPY, IMPORT_MOVE }

class VaultAccessActivity : FragmentActivity() {
    private var screen by mutableStateOf(VaultScreen.HOME)
    private var deviceOrientation by mutableIntStateOf(Configuration.ORIENTATION_UNDEFINED)
    private var passwordMode by mutableStateOf(VaultPasswordMode.OPEN)
    private var pendingContainer: Uri? = null
    private var openedVault: VaultSafContainerStore.OpenedVault? = null
    private var vaultFiles by mutableStateOf<List<VaultSafContainerStore.ExtractedFile>>(emptyList())
    private var imageIndex by mutableIntStateOf(0)
    private var videoFile by mutableStateOf<VaultSafContainerStore.ExtractedFile?>(null)
    private var errorMessage by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(false)
    private var activityStopped = false
    private lateinit var createVersionDocument: ActivityResultLauncher<String>
    private var pendingVersionStage: File? = null
    private var pendingVersionOriginal: Uri? = null
    private var pendingImportUris: List<Uri> = emptyList()
    private var pendingMoveSources: List<Uri> = emptyList()
    private var requestedImportMode = VaultPasswordMode.IMPORT_COPY
    private lateinit var importFiles: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Vault activity created")
        deviceOrientation = resources.configuration.orientation
        // TEMPORÄR: Screenshots im Private Vault für die visuelle Fehlerdiagnose erlauben.
        // FLAG_SECURE nach Abschluss der gemeinsamen UI-Prüfung wieder aktivieren.
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) {
            finish()
            return
        }

        val createContainer = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri -> beginPasswordFlow(uri, VaultPasswordMode.CREATE) }
        val openContainer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            beginPasswordFlow(uri, VaultPasswordMode.OPEN)
        }
        createVersionDocument = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri -> publishPreparedVersion(uri) }
        importFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val uris = if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
                buildList {
                    val clip = data.clipData
                    if (clip != null) {
                        for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let { add(it) }
                    } else {
                        data.data?.let { add(it) }
                    }
                }.distinct()
            } else emptyList()
            if (uris.isNotEmpty()) {
                // Retain read/write grants when the provider returns persistable permissions.
                uris.forEach { uri ->
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                }
                pendingImportUris = uris
                passwordMode = requestedImportMode
                errorMessage = null
                screen = VaultScreen.PASSWORD
            } else {
                pendingImportUris = emptyList()
                passwordMode = VaultPasswordMode.OPEN
                screen = VaultScreen.HOME
            }
        }

        setContent {
            SideEffect {
                val mediaViewer = screen == VaultScreen.IMAGE || screen == VaultScreen.VIDEO
                setImmersiveMediaMode(mediaViewer && deviceOrientation == Configuration.ORIENTATION_LANDSCAPE)
            }
            MaterialTheme(colorScheme = darkColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF00A8FF),
                onPrimary = androidx.compose.ui.graphics.Color(0xFF001018),
                secondary = androidx.compose.ui.graphics.Color(0xFF69C9FF),
                onSecondary = androidx.compose.ui.graphics.Color(0xFF001018),
                background = androidx.compose.ui.graphics.Color(0xFF000000),
                onBackground = androidx.compose.ui.graphics.Color(0xFFF5F8FC),
                surface = androidx.compose.ui.graphics.Color(0xFF080B12),
                onSurface = androidx.compose.ui.graphics.Color(0xFFF5F8FC),
                surfaceVariant = androidx.compose.ui.graphics.Color(0xFF182433),
                onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB8C7D6),
                outline = androidx.compose.ui.graphics.Color(0xFF66839A),
                error = androidx.compose.ui.graphics.Color(0xFFFF6B6B),
                onError = androidx.compose.ui.graphics.Color(0xFF1A0000)
            )) {
                VaultAccessScreen(
                    screen = screen,
                    mode = passwordMode,
                    files = vaultFiles,
                    imageIndex = imageIndex,
                    videoFile = videoFile,
                    error = errorMessage,
                    busy = busy,
                    onCreate = { createContainer.launch("NEBULA-Privat.nfault") },
                    onOpen = { openContainer.launch(arrayOf("*/*")) },
                    onCreateVersion = { beginVersionPasswordFlow() },
                    onImportCopy = { launchImportPicker(VaultPasswordMode.IMPORT_COPY) },
                    onImportMove = { launchImportPicker(VaultPasswordMode.IMPORT_MOVE) },
                    onDeleteFiles = { names -> deleteSessionFiles(names) },
                    onPasswordSubmit = { password, confirmation -> unlockOrCreate(password, confirmation) },
                    onCancelPassword = {
                        errorMessage = null
                        if (passwordMode == VaultPasswordMode.UPDATE && openedVault != null) {
                            screen = VaultScreen.OPEN
                        } else {
                            pendingContainer = null
                            pendingImportUris = emptyList()
                            passwordMode = VaultPasswordMode.OPEN
                            screen = VaultScreen.HOME
                        }
                    },
                    onDismount = { dismountVault() },
                    onOpenFile = { file ->
                        when {
                            file.category == "images" || file.mimeType.startsWith("image/") -> {
                                val images = vaultFiles.filter {
                                    it.category == "images" || it.mimeType.startsWith("image/")
                                }
                                imageIndex = images.indexOfFirst { it.file == file.file }.coerceAtLeast(0)
                                screen = VaultScreen.IMAGE
                            }
                            file.category == "videos" || file.mimeType.startsWith("video/") -> {
                                videoFile = file
                                screen = VaultScreen.VIDEO
                            }
                        }
                    },
                    onCloseViewer = {
                        videoFile = null
                        screen = VaultScreen.OPEN
                    }
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        deviceOrientation = newConfig.orientation
    }

    override fun onStart() {
        super.onStart()
        activityStopped = false
    }

    private fun beginPasswordFlow(uri: Uri?, mode: VaultPasswordMode) {
        if (uri == null) return
        if (uri.scheme != "content") {
            errorMessage = getString(R.string.vault_error_invalid_location)
            screen = VaultScreen.HOME
            return
        }
        pendingContainer = uri
        passwordMode = mode
        errorMessage = null
        screen = VaultScreen.PASSWORD
    }

    private fun launchImportPicker(mode: VaultPasswordMode) {
        if (openedVault == null || pendingContainer == null || busy) return
        requestedImportMode = mode
        NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Import picker requested; mode=" + if (mode == VaultPasswordMode.IMPORT_COPY) "COPY" else "MOVE")
        importFiles.launch(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                )
            }
        )
    }

    private fun beginVersionPasswordFlow() {
        if (openedVault == null || pendingContainer == null || busy) return
        passwordMode = VaultPasswordMode.UPDATE
        errorMessage = null
        screen = VaultScreen.PASSWORD
    }

    private fun unlockOrCreate(password: CharArray, confirmation: CharArray) {
        if (passwordMode == VaultPasswordMode.UPDATE) {
            prepareVersionAndChooseDestination(password)
            confirmation.fill('\u0000')
            return
        }
        val uri = pendingContainer
        if (uri == null || busy) {
            password.fill('\u0000')
            confirmation.fill('\u0000')
            return
        }
        if (password.isEmpty() || (passwordMode == VaultPasswordMode.CREATE && !password.contentEquals(confirmation))) {
            errorMessage = getString(
                if (passwordMode == VaultPasswordMode.CREATE) R.string.vault_password_mismatch
                else R.string.vault_password_invalid
            )
            password.fill('\u0000')
            confirmation.fill('\u0000')
            return
        }

        busy = true
        errorMessage = null
        NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Password flow started; mode=" + passwordMode.name)
        lifecycleScope.launch {
            var transientMount: VaultSafContainerStore.OpenedVault? = null
            try {
                val mounted = withContext(Dispatchers.IO) {
                    if (passwordMode == VaultPasswordMode.CREATE) {
                        VaultSafContainerStore.createEmptyAndVerify(
                            contentResolver, uri, File(cacheDir, "vault_sessions"), password
                        )
                    }
                    VaultSafContainerStore.openAndExtract(
                        contentResolver, uri, File(cacheDir, "vault_sessions"), password
                    )
                }
                transientMount = mounted
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Container authenticated and opened; fileCount=" + mounted.files.size)
                if (passwordMode == VaultPasswordMode.IMPORT_COPY || passwordMode == VaultPasswordMode.IMPORT_MOVE) {
                    val candidate = withContext(Dispatchers.IO) {
                        prepareImportCandidate(uri, mounted, password, pendingImportUris)
                    }
                    if (activityStopped || isFinishing || isDestroyed) {
                        candidate.delete()
                        mounted.sessionDirectory.deleteRecursively()
                        transientMount = null
                    } else {
                        mounted.sessionDirectory.deleteRecursively()
                        transientMount = null
                        pendingVersionStage = candidate
                        pendingVersionOriginal = uri
                        pendingMoveSources = if (passwordMode == VaultPasswordMode.IMPORT_MOVE) pendingImportUris else emptyList()
                        clearMountedVault()
                        pendingImportUris = emptyList()
                        screen = VaultScreen.HOME
                        createVersionDocument.launch("NEBULA-Privat-neu.nfault")
                    }
                } else if (activityStopped || isFinishing || isDestroyed) {
                    mounted.sessionDirectory.deleteRecursively()
                    transientMount = null
                } else {
                    clearMountedVault()
                    openedVault = mounted
                    vaultFiles = mounted.files
                    transientMount = null
                    pendingContainer = uri
                    screen = VaultScreen.OPEN
                }
            } catch (failure: Exception) {
                NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Password/open/import operation failed; type=" + failure.javaClass.simpleName, "ERROR", failure)
                transientMount?.sessionDirectory?.deleteRecursively()
                errorMessage = failure.message ?: getString(R.string.vault_error_open_failed)
            } finally {
                password.fill('\u0000')
                confirmation.fill('\u0000')
                busy = false
            }
        }
    }

    private fun prepareImportCandidate(
        original: Uri,
        mounted: VaultSafContainerStore.OpenedVault,
        password: CharArray,
        sourceUris: List<Uri>
    ): File {
        require(sourceUris.isNotEmpty()) { "Bitte wähle mindestens eine Datei aus." }
        val importDirectory = File(cacheDir, "vault_import_stage")
        require(importDirectory.isDirectory || importDirectory.mkdirs()) { "Import-Zwischenspeicher nicht verfügbar." }
        importDirectory.listFiles()?.forEach { it.delete() }
        val imported = mutableListOf<File>()
        val categories = mounted.files.associate { it.name to it.category }.toMutableMap()
        val knownNames = mounted.files.map { it.name }.toMutableSet()
        var totalBytes = mounted.files.sumOf { it.size }

        try {
            sourceUris.forEachIndexed { index, uri ->
                require(uri.scheme == "content") { "Ungültige Quelldatei." }
                val displayName = contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Import-$index"
                require(displayName.isNotBlank() && displayName == File(displayName).name &&
                    !displayName.contains('/') && !displayName.contains('\\') &&
                    !displayName.contains('\u0000') && displayName != "." && displayName != "..") {
                    "Ungültiger Dateiname: $displayName"
                }
                require(displayName != ".nebula-vault-categories-v1") { "Reservierter Dateiname." }
                require(knownNames.add(displayName)) {
                    "Die Datei '$displayName' existiert bereits im Tresor. Bitte benenne eine der Dateien vorher um."
                }
                val target = File(importDirectory, displayName)
                val extension = displayName.substringAfterLast('.', "").lowercase()
                val mime = contentResolver.getType(uri)
                    ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    ?: "application/octet-stream"
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target, false).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        try {
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                require(count.toLong() <= NebulaVaultContainer.MAX_CONTAINER_BYTES - totalBytes) {
                                    "Der Inhalt überschreitet die 10-GiB-Grenze des Tresors."
                                }
                                output.write(buffer, 0, count)
                                totalBytes += count
                            }
                            output.fd.sync()
                        } finally {
                            buffer.fill(0)
                        }
                    }
                } ?: throw IllegalStateException("Quelldatei kann nicht gelesen werden: $displayName")
                imported += target
                categories[displayName] = when {
                    mime.startsWith("image/") -> "images"
                    mime.startsWith("video/") -> "videos"
                    else -> "files"
                }
            }

            return VaultSafContainerStore.prepareNewVersionStage(
                resolver = contentResolver,
                original = original,
                privateCacheDirectory = File(cacheDir, "vault_sessions"),
                password = password,
                sourceFiles = mounted.files.map { it.file } + imported,
                categories = categories
            )
        } finally {
            importDirectory.deleteRecursively()
        }
    }

    private fun prepareVersionAndChooseDestination(password: CharArray) {
        val original = pendingContainer
        val current = openedVault
        if (original == null || current == null || busy) {
            password.fill('\u0000')
            return
        }
        busy = true
        errorMessage = null
        lifecycleScope.launch {
            var candidate: File? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    VaultSafContainerStore.prepareNewVersionStage(
                        resolver = contentResolver,
                        original = original,
                        privateCacheDirectory = File(cacheDir, "vault_sessions"),
                        password = password,
                        sourceFiles = vaultFiles.map { it.file },
                        categories = vaultFiles.associate { it.name to it.category }
                    )
                }
                candidate = prepared
                if (activityStopped || isFinishing || isDestroyed) {
                    prepared.delete()
                    candidate = null
                } else {
                    pendingVersionStage = prepared
                    pendingVersionOriginal = original
                    clearMountedVault()
                    screen = VaultScreen.HOME
                    createVersionDocument.launch("NEBULA-Privat-neu.nfault")
                }
            } catch (failure: Exception) {
                errorMessage = failure.message ?: "Die neue Tresor-Version konnte nicht vorbereitet werden."
                screen = if (openedVault != null) VaultScreen.OPEN else VaultScreen.HOME
                candidate?.delete()
            } finally {
                password.fill('\u0000')
                busy = false
            }
        }
    }

    private fun publishPreparedVersion(destination: Uri?) {
        val candidate = pendingVersionStage
        val original = pendingVersionOriginal
        if (destination == null || candidate == null || original == null) {
            candidate?.delete()
            pendingVersionStage = null
            pendingVersionOriginal = null
            pendingMoveSources = emptyList()
            if (destination == null) errorMessage = "Speichern abgebrochen. Der ursprüngliche Tresor blieb unverändert; Quelldateien wurden nicht gelöscht."
            screen = VaultScreen.HOME
            return
        }
        if (destination.scheme != "content") {
            candidate.delete()
            pendingVersionStage = null
            pendingVersionOriginal = null
            pendingMoveSources = emptyList()
            errorMessage = getString(R.string.vault_error_invalid_location)
            screen = VaultScreen.HOME
            return
        }

        busy = true
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    VaultSafContainerStore.writePreparedVersionAndVerify(
                        contentResolver, original, destination, candidate
                    )
                }
                val moveSources = pendingMoveSources
                val deletedCount = if (moveSources.isNotEmpty()) {
                    withContext(Dispatchers.IO) { deleteImportedSources(moveSources) }
                } else 0
                errorMessage = if (moveSources.isEmpty()) {
                    "Kopie erfolgreich: Die neue Tresor-Datei wurde gespeichert und bytegenau geprüft. Die Originaldateien bleiben unverändert. Bitte binde anschließend die soeben angelegte neue Tresordatei ein, um den Inhalt zu kontrollieren."
                } else {
                    val remaining = moveSources.size - deletedCount
                    "Tresor-Version gespeichert und geprüft. Quelldateien gelöscht: $deletedCount von ${moveSources.size}. " +
                        if (remaining > 0) "$remaining Quelldatei(en) blieben erhalten, weil Android das Löschen nicht freigegeben hat. " +
                        "Binde nun die soeben angelegte neue Tresordatei ein."
                        else "Alle ausgewählten Originaldateien wurden gelöscht. Binde nun 'NEBULA-Privat-neu.nfault' ein."
                }
            } catch (failure: Exception) {
                errorMessage = failure.message ?: "Die neue Tresor-Version konnte nicht sicher gespeichert werden. Der ursprüngliche Tresor blieb erhalten."
            } finally {
                candidate.delete()
                pendingVersionStage = null
                pendingVersionOriginal = null
                pendingMoveSources = emptyList()
                busy = false
                screen = VaultScreen.HOME
            }
        }
    }

    private fun deleteImportedSources(sources: List<Uri>): Int {
        var deleted = 0
        sources.forEach { uri ->
            val canDelete = runCatching {
                if (!DocumentsContract.isDocumentUri(this, uri)) return@runCatching false
                contentResolver.query(
                    uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) false
                    else {
                        val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                        index >= 0 &&
                            (cursor.getLong(index) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE.toLong()) != 0L
                    }
                } ?: false
            }.getOrDefault(false)
            if (canDelete && runCatching {
                DocumentsContract.deleteDocument(contentResolver, uri)
            }.getOrDefault(false)) deleted++
        }
        return deleted
    }

    private fun setImmersiveMediaMode(enabled: Boolean) {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (enabled) {
            (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        } else {
            View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    private fun dismountVault() {
        videoFile = null
        clearMountedVault()
        pendingContainer = null
        errorMessage = null
        screen = VaultScreen.HOME
    }

    private fun deleteSessionFiles(names: Set<String>) {
        if (openedVault == null || names.isEmpty() || busy) return
        val targets = vaultFiles.filter { it.name in names }
        if (targets.size != names.size) {
            errorMessage = "Mindestens eine ausgewählte Datei ist nicht mehr vorhanden."
            return
        }
        val failed = targets.filterNot { it.file.isFile && it.file.delete() }
        val removed = targets.filterNot { it in failed }
        vaultFiles = vaultFiles.filterNot { it in removed }
        errorMessage = when {
            failed.isEmpty() -> "${removed.size} Datei(en) aus der geöffneten Sitzung entfernt. Zum dauerhaften Übernehmen anschließend eine neue Tresor-Version speichern."
            removed.isEmpty() -> "Die ausgewählten Dateien konnten nicht aus der Sitzung gelöscht werden."
            else -> "${removed.size} Datei(en) entfernt. ${failed.size} Datei(en) konnten nicht gelöscht werden."
        }
        videoFile = null
        screen = VaultScreen.OPEN
    }

    private fun clearMountedVault() {
        openedVault?.sessionDirectory?.deleteRecursively()
        openedVault = null
        vaultFiles = emptyList()
    }

    override fun onStop() {
        activityStopped = true
        videoFile = null
        clearMountedVault()
        if (screen != VaultScreen.HOME && screen != VaultScreen.PASSWORD) screen = VaultScreen.HOME
        setImmersiveMediaMode(false)
        super.onStop()
    }

    override fun onDestroy() {
        clearMountedVault()
        pendingVersionStage?.delete()
        pendingVersionStage = null
        super.onDestroy()
    }
}

@Composable
private fun VaultAccessScreen(
    screen: VaultScreen,
    mode: VaultPasswordMode,
    files: List<VaultSafContainerStore.ExtractedFile>,
    imageIndex: Int,
    videoFile: VaultSafContainerStore.ExtractedFile?,
    error: String?,
    busy: Boolean,
    onCreate: () -> Unit,
    onOpen: () -> Unit,
    onCreateVersion: () -> Unit,
    onImportCopy: () -> Unit,
    onImportMove: () -> Unit,
    onDeleteFiles: (Set<String>) -> Unit,
    onPasswordSubmit: (CharArray, CharArray) -> Unit,
    onCancelPassword: () -> Unit,
    onDismount: () -> Unit,
    onOpenFile: (VaultSafContainerStore.ExtractedFile) -> Unit,
    onCloseViewer: () -> Unit
 ) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color(0xFF05080D)) {
        when (screen) {
            VaultScreen.IMAGE -> {
                val images = files.filter { it.category == "images" || it.mimeType.startsWith("image/") }
                VaultImageViewer(
                    files = images,
                    initialIndex = imageIndex,
                    onClose = onCloseViewer
                )
            }

            VaultScreen.VIDEO -> {
                val currentVideo = videoFile
                if (currentVideo != null) {
                    VaultVideoViewer(file = currentVideo, onClose = onCloseViewer)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Video nicht verfügbar")
                    }
                }
            }

            VaultScreen.HOME -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Lock, null, tint = androidx.compose.ui.graphics.Color(0xFF55C8FF), modifier = Modifier.size(58.dp))
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.vault_portable_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.vault_create_container))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.vault_mount_container))
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }

            VaultScreen.PASSWORD -> PasswordScreen(
                mode = mode,
                error = error,
                busy = busy,
                onSubmit = onPasswordSubmit,
                onCancel = onCancelPassword
            )

            VaultScreen.OPEN -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.vault_mounted_count, files.size))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        selectionMode = !selectionMode
                        selectedNames = emptySet()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (selectionMode) "Abbrechen" else "Auswählen")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportCopy, enabled = !busy, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                            Text("Kopieren")
                        }
                        Button(onClick = onImportMove, enabled = !busy, modifier = Modifier.weight(1f)) {
                            Text("Verschieben")
                        }
                    }
                }
                if (selectionMode && selectedNames.isNotEmpty()) {
                    Button(
                        onClick = { showDeleteConfirmation = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Ausgewählte löschen (${selectedNames.size})")
                    }
                }
                if (files.isEmpty()) {
                    Text(stringResource(R.string.vault_empty_container), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(files, key = { it.name }) { file ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = file.name in selectedNames,
                                        onCheckedChange = { checked ->
                                            selectedNames = if (checked) selectedNames + file.name
                                            else selectedNames - file.name
                                        }
                                    )
                                }
                                Column(
                                    Modifier.weight(1f)
                                        .clickable {
                                            if (selectionMode) {
                                                selectedNames = if (file.name in selectedNames) selectedNames - file.name
                                                else selectedNames + file.name
                                            } else onOpenFile(file)
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                Text(file.name, style = MaterialTheme.typography.titleMedium)
                                Text("${file.category} · ${file.size} Byte", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (file.category == "images" || file.category == "videos" ||
                                    file.mimeType.startsWith("image/") || file.mimeType.startsWith("video/")) {
                                    Text("Antippen zum Öffnen", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
                if (showDeleteConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirmation = false },
                        title = { Text("Dateien löschen?") },
                        text = {
                            Text("${selectedNames.size} ausgewählte Datei(en) werden aus der geöffneten Tresor-Sitzung entfernt. Dauerhaft übernommen wird die Löschung erst nach dem Speichern einer neuen Tresor-Version. Die bisherige Tresordatei bleibt unverändert.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                onDeleteFiles(selectedNames)
                                selectedNames = emptySet()
                                selectionMode = false
                                showDeleteConfirmation = false
                            }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDeleteConfirmation = false }) { Text("Abbrechen") }
                        }
                    )
                }
                Spacer(Modifier.weight(1f, fill = false))
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                Text(stringResource(R.string.vault_dismount_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onCreateVersion, modifier = Modifier.fillMaxWidth()) {
                    Text("Neue Tresor-Version speichern")
                }
                Button(onClick = onDismount, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.vault_dismount))
                }
            }
        }
    }
}

@Composable
private fun PasswordScreen(
    mode: VaultPasswordMode,
    error: String?,
    busy: Boolean,
    onSubmit: (CharArray, CharArray) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember(mode) { mutableStateOf("") }
    var confirmation by remember(mode) { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Text(
            when (mode) {
                VaultPasswordMode.CREATE -> stringResource(R.string.vault_set_container_password)
                VaultPasswordMode.OPEN -> stringResource(R.string.vault_enter_password)
                VaultPasswordMode.UPDATE -> "Bitte bestätige das aktuelle Tresor-Passwort, um eine neue Version zu erstellen."
                VaultPasswordMode.IMPORT_COPY -> "Bestätige dein Tresor-Passwort, um die ausgewählten Dateien zu kopieren."
                VaultPasswordMode.IMPORT_MOVE -> "Bestätige dein Tresor-Passwort, um die ausgewählten Dateien sicher zu verschieben."
            }
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.vault_password)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !busy
        )
        if (mode == VaultPasswordMode.CREATE) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = confirmation,
                onValueChange = { confirmation = it },
                label = { Text(stringResource(R.string.vault_confirm_password)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                enabled = !busy
            )
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (busy) {
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator()
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { onSubmit(password.toCharArray(), confirmation.toCharArray()) },
            enabled = !busy && password.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when (mode) {
                    VaultPasswordMode.CREATE -> stringResource(R.string.vault_create)
                    VaultPasswordMode.OPEN -> stringResource(R.string.vault_mount_container)
                    VaultPasswordMode.UPDATE -> "Neue Version vorbereiten"
                    VaultPasswordMode.IMPORT_COPY -> "Dateien kopieren"
                    VaultPasswordMode.IMPORT_MOVE -> "Dateien verschieben"
                }
            )
        }
        TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.vault_cancel)) }
    }
}
