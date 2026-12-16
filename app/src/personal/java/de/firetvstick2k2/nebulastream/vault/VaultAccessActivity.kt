package de.firetvstick2k2.nebulastream.vault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.database.Cursor
import android.provider.OpenableColumns
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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

    private data class EntryRow(val path: String, val directory: Boolean, val size: Long)

    private val sourcePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        selectedSources = it
        if (it.isNotEmpty()) status = "${it.size} Quelldatei(en) ausgewählt."
    }
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            destinationTree = uri
            status = "Lokaler Zielordner ausgewählt."
        }
    }
    private val containerPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openContainer(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = NfcBlue, background = NfcBlack, surface = NfcPanel, onBackground = Color.White, onSurface = Color.White)) {
                Screen()
            }
        }
    }

    @Composable
    private fun Screen() {
        Surface(Modifier.fillMaxSize(), color = NfcBlack) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("NEBULA", color = NfcBlue, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                Text("Privater Container", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Eigenständiges .NFC-Format · verschlüsselt · nur lokaler Gerätespeicher", color = Color(0xFFB8C7D6), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Container-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(value = containerName, onValueChange = { containerName = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Name der NFC-Datei") }, singleLine = true)
                Button(onClick = { sourcePicker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Dateien auswählen (${selectedSources.size})") }
                Button(onClick = { folderPicker.launch(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (destinationTree == null) "Lokalen Zielordner wählen" else "Zielordner ändern") }
                Button(onClick = { createContainer() }, enabled = !busy && selectedSources.isNotEmpty() && destinationTree != null && password.length >= 8, modifier = Modifier.fillMaxWidth()) { Text("NFC-Container erstellen") }
                OutlinedButton(onClick = { containerPicker.launch(arrayOf("*/*")) }, enabled = !busy && password.length >= 8, modifier = Modifier.fillMaxWidth()) { Text("Vorhandenen NFC-Container öffnen") }
                if (openedEntries.isNotEmpty()) {
                    Divider(color = Color(0xFF26384A))
                    Text("Inhalt des geöffneten Containers", color = NfcBlue, fontWeight = FontWeight.Bold)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(openedEntries) { entry ->
                            Text((if (entry.directory) "📁 " else "📄 ") + entry.path + if (entry.directory) "" else "  ·  ${entry.size} Byte", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Button(onClick = { extractContainer() }, enabled = !busy && destinationTree != null, modifier = Modifier.fillMaxWidth()) { Text("Alle Dateien in Zielordner entpacken") }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(status, color = Color(0xFFB8C7D6), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { finish() }, modifier = Modifier.align(Alignment.End)) { Text("Schließen") }
            }
        }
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
            } catch (failure: Throwable) {
                status = "Erstellung fehlgeschlagen: ${failure.message ?: failure.javaClass.simpleName}"
            } finally { secret.fill('\u0000'); busy = false }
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
