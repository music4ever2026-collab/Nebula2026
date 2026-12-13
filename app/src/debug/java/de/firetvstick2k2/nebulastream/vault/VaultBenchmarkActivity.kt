package de.firetvstick2k2.nebulastream.vault

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.SecureRandom

/**
 * Temporary, debug-build-only device benchmark.
 * No passwords, keys, or derived material are persisted or logged.
 * Measurements are candidates only, never production KDF recommendations.
 */
class VaultBenchmarkActivity : ComponentActivity() {
    private var running by mutableStateOf(false)
    private var progress by mutableFloatStateOf(0f)
    private var status by mutableStateOf("Bereit")
    private var report by mutableStateOf("Noch keine Messung vorhanden.")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("NEBULA Vault-Test", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Argon2id-Leistungsmessung direkt auf diesem Android-Gerät.")
                        Text(
                            "Der Test speichert keine Dateien und legt keinen Tresor an. Er verwendet nur ein festes Testkennwort, zufällige Test-Salts und verwirft alle abgeleiteten Testwerte anschließend.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Bitte starte den Test möglichst bei kühlem Gerät und ausreichendem Akkustand. Während der Messung NEBULA nicht schließen. Die Messung kann das Gerät kurzzeitig erwärmen.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { startBenchmark() },
                            enabled = !running,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (running) "Messung läuft …" else "Benchmark starten")
                        }
                        if (running) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(status, fontWeight = FontWeight.SemiBold)
                        Text(report, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("NEBULA Vault Benchmark", report))
                                status = "Messwerte in die Zwischenablage kopiert."
                            },
                            enabled = !running && report.contains("RESULT"),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Messwerte kopieren")
                        }
                    }
                }
            }
        }
    }

    private fun startBenchmark() {
        if (running) return
        running = true
        progress = 0f
        status = "Gerät wird vorbereitet …"
        report = ""
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.Default) { runMeasurements() }
                report = result
                status = "Messung abgeschlossen."
            } catch (failure: OutOfMemoryError) {
                status = "Abbruch: Für einen Messlauf war nicht genügend freier Arbeitsspeicher verfügbar. Bitte Gerät neu starten und später erneut versuchen."
                report = "Gerät: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                Log.w(TAG, "Benchmark stopped because the device ran out of memory.")
            } catch (failure: Exception) {
                status = "Messung fehlgeschlagen: ${failure.javaClass.simpleName}"
                report = failure.message ?: "Keine weiteren Fehlerdetails verfügbar."
                Log.e(TAG, "Benchmark failed.", failure)
            } finally {
                running = false
                progress = 1f
            }
        }
    }

    private fun runMeasurements(): String {
        val password = "NEBULA-Vault-benchmark-only".toCharArray()
        val random = SecureRandom()
        val candidates = listOf(
            Candidate(16 * 1024, 2),
            Candidate(32 * 1024, 2),
            Candidate(64 * 1024, 2),
            Candidate(32 * 1024, 3),
            Candidate(64 * 1024, 3, 4)
        )
        val lines = mutableListOf(
            "NEBULA Vault – Argon2id-Gerätebenchmark",
            "Gerät: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "ABIs: ${Build.SUPPORTED_ABIS.joinToString()}",
            "Prozessoren: ${Runtime.getRuntime().availableProcessors()}",
            "Hinweis: Messkandidaten, keine Produktionsparameter.",
            ""
        )
        Log.i(TAG, "START api=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER}/${Build.MODEL}")
        try {
            candidates.forEachIndexed { index, candidate ->
                val warmupSalt = ByteArray(SALT_BYTES).also(random::nextBytes)
                val warmup = derive(password, warmupSalt, candidate)
                warmup.fill(0)
                warmupSalt.fill(0)

                val timings = ArrayList<Long>(SAMPLES)
                repeat(SAMPLES) {
                    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
                    val started = SystemClock.elapsedRealtimeNanos()
                    val derived = derive(password, salt, candidate)
                    val elapsed = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000L
                    derived.fill(0)
                    salt.fill(0)
                    timings += elapsed
                }
                val sorted = timings.sorted()
                val median = sorted[sorted.size / 2]
                val line = "RESULT memoryMiB=${candidate.memoryKiB / 1024} iterations=${candidate.iterations} parallelism=${candidate.parallelism} samples=$SAMPLES medianMs=$median minMs=${sorted.first()} maxMs=${sorted.last()}"
                lines += line
                Log.i(TAG, line)
                val nextProgress = (index + 1).toFloat() / candidates.size.toFloat()
                runOnUiThread { progress = nextProgress }
            }
        } finally {
            password.fill('\u0000')
        }
        return lines.joinToString("\n")
    }

    private fun derive(password: CharArray, salt: ByteArray, candidate: Candidate): ByteArray {
        require(candidate.memoryKiB in MIN_MEMORY_KIB..MAX_MEMORY_KIB)
        require(candidate.iterations in MIN_ITERATIONS..MAX_ITERATIONS)
        require(candidate.parallelism in MIN_PARALLELISM..MAX_PARALLELISM)
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(candidate.iterations)
            .withMemoryAsKB(candidate.memoryKiB)
            .withParallelism(candidate.parallelism)
            .withSalt(salt.copyOf())
        val parameters = builder.build()
        return try {
            ByteArray(32).also { output ->
                Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, output)
            }
        } finally {
            parameters.clear()
            builder.clear()
        }
    }

    private data class Candidate(val memoryKiB: Int, val iterations: Int, val parallelism: Int = 1)

    private companion object {
        const val TAG = "NebulaVaultKdfBench"
        const val SALT_BYTES = 16
        const val SAMPLES = 3
        const val MIN_MEMORY_KIB = 16 * 1024
        const val MAX_MEMORY_KIB = 64 * 1024
        const val MIN_ITERATIONS = 1
        const val MAX_ITERATIONS = 3
        const val MIN_PARALLELISM = 1
        const val MAX_PARALLELISM = 4
    }
}
