package de.firetvstick2k2.nebulastream.vault

import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom

/**
 * Opt-in device benchmark only. It is skipped in ordinary CI runs.
 *
 * Results are measurements, not security recommendations. Do not copy these
 * candidate settings into production without broader device and threat-model review.
 */
@RunWith(AndroidJUnit4::class)
class VaultArgon2BenchmarkTest {

    @Test
    fun measureBoundedArgon2idCandidatesWhenExplicitlyEnabled() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(
            "Opt-in only: pass -e vaultArgon2Benchmark true to run this benchmark",
            arguments.getString("vaultArgon2Benchmark") == "true"
        )

        val password = "NEBULA-Vault-benchmark-only".toCharArray()
        val random = SecureRandom()
        val scenarios = listOf(
            Candidate(memoryKiB = 16 * 1024, iterations = 2),
            Candidate(memoryKiB = 32 * 1024, iterations = 2),
            Candidate(memoryKiB = 64 * 1024, iterations = 2),
            Candidate(memoryKiB = 32 * 1024, iterations = 3)
        )

        try {
            Log.i(TAG, "START api=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER}/${Build.MODEL} " +
                "abis=${Build.SUPPORTED_ABIS.joinToString()} processors=${Runtime.getRuntime().availableProcessors()}")

            scenarios.forEach { candidate ->
                val warmupSalt = ByteArray(SALT_BYTES).also(random::nextBytes)
                val warmup = derive(password, warmupSalt, candidate)
                warmup.fill(0)
                warmupSalt.fill(0)

                val timingsMs = ArrayList<Long>(SAMPLES)
                repeat(SAMPLES) {
                    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
                    val started = SystemClock.elapsedRealtimeNanos()
                    val derived = derive(password, salt, candidate)
                    val elapsed = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000L
                    derived.fill(0)
                    salt.fill(0)
                    timingsMs += elapsed
                }

                val sorted = timingsMs.sorted()
                val median = sorted[sorted.size / 2]
                Log.i(
                    TAG,
                    "RESULT memoryKiB=${candidate.memoryKiB} iterations=${candidate.iterations} " +
                        "parallelism=${candidate.parallelism} samples=$SAMPLES medianMs=$median minMs=${sorted.first()} maxMs=${sorted.last()}"
                )
            }
        } finally {
            password.fill('\u0000')
        }
    }

    private fun derive(password: CharArray, salt: ByteArray, candidate: Candidate): ByteArray {
        // Explicit bounds prevent accidental memory-heavy or unbounded benchmark inputs.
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
