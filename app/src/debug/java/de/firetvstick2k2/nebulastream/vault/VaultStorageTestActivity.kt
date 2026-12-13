package de.firetvstick2k2.nebulastream.vault

import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer

/**
 * Disposable SAF capability probe. It only operates on a new document created
 * by the user through ACTION_CREATE_DOCUMENT; it never opens an existing file.
 * No Vault data, credentials, or plaintext user files are accessed.
 */
class VaultStorageTestActivity : ComponentActivity() {
    private var selectedUri by mutableStateOf<Uri?>(null)
    private var running by mutableStateOf(false)
    private var report by mutableStateOf(
        "Der Test erstellt eine neue Wegwerfdatei am von dir gewählten Speicherort. " +
            "Eine vorhandene Datei wird nicht geöffnet oder verändert. Löschen betrifft nur die zuletzt hier ausgewählte Testdatei."
    )

    private val createTestDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri == null) {
                report = "Abgebrochen. Es wurde keine Testdatei ausgewählt."
            } else {
                selectedUri = uri
                runCapabilityTest(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            "NEBULA Vault – Speichertest",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Prüft den ausgewählten Android-Speicheranbieter mit einer neu angelegten Testdatei: " +
                                "Schreibmodus, Positionsschreiben, force(true), erneutes Öffnen und Bytevergleich."
                        )
                        Text(
                            "Wichtig: Das ist ein technischer Funktionstest, kein Beweis für atomare oder " +
                                "stromausfallsichere Speicherung des Providers. Es werden keine Vault-Daten verwendet."
                        )
                        Button(
                            onClick = {
                                createTestDocument.launch("nebula-vault-saf-test.bin")
                            },
                            enabled = !running,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (running) "Test läuft …" else "Neue Testdatei auswählen und prüfen")
                        }
                        Button(
                            onClick = { deleteTestDocument() },
                            enabled = !running && selectedUri != null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Ausgewählte Testdatei löschen")
                        }
                        Text("Ergebnis", fontWeight = FontWeight.SemiBold)
                        Text(report, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    private fun runCapabilityTest(uri: Uri) {
        running = true
        report = "Testdatei angelegt. Prüfe Schreib-/Seek-/Sync-Verhalten …"
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { inspectProvider(uri) }
            }
            report = result.fold(
                onSuccess = { it },
                onFailure = { failure ->
                    "TEST NICHT BESTANDEN\n" +
                        "Der Provider unterstützt mindestens eine benötigte Operation nicht oder hat einen Fehler gemeldet.\n" +
                        "Fehler: ${failure.javaClass.simpleName}: ${failure.message ?: "keine Details"}\n" +
                        "Die ausgewählte Testdatei bleibt ausgewählt und kann über „Ausgewählte Testdatei löschen“ entfernt werden."
                }
            )
            running = false
        }
    }

    private fun inspectProvider(uri: Uri): String {
        val expected = ByteArray(TEST_BYTES) { index -> ((index * 31 + 7) and 0xff).toByte() }
        val marker = "NEBULA-SEEK-CHECK".toByteArray(Charsets.US_ASCII)
        val markerOffset = TEST_BYTES / 2L + 113L
        marker.copyInto(expected, markerOffset.toInt())

        val writeDescriptor = contentResolver.openFileDescriptor(uri, "rw")
            ?: error("Provider lieferte keinen Schreib-Dateideskriptor.")
        writeDescriptor.use { descriptor ->
            FileOutputStream(descriptor.fileDescriptor).use { stream ->
                val channel = stream.channel
                writeFully(channel, ByteBuffer.wrap(ByteArray(TEST_BYTES) { index ->
                    ((index * 31 + 7) and 0xff).toByte()
                }))
                channel.position(markerOffset)
                writeFully(channel, ByteBuffer.wrap(marker))
                channel.force(true)
            }
        }

        val actual = ByteArray(TEST_BYTES)
        val readDescriptor = contentResolver.openFileDescriptor(uri, "r")
            ?: error("Provider konnte die Testdatei nach dem Schließen nicht erneut öffnen.")
        readDescriptor.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { stream ->
                val channel = stream.channel
                channel.position(0L)
                val buffer = ByteBuffer.wrap(actual)
                while (buffer.hasRemaining()) {
                    val count = channel.read(buffer)
                    if (count < 0) error("Unerwartetes Dateiende beim erneuten Lesen.")
                    if (count == 0) continue
                }
            }
        }

        if (!actual.contentEquals(expected)) {
            val mismatch = actual.indices.firstOrNull { actual[it] != expected[it] }
            error("Bytevergleich fehlgeschlagen (erste Abweichung bei Offset ${mismatch ?: -1}).")
        }

        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "unbekannt"
        return buildString {
            appendLine("TEST BESTANDEN – grundlegende SAF-Fähigkeiten nachgewiesen")
            appendLine("Datei: $displayName")
            appendLine("• Schreibzugriff mit Modus rw: erfolgreich")
            appendLine("• Positionswechsel und Überschreiben in der Dateimitte: erfolgreich")
            appendLine("• FileChannel.force(true): vom Deskriptor akzeptiert")
            appendLine("• Schließen und erneutes Öffnen: erfolgreich")
            appendLine("• Byte-für-Byte-Prüfung über $TEST_BYTES Bytes: erfolgreich")
            appendLine()
            appendLine("Einschränkung: force(true) bestätigt nur, dass der Aufruf nicht fehlschlug. " +
                "Android/SAF garantiert damit nicht für jeden Provider atomare Commits oder physische " +
                "Dauerhaftigkeit bei Stromausfall. Crash-Recovery muss separat geprüft werden.")
            appendLine()
            append("Bitte danach „Ausgewählte Testdatei löschen“ verwenden. Andere Testdateien bleiben unberührt.")
        }
    }

    private fun writeFully(channel: java.nio.channels.FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            val count = channel.write(buffer)
            if (count <= 0) error("Provider nahm beim Schreiben keine weiteren Daten an.")
        }
    }

    private fun queryDisplayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        }

    private fun deleteTestDocument() {
        val uri = selectedUri ?: return
        lifecycleScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }.getOrDefault(false)
            }
            if (deleted) {
                selectedUri = null
                report = "Ausgewählte Testdatei wurde gelöscht. Andere Testdateien bleiben unverändert."
            } else {
                report += "\n\nDer Provider hat das Löschen nicht bestätigt. Bitte entferne die Wegwerfdatei bei Bedarf manuell im Dateimanager."
            }
        }
    }

    private companion object {
        const val TEST_BYTES = 64 * 1024
    }
}
