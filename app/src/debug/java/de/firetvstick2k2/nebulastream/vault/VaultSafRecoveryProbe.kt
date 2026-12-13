package de.firetvstick2k2.nebulastream.vault

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Debug-only SAF recovery fault-injection probe.
 *
 * Uses only the freshly-created disposable URI supplied by the debug Activity.
 * Each scenario truncates that same disposable document with SAF mode "rwt".
 * It never searches for, opens, or deletes any other document.
 *
 * These are controlled incomplete-write simulations, not power-loss or
 * abrupt-process-death tests. SHA-256 is test corruption detection only.
 */
internal object VaultSafRecoveryProbe {
    data class Result(val report: String, val passed: Boolean)

    private const val SLOT_SIZE = 96
    private const val SLOT0 = 0L
    private const val SLOT1 = SLOT_SIZE.toLong()
    private const val DATA_START = (SLOT_SIZE * 2).toLong()
    private const val MAGIC = 0x4E465231 // NFR1
    private const val VERSION = 1

    fun run(resolver: ContentResolver, uri: Uri): Result {
        val lines = mutableListOf<String>()
        try {
            preflight(resolver, uri)
            lines += "Vorprüfung: SAF-Modus rwt (lesen/schreiben/trunkieren), force(true), Schließen und erneutes Öffnen: OK"

            val cases = listOf(
                Case("Nach Objektanhang", Fault.OBJECT_ONLY, 1),
                Case("Nach Manifestanhang", Fault.MANIFEST_ONLY, 1),
                Case("Partieller inaktiver Slot", Fault.PARTIAL_SLOT, 1),
                Case("Vollständiger Slot vor Rückleseprüfung", Fault.COMPLETE_SLOT, 2),
                Case("Beschädigter neuester Slot", Fault.CORRUPT_SLOT, 1),
                Case("Beschädigtes neuestes Manifest", Fault.CORRUPT_MANIFEST, 1),
                Case("Kein gültiger Slot", Fault.CORRUPT_BOTH, 0)
            )

            for (case in cases) {
                resetAndWriteBaseline(resolver, uri)
                inject(resolver, uri, case.fault)
                val recovered = reopenAndRecover(resolver, uri)
                val actual = recovered?.generation ?: 0
                val passed = actual == case.expectedGeneration
                lines += (if (passed) "BESTANDEN" else "FEHLER") +
                    " – ${case.name}: erwartet Generation ${case.expectedGeneration}, erkannt ${actual}" +
                    if (actual == 0) " (fail closed)" else ""
                if (!passed) {
                    return Result(lines.joinToString("\n") + "\n\nProbe abgebrochen: Recovery-Ergebnis weicht von der Erwartung ab.", false)
                }
            }

            lines += ""
            lines += "Alle sieben Recovery-Szenarien bestanden."
            lines += "Die Datei wurde ausschließlich über die vom Benutzer neu angelegte SAF-URI bearbeitet."
            lines += "Grenze: kontrollierte Fault-Injection mit anschließendem Schließen/Neuöffnen; kein echter Stromausfall und kein abrupt erzwungener Prozessabbruch."
            lines += "Die Prüfsummen dienen nur der Test-Korruptionserkennung. Keine AEAD, keine Verschlüsselung und keine Produktionsfreigabe."
            return Result(lines.joinToString("\n"), true)
        } catch (failure: Throwable) {
            lines += "ABBRUCH – Provideroperation nicht unterstützt oder fehlgeschlagen."
            lines += "${failure.javaClass.simpleName}: ${failure.message ?: "keine Details"}"
            lines += "Die Wegwerfdatei bleibt ausgewählt und kann über die Löschfunktion entfernt werden."
            return Result(lines.joinToString("\n"), false)
        }
    }

    private fun preflight(resolver: ContentResolver, uri: Uri) {
        write(resolver, uri, truncate = true) { channel ->
            writeAt(channel, 0, ByteBuffer.wrap(byteArrayOf(0x31, 0x32, 0x33, 0x34)))
            channel.force(true)
        }
        val bytes = readAll(resolver, uri)
        check(bytes.contentEquals(byteArrayOf(0x31, 0x32, 0x33, 0x34))) {
            "rwt-Vorprüfung: Bytevergleich nach erneutem Öffnen fehlgeschlagen."
        }
        write(resolver, uri, truncate = true) { channel ->
            check(channel.size() == 0L) { "Provider hat rwt nicht nachweislich trunciert." }
        }
    }

    private fun resetAndWriteBaseline(resolver: ContentResolver, uri: Uri) {
        write(resolver, uri, truncate = true) { channel ->
            val manifest = "manifest-generation-1".toByteArray(Charsets.UTF_8)
            val manifestOffset = DATA_START
            writeAt(channel, manifestOffset, ByteBuffer.wrap(manifest))
            writeAt(channel, SLOT0, ByteBuffer.wrap(encodeSlot(1, manifestOffset, manifest)))
            channel.force(true)
        }
        val baseline = reopenAndRecover(resolver, uri)
        check(baseline?.generation == 1) { "Baseline ließ sich nach frischem Öffnen nicht verifizieren." }
    }

