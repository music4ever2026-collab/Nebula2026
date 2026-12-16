package de.firetvstick2k2.nebulastream.vault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.database.Cursor
import android.provider.OpenableColumns
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger
import de.firetvstick2k2.nebulastream.vault.nfc.NfcContainer
import de.firetvstick2k2.nebulastream.vault.nfc.NfcContainerFileStore
import de.firetvstick2k2.nebulastream.vault.nfc.NfcSafContainerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.nio.file.StandardOpenOption

private val NfcBlack = Color(0xFF05080D)
private val NfcPanel = Color(0xFF101A27)
private val NfcBlue = Color(0xFF00A8FF)

class VaultAccessActivity : FragmentActivity() {
    private var selectedSources by mutableStateOf<List<Uri>>(emptyList())
    private var destinationTree by mutableStateOf<Uri?>(null)
    private var openedContainer by mutableStateOf<File?>(null)
    private var openedEntries by mutableStateOf<List<EntryRow>>(emptyList())
    private var status by mutableStateOf("Nur lokaler Gerätespeicher. Keine Cloud-Anbieter.")
    private var busy by mutableStateOf(false)
    private var password by mutableStateOf("")
    private var containerName by mutableStateOf("Privater-Container.NFC")
    private var savedContainers by mutableStateOf<List<ContainerRow>>(emptyList())
    private var showBiometricOffer by mutableStateOf(false)
    private var pendingBiometricContainer by mutableStateOf<Uri?>(null)

    private data class EntryRow(val path: String, val directory: Boolean, val size: Long)
    private data class ContainerRow(val uri: Uri, val name: String, val size: Long)

