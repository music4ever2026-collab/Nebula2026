package de.firetvstick2k2.nebulastream.vault

import android.net.Uri
import android.content.Intent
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
import java.nio.ByteBuffer

/**
 * Debug-only disposable SAF test screen.
 * Every test document is newly created by ACTION_CREATE_DOCUMENT.
 * Existing files and actual Vault data are never opened or modified.
 */
class VaultStorageTestActivity : ComponentActivity() {
    private var selectedUri by mutableStateOf<Uri?>(null)
    private var running by mutableStateOf(false)
    private var report by mutableStateOf(
        "Wähle einen Test. Jeder Lauf erstellt eine neue Wegwerfdatei. Vorhandene Dateien werden nicht geöffnet oder verändert. " +
            "Löschen betrifft ausschließlich die zuletzt hier ausgewählte Testdatei."
    )

    private val createCapabilityDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri == null) report = "Abgebrochen. Es wurde keine Testdatei ausgewählt."
            else {
                selectedUri = uri
                runCapabilityTest(uri)
            }
        }

    private val createRecoveryDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri == null) report = "Abgebrochen. Es wurde keine Recovery-Testdatei ausgewählt."
            else {
                selectedUri = uri
                runRecoveryTest(uri)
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
                            "Der Capability-Test prüft grundlegendes Schreiben, Positionsschreiben, force(true), " +
                                "erneutes Öffnen und Bytevergleich auf einer neu angelegten Datei."
                        )
                        Button(
                            onClick = { startActivity(Intent(this@VaultStorageTestActivity, VaultOverviewPreviewActivity::class.java)) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("NEBULA Vault-Oberfläche ansehen") }

                        Button(
                            onClick = { createCapabilityDocument.launch("nebula-vault-saf-test.bin") },
                            enabled = !running,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Neuen SAF-Speichertest starten") }

                        Text(
                            "Crash-Recovery-Probe: sieben kontrollierte Fehlerfälle mit Commit-Slots und Manifest. " +
                                "Dafür wird eine neue Datei mit der Endung .nfault-test angelegt. " +
                                "Der Test setzt diese Wegwerfdatei zwischen den Szenarien zurück."
                        )
                        Button(
                            onClick = { createRecoveryDocument.launch("nebula-vault-recovery-test.nfault-test") },
                            enabled = !running,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Crash-Recovery-Dummy starten") }

                        Button(
                            onClick = { deleteTestDocument() },
                            enabled = !running && selectedUri != null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Ausgewählte Testdatei löschen") }

                        Text("Ergebnis", fontWeight = FontWeight.SemiBold)
                        Text(report, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    private fun runCapabilityTest(uri: Uri) {
        running = true
        report = "SAF-Speichertest läuft …"
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { inspectProvider(uri) } }
            report = result.fold(
                onSuccess = { it },
                onFailure = { failure ->
                    "TEST NICHT BESTANDEN\nProvideroperation fehlgeschlagen: " +
                        "${failure.javaClass.simpleName}: ${failure.message ?: "keine Details"}\n" +
                        "Die ausgewählte Testdatei bleibt zum gezielten Löschen ausgewählt."
                }
            )
            running = false
        }
    }

    private fun runRecoveryTest(uri: Uri) {
        running = true
        report = "Crash-Recovery-Dummy arbeitet … Die Wegwerfdatei wird ausschließlich für diesen Test verwendet."
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { VaultSafRecoveryProbe.run(contentResolver, uri) }
            report = buildString {
                appendLine(if (result.passed) "CRASH-RECOVERY-PROBE BESTANDEN" else "CRASH-RECOVERY-PROBE NICHT BESTANDEN")
                appendLine("Datei: ${queryDisplayName(uri) ?: uri.lastPathSegment ?: "unbekannt"}")
                appendLine()
                append(result.report)
                appendLine()
                appendLine()
                append("Die Wegwerfdatei bleibt ausgewählt. Bitte nach Sichtung über „Ausgewählte Testdatei löschen“ entfernen.")
            }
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
            java.io.FileOutputStream(descriptor.fileDescriptor).use { stream ->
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
            java.io.FileInputStream(descriptor.fileDescriptor).use { stream ->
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
            appendLine("Einschränkung: force(true) beweist keine atomaren Commits oder physische Dauerhaftigkeit bei Stromausfall.")
            append("Andere Testdateien bleiben unangetastet.")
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
        running = true
        lifecycleScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching { DocumentsContract.deleteDocument(contentResolver, uri) }.getOrDefault(false)
            }
            if (deleted) {
                selectedUri = null
                report = "Ausgewählte Testdatei wurde gelöscht. Andere Testdateien bleiben unverändert."
            } else {
                report += "\n\nDer Provider hat das Löschen nicht bestätigt. Bitte entferne die Wegwerfdatei manuell im Dateimanager."
            }
            running = false
        }
    }

    private companion object {
        const val TEST_BYTES = 64 * 1024
    }
}