    private fun inject(resolver: ContentResolver, uri: Uri, fault: Fault) {
        if (fault == Fault.OBJECT_ONLY) {
            write(resolver, uri, truncate = false) { channel ->
                writeAt(channel, channel.size(), ByteBuffer.wrap("object-generation-2".toByteArray()))
                channel.force(true)
            }
            return
        }

        write(resolver, uri, truncate = false) { channel ->
            val manifest = "manifest-generation-2".toByteArray(Charsets.UTF_8)
            val manifestOffset = maxOf(channel.size(), DATA_START + 256)
            writeAt(channel, manifestOffset, ByteBuffer.wrap(manifest))
            when (fault) {
                Fault.MANIFEST_ONLY -> Unit
                Fault.PARTIAL_SLOT -> {
                    val slot = encodeSlot(2, manifestOffset, manifest)
                    writeAt(channel, SLOT1, ByteBuffer.wrap(slot, 0, 20))
                }
                Fault.COMPLETE_SLOT -> writeAt(channel, SLOT1, ByteBuffer.wrap(encodeSlot(2, manifestOffset, manifest)))
                Fault.CORRUPT_SLOT -> {
                    val slot = encodeSlot(2, manifestOffset, manifest)
                    writeAt(channel, SLOT1, ByteBuffer.wrap(slot))
                    writeAt(channel, SLOT1 + SLOT_SIZE - 1, ByteBuffer.wrap(byteArrayOf((slot.last().toInt() xor 0x55).toByte())))
                }
                Fault.CORRUPT_MANIFEST -> {
                    writeAt(channel, SLOT1, ByteBuffer.wrap(encodeSlot(2, manifestOffset, manifest)))
                    writeAt(channel, manifestOffset, ByteBuffer.wrap(byteArrayOf((manifest[0].toInt() xor 0x01).toByte())))
                }
                Fault.CORRUPT_BOTH -> {
                    writeAt(channel, SLOT0 + SLOT_SIZE - 1, ByteBuffer.wrap(byteArrayOf(0x55)))
                    writeAt(channel, SLOT1, ByteBuffer.wrap(encodeSlot(2, manifestOffset, manifest)))
                    writeAt(channel, SLOT1 + SLOT_SIZE - 1, ByteBuffer.wrap(byteArrayOf(0x33)))
                }
                Fault.OBJECT_ONLY -> error("handled separately")
            }
            channel.force(true)
        }
    }

    private data class Recovered(val generation: Int)
    private data class Candidate(val generation: Int, val manifestOffset: Long, val manifestLength: Int, val digest: ByteArray)
    private enum class Fault { OBJECT_ONLY, MANIFEST_ONLY, PARTIAL_SLOT, COMPLETE_SLOT, CORRUPT_SLOT, CORRUPT_MANIFEST, CORRUPT_BOTH }
    private data class Case(val name: String, val fault: Fault, val expectedGeneration: Int)

    private fun reopenAndRecover(resolver: ContentResolver, uri: Uri): Recovered? {
        val bytes = readAll(resolver, uri)
        val candidates = listOf(SLOT0, SLOT1).mapNotNull { offset -> decodeSlot(bytes, offset) }
            .sortedByDescending { it.generation }
        for (candidate in candidates) {
            if (candidate.manifestOffset < DATA_START || candidate.manifestLength !in 1..4096) continue
            val start = candidate.manifestOffset.toInt()
            val end = start + candidate.manifestLength
            if (start < 0 || end > bytes.size) continue
            val manifest = bytes.copyOfRange(start, end)
            if (!MessageDigest.isEqual(sha256(manifest), candidate.digest)) continue
            val expected = "manifest-generation-${candidate.generation}".toByteArray(Charsets.UTF_8)
            if (!manifest.contentEquals(expected)) continue
            return Recovered(candidate.generation)
        }
        return null
    }

    private fun encodeSlot(generation: Int, manifestOffset: Long, manifest: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(SLOT_SIZE)
        buffer.putInt(MAGIC)
        buffer.putInt(VERSION)
        buffer.putInt(generation)
        buffer.putLong(manifestOffset)
        buffer.putInt(manifest.size)
        buffer.put(sha256(manifest))
        while (buffer.position() < SLOT_SIZE - 32) buffer.put(0)
        val body = buffer.array().copyOfRange(0, SLOT_SIZE - 32)
        buffer.put(sha256(body))
        return buffer.array()
    }

    private fun decodeSlot(file: ByteArray, offset: Long): Candidate? {
        if (offset + SLOT_SIZE > file.size) return null
        val slot = file.copyOfRange(offset.toInt(), offset.toInt() + SLOT_SIZE)
        val body = slot.copyOfRange(0, SLOT_SIZE - 32)
        if (!MessageDigest.isEqual(sha256(body), slot.copyOfRange(SLOT_SIZE - 32, SLOT_SIZE))) return null
        val buffer = ByteBuffer.wrap(slot)
        if (buffer.int != MAGIC || buffer.int != VERSION) return null
        val generation = buffer.int
        val manifestOffset = buffer.long
        val manifestLength = buffer.int
        val digest = ByteArray(32).also(buffer::get)
        if (generation <= 0) return null
        return Candidate(generation, manifestOffset, manifestLength, digest)
    }

    private fun write(resolver: ContentResolver, uri: Uri, truncate: Boolean, block: (FileChannel) -> Unit) {
        val mode = if (truncate) "rwt" else "rw"
        val descriptor = resolver.openFileDescriptor(uri, mode)
            ?: error("SAF konnte die neu angelegte Testdatei nicht im Modus $mode öffnen.")
        descriptor.use {
            FileOutputStream(it.fileDescriptor).use { stream ->
                block(stream.channel)
            }
        }
    }

    private fun readAll(resolver: ContentResolver, uri: Uri): ByteArray {
        val descriptor = resolver.openFileDescriptor(uri, "r")
            ?: error("SAF konnte die Testdatei nach dem Schließen nicht erneut öffnen.")
        descriptor.use {
            FileInputStream(it.fileDescriptor).use { stream -> return stream.readBytes() }
        }
    }

    private fun writeAt(channel: FileChannel, position: Long, buffer: ByteBuffer) {
        channel.position(position)
        while (buffer.hasRemaining()) {
            val written = channel.write(buffer)
            check(written > 0) { "Provider nahm beim Positionsschreiben keine Daten an." }
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
}