    private val sourcePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        selectedSources = it
        if (it.isNotEmpty()) status = "${it.size} Quelldatei(en) ausgewählt."
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            destinationTree = uri
            getSharedPreferences("nebula_nfc", MODE_PRIVATE).edit().putString("storage_tree_uri", uri.toString()).apply()
            refreshContainerList()
            status = "Speicherordner dauerhaft gemerkt."
        }
    }
    private val containerPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
            val saved = prefs.getStringSet("remembered_containers", emptySet())?.toMutableSet() ?: mutableSetOf()
            saved.add(uri.toString())
            prefs.edit().putStringSet("remembered_containers", saved).apply()
            requestContainerBiometric(uri)
            restoreRememberedContainers()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        restoreStorageFolder()
        restoreRememberedContainers()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = NfcBlue, background = NfcBlack, surface = NfcPanel, onBackground = Color.White, onSurface = Color.White)) {
                Screen()
            }
        }
    }

    @Composable
    private fun Screen() {
        Surface(Modifier.fillMaxSize(), color = NfcBlack) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("NEBULA", color = NfcBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 7.sp)
                    Text("VAULT", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                    Text("DEIN PRIVATER SPEICHER", color = Color(0xFF79CFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1B2A)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF16466A))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✦", color = NfcBlue, fontSize = 24.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (openedContainer == null) "Tresor-Zentrale" else "Tresor geöffnet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("Verschlüsselt · lokal · privat", color = Color(0xFF9DB9D0), fontSize = 12.sp)
                            }
                            Text("● GESCHÜTZT", color = Color(0xFF79D7FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(if (openedContainer == null) "Lege einen verschlüsselten Container an oder öffne einen vorhandenen Tresor." else "Der Inhalt ist entschlüsselt und bereit zur Wiederherstellung.", color = Color(0xFFB8C7D6), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (openedContainer == null) {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("NEUEN CONTAINER ERSTELLEN", color = NfcBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        OutlinedTextField(containerName, { containerName = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Name des Tresors") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Eigenes Container-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VaultActionTile("▤", "Dateien", "${selectedSources.size} ausgewählt", Modifier.weight(1f)) { sourcePicker.launch(arrayOf("*/*")) }
                            VaultActionTile("▣", "Speicherort", if (destinationTree == null) "Noch offen" else "Gespeichert", Modifier.weight(1f)) { folderPicker.launch(null) }
                        }
                        Button({ createContainer() }, enabled = !busy && selectedSources.isNotEmpty() && destinationTree != null && password.length >= 8, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                            Text("＋  VERSCHLÜSSELTEN TRESOR ERSTELLEN", fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("MEINE TRESORE", color = NfcBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, modifier = Modifier.weight(1f))
                            TextButton({ refreshContainerList() }, enabled = !busy && destinationTree != null) { Text("Aktualisieren") }
                        }
                        if (savedContainers.isEmpty()) {
                            Surface(color = NfcPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("▣", color = NfcBlue, fontSize = 28.sp)
                                    Text(if (destinationTree == null) "Speicherort auswählen" else "Noch keine Tresore vorhanden", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text("Deine .NFC-Container erscheinen hier.", color = Color(0xFF9EADBC), fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(savedContainers, key = { it.uri.toString() }) { item ->
                                    Surface(color = NfcPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().clickable(enabled = !busy && password.length >= 8) { requestContainerBiometric(item.uri) }, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF203D56))) {
                                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("▣", color = NfcBlue, fontSize = 25.sp); Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                                Text("${item.size} Byte · antippen zum Entsperren", color = Color(0xFF9EADBC), fontSize = 11.sp)
                                            }
                                            Text("›", color = NfcBlue, fontSize = 25.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("INHALT DES TRESORS", color = NfcBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Surface(color = NfcPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text("${openedEntries.size} Einträge", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("Dateien und Ordner im geöffneten Container", color = Color(0xFF9EADBC), fontSize = 12.sp)
                            }
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(openedEntries) { entry ->
                                Surface(color = NfcPanel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (entry.directory) "📁" else "📄", fontSize = 20.sp); Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.path, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (!entry.directory) Text("${entry.size} Byte", color = Color(0xFF9EADBC), fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                        Button({ extractContainer() }, enabled = !busy && destinationTree != null, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(15.dp)) { Text("↓  ALLE DATEIEN WIEDERHERSTELLEN", fontWeight = FontWeight.Bold) }
                        OutlinedButton({ closeOpenedContainer() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(15.dp)) { Text("Tresor schließen / aushängen") }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = NfcBlue, trackColor = NfcPanel)
                Text(status, color = Color(0xFF9FB2C4), style = MaterialTheme.typography.bodySmall)
                TextButton({ finish() }, modifier = Modifier.align(Alignment.End)) { Text("Schließen") }
            }
        }
        if (showBiometricOffer) {
            AlertDialog(
                onDismissRequest = { showBiometricOffer = false; pendingBiometricContainer = null },
                title = { Text("Fingerabdruck für diesen Container?") },
                text = { Text("Möchtest du diesen Container künftig zusätzlich mit deinem Fingerabdruck schützen? Das Container-Passwort bleibt weiterhin erforderlich.") },
                confirmButton = { TextButton(onClick = { val target = pendingBiometricContainer; showBiometricOffer = false; if (target != null) enrollContainerBiometric(target) }) { Text("Ja, aktivieren") } },
                dismissButton = { TextButton(onClick = { showBiometricOffer = false; pendingBiometricContainer = null }) { Text("Vorerst nicht") } },
                containerColor = NfcPanel, titleContentColor = Color.White, textContentColor = Color.White
            )
        }
    }

    @Composable
    private fun VaultActionTile(icon: String, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Surface(modifier.height(94.dp).clickable(onClick = onClick), color = Color(0xFF101F30), shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1A4B70))) {
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.Center) {
                Text(icon, color = NfcBlue, fontSize = 22.sp)
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(subtitle, color = Color(0xFF9EADBC), fontSize = 10.sp)
            }
        }
    }

    private fun biometricPrompt(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            onFailure("Auf diesem Gerät ist kein starker Fingerabdruck verfügbar.")
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onFailure(errString.toString()) }
                override fun onAuthenticationFailed() { status = "Fingerabdruck nicht erkannt. Bitte erneut versuchen." }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Abbrechen")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }

    private fun containerBiometricIds(): MutableSet<String> =
        getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE)
            .getStringSet("enabled_containers", emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun enrollContainerBiometric(uri: Uri) {
        biometricPrompt(
            "NEBULA – Container schützen",
            "Fingerabdruck bestätigen, um den Schutz für diesen Container zu aktivieren",
            onSuccess = {
                val ids = containerBiometricIds()
                ids.add(uri.toString())
                getSharedPreferences("nebula_nfc_biometrics", MODE_PRIVATE).edit()
                    .putStringSet("enabled_containers", ids).apply()
                pendingBiometricContainer = null
                status = "Fingerabdruckschutz für diesen Container aktiviert."
            },
            onFailure = { message ->
                pendingBiometricContainer = null
                status = "Fingerabdruckschutz nicht aktiviert: $message"
            }
        )
    }

    private fun requestContainerBiometric(uri: Uri) {
        if (uri.toString() !in containerBiometricIds()) {
            openContainer(uri)
            return
        }
        biometricPrompt(
            "NEBULA – Container entsperren",
            "Zweite Sicherheitsstufe: Fingerabdruck bestätigen",
            onSuccess = { openContainer(uri) },
            onFailure = { message -> status = "Container bleibt gesperrt: $message" }
        )
    }

    private fun createContainer() {
        val target = destinationTree ?: return
        val secret = password.toCharArray()
        val sources = selectedSources.toList()
        val name = containerName.trim().let { if (it.endsWith(".NFC", true)) it else "$it.NFC" }
        busy = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    require(secret.size >= 8) { "Das Passwort muss mindestens 8 Zeichen haben." }
                    require(name.matches(Regex("[A-Za-z0-9._ -]{1,96}\\.NFC", RegexOption.IGNORE_CASE))) { "Bitte einen einfachen Dateinamen ohne Sonderzeichen verwenden." }
                    val entries = sources.map { uri ->
                        val display = displayName(uri).replace('/', '_').replace('\\', '_')
                        require(display.isNotBlank()) { "Eine ausgewählte Datei hat keinen gültigen Namen." }
                        NfcContainer.SourceEntry(display, false, querySize(uri)) { contentResolver.openInputStream(uri) ?: error("Quelldatei kann nicht gelesen werden.") }
                    }
                    require(entries.map { it.path.lowercase() }.distinct().size == entries.size) { "Mehrere ausgewählte Dateien haben denselben Namen." }
                    val temp = File(cacheDir, "nfc-create-${System.nanoTime()}.tmp")
                    try {
                        NfcContainerFileStore.createOrReplace(temp.toPath(), secret, entries)
                        val sourceFingerprint = containerFingerprint(temp)
                        val saved = NfcSafContainerStore.createOrReplace(contentResolver, treeDocumentUri(target), null, name, temp.toPath(), secret, cacheDir.toPath())
                        NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_CREATE", "Container gespeichert: name=$name; bytes=${temp.length()}; $sourceFingerprint")
                        saved
                    } finally { temp.delete() }
                }
                status = "Container erfolgreich erstellt: ${displayName(result)}"
                selectedSources = emptyList()
                pendingBiometricContainer = result
                showBiometricOffer = BiometricManager.from(this@VaultAccessActivity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
                withContext(Dispatchers.Main) { refreshContainerList() }
            } catch (failure: Throwable) {
                status = "Erstellung fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    private fun closeOpenedContainer() {
        openedContainer?.delete()
        openedContainer = null
        openedEntries = emptyList()
        password = ""
        status = "Tresor geschlossen. Der entschlüsselte Schlüssel und die temporäre Datei wurden freigegeben."
    }

    private fun restoreRememberedContainers() {
        val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
        val remembered = prefs.getStringSet("remembered_containers", emptySet()).orEmpty()
        val permissions = contentResolver.persistedUriPermissions.filter { it.isReadPermission }.associateBy { it.uri.toString() }
        val rows = remembered.mapNotNull { raw ->
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return@mapNotNull null
            if (permissions[raw] == null) return@mapNotNull null
            runCatching {
                val name = displayName(uri)
                val size = querySize(uri)
                ContainerRow(uri, name, size)
            }.getOrNull()
        }.distinctBy { it.uri.toString() }.sortedBy { it.name.lowercase() }
        savedContainers = rows
    }

    private fun restoreStorageFolder() {
        val prefs = getSharedPreferences("nebula_nfc", MODE_PRIVATE)
        val saved = prefs.getString("storage_tree_uri", null) ?: return
        val uri = runCatching { Uri.parse(saved) }.getOrNull() ?: return
        val permission = contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri && it.isReadPermission && it.isWritePermission }
        if (permission != null) {
            destinationTree = uri
            refreshContainerList()
        } else {
            prefs.edit().remove("storage_tree_uri").apply()
            status = "Die Android-Ordnerfreigabe ist nicht mehr gültig. Bitte Speicherordner einmal neu auswählen."
        }
    }

    private fun refreshContainerList() {
        val tree = destinationTree ?: run { savedContainers = emptyList(); return }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching {
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val rows = mutableListOf<ContainerRow>()
                contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameCol) ?: continue
                        if (!name.endsWith(".NFC", true)) continue
                        val id = cursor.getString(idCol) ?: continue
                        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        rows += ContainerRow(doc, name, if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L)
                    }
                }
                rows.sortedBy { it.name.lowercase() }
            } }
            result.onSuccess { savedContainers = it }.onFailure { status = "Containerliste kann nicht gelesen werden: ${it.message}" }
        }
    }

    private fun openContainer(uri: Uri) {
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val temp = File(cacheDir, "nfc-open-${System.nanoTime()}.tmp")
                    val selectedName = displayName(uri)
                    contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } } ?: error("Container kann nicht gelesen werden.")
                    val fingerprint = containerFingerprint(temp)
                    NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Datei in Cache kopiert: name=$selectedName; bytes=${temp.length()}; $fingerprint")
                    try {
                        FileChannel.open(temp.toPath(), StandardOpenOption.READ).use { channel ->
                            NfcContainer.open(channel, secret).use { reader ->
                                NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Manifest authentifiziert: name=$selectedName; entries=${reader.entries.size}")
                                reader.entries.map { EntryRow(it.path, it.directory, it.size) }
                            }
                        }
                    } catch (failure: Throwable) {
                        NebulaDiagnosticLogger.write(this@VaultAccessActivity, "VAULT_NFC_OPEN", "Container-Authentifizierung fehlgeschlagen: name=$selectedName; $fingerprint", "ERROR", failure)
                        temp.delete()
                        throw failure
                    }
                    temp
                }
                openedContainer?.delete()
                openedContainer = result
                openedEntries = withContext(Dispatchers.IO) {
                    FileChannel.open(result.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader -> reader.entries.map { EntryRow(it.path, it.directory, it.size) } }
                    }
                }
                status = "Container geöffnet und Inhaltsverzeichnis authentifiziert."
            } catch (failure: Throwable) {
                status = "Öffnen fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    private fun extractContainer() {
        val source = openedContainer ?: return
        val target = destinationTree ?: return
        val secret = password.toCharArray()
        busy = true
        lifecycleScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    var extracted = 0
                    FileChannel.open(source.toPath(), StandardOpenOption.READ).use { channel ->
                        NfcContainer.open(channel, secret).use { reader ->
                            reader.entries.filterNot { it.directory }.forEach { entry ->
                                val segments = entry.path.split('/')
                                require(segments.size == 1) { "Unterordner werden im nächsten Ausbauschritt unterstützt. Bitte zunächst Dateien ohne Unterordner testen." }
                                val document = DocumentsContract.createDocument(contentResolver, treeDocumentUri(target), "application/octet-stream", segments.last())
                                    ?: error("Zieldatei konnte nicht angelegt werden: ${entry.path}")
                                try {
                                    contentResolver.openOutputStream(document, "w")?.use { output -> reader.extract(entry.path, output) }
                                        ?: error("Zieldatei kann nicht beschrieben werden.")
                                    extracted++
                                } catch (failure: Throwable) {
                                    runCatching { DocumentsContract.deleteDocument(contentResolver, document) }
                                    throw failure
                                }
                            }
                        }
                    }
                    extracted
                }
                status = "$count Datei(en) erfolgreich wiederhergestellt."
            } catch (failure: Throwable) {
                status = "Wiederherstellung fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
        }
    }

    /**
     * Fingerprint only the immutable header and encrypted manifest, not file contents.
     * This lets diagnostics compare the cryptographic input before and after SAF storage
     * without recording passwords, keys, plaintext, or reading multi-gigabyte payloads.
     */
    private fun containerFingerprint(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                require(input.length() >= 88L) { "Container ist zu kurz für Header und Footer." }
                val header = ByteArray(56).also(input::readFully)
                input.seek(input.length() - 32L)
                val footer = ByteArray(32).also(input::readFully)
                val footerBuffer = ByteBuffer.wrap(footer).order(ByteOrder.BIG_ENDIAN)
                footerBuffer.position(8)
                val manifestOffset = footerBuffer.long
                val manifestLength = footerBuffer.long
                val declaredLength = footerBuffer.long
                require(declaredLength == input.length() && manifestLength in 1L..(32L * 1024L * 1024L))
                require(manifestOffset >= 56L && manifestOffset + manifestLength == input.length() - 32L)
                val manifest = ByteArray(manifestLength.toInt())
                input.seek(manifestOffset)
                input.readFully(manifest)
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update(header)
                digest.update(manifest)
                val shortHash = digest.digest().take(8).joinToString("") { "%02x".format(it) }
                "bytes=${input.length()}; headerManifestSha256=$shortHash"
            }
        }.getOrElse { "fingerprint=unavailable(${it.javaClass.simpleName})" }
    }

    private fun treeDocumentUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(
        treeUri, DocumentsContract.getTreeDocumentId(treeUri)
    )

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0) ?: "Datei"
        }
        return uri.lastPathSegment?.substringAfterLast(':') ?: "Datei"
    }

    private fun querySize(uri: Uri): Long {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0)
        }
        throw IllegalArgumentException("Dateigröße der Quelldatei ist nicht verfügbar.")
    }

    override fun onDestroy() {
        openedContainer?.delete()
        super.onDestroy()
    }
}
