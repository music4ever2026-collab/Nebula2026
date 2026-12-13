package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Test-only crash-recovery model for the proposed append-only/two-slot protocol.
 *
 * This deliberately uses SHA-256 checksums, not authentication or encryption.
 * It validates write ordering and fallback behavior only; it is NOT production
 * Vault code and does not prove SAF-provider or power-loss durability.
 */
class VaultCrashRecoverySpikeTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun interruptionAfterObjectAppendKeepsPreviousCommit() {
        val store = TestStore(temporaryFolder.newFile("object-interrupt.nfault-test"))
        store.commit("state-1", "object-1")
        store.commit("state-2", "object-2")

        assertThrows(SimulatedCrash::class.java) {
            store.commit("state-3", "object-3", StopPoint.AFTER_OBJECT_APPEND)
        }

        assertEquals("state-2", store.recover())
    }

    @Test
    fun interruptionAfterManifestAppendKeepsPreviousCommit() {
        val store = TestStore(temporaryFolder.newFile("manifest-interrupt.nfault-test"))
        store.commit("state-1", "object-1")
        store.commit("state-2", "object-2")

        assertThrows(SimulatedCrash::class.java) {
            store.commit("state-3", "object-3", StopPoint.AFTER_MANIFEST_APPEND)
        }

        assertEquals("state-2", store.recover())
    }

    @Test
    fun tornInactiveSlotDoesNotDestroyOtherValidSlot() {
        val store = TestStore(temporaryFolder.newFile("torn-slot.nfault-test"))
        store.commit("state-1", "object-1")
        store.commit("state-2", "object-2")

        assertThrows(SimulatedCrash::class.java) {
            store.commit("state-3", "object-3", StopPoint.DURING_SLOT_WRITE)
        }

        assertEquals("state-2", store.recover())
    }

    @Test
    fun completedSlotBeforeReadbackIsRecoverableAsNewCommit() {
        val store = TestStore(temporaryFolder.newFile("slot-before-readback.nfault-test"))
        store.commit("state-1", "object-1")
        store.commit("state-2", "object-2")

        assertThrows(SimulatedCrash::class.java) {
            store.commit("state-3", "object-3", StopPoint.AFTER_SLOT_WRITE_BEFORE_READBACK)
        }

        // The caller did not receive confirmation, but reopen finds the fully
        // written and validated higher-generation slot.
        assertEquals("state-3", store.recover())
    }

    @Test
    fun damagedNewestSlotFallsBackToOlderValidCommit() {
        val file = temporaryFolder.newFile("damaged-slot.nfault-test")
        val store = TestStore(file)
        store.commit("state-1", "object-1")
        store.commit("state-2", "object-2")

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(SLOT_SIZE.toLong() + 12L)
            val original = raf.readByte()
            raf.seek(SLOT_SIZE.toLong() + 12L)
            raf.writeByte(original.toInt() xor 0x40)
            raf.fd.sync()
        }

        assertEquals("state-1", store.recover())
    }

    @Test
    fun damagedNewestManifestFallsBackToOlderValidCommit() {
        val file = temporaryFolder.newFile("damaged-manifest.nfault-test")
        val store = TestStore(file)
        store.commit("state-1", "object-1")
        val newestManifestOffset = store.commit("state-2", "object-2")

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(newestManifestOffset + RECORD_HEADER_SIZE)
            val original = raf.readByte()
            raf.seek(newestManifestOffset + RECORD_HEADER_SIZE)
            raf.writeByte(original.toInt() xor 0x01)
            raf.fd.sync()
        }

        assertEquals("state-1", store.recover())
    }

    @Test
    fun noValidSlotFailsClosedInsteadOfInventingEmptyVault() {
        val file = temporaryFolder.newFile("no-valid-slot.nfault-test")
        val store = TestStore(file)
        store.commit("state-1", "object-1")

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(ByteArray(SLOT_SIZE * SLOT_COUNT))
            raf.fd.sync()
        }

        val failure = assertThrows(IllegalStateException::class.java) {
            store.recover()
        }
        assertNotNull(failure.message)
    }

    private enum class StopPoint {
        NONE,
        AFTER_OBJECT_APPEND,
        AFTER_MANIFEST_APPEND,
        DURING_SLOT_WRITE,
        AFTER_SLOT_WRITE_BEFORE_READBACK
    }

    private class SimulatedCrash : RuntimeException("Injected interruption")

    private class TestStore(private val file: java.io.File) {
        init {
            RandomAccessFile(file, "rw").use { raf ->
                if (raf.length() == 0L) raf.setLength((SLOT_SIZE * SLOT_COUNT).toLong())
            }
        }

        /** Returns the manifest record offset for corruption tests. */
        fun commit(
            state: String,
            objectPayload: String,
            stopPoint: StopPoint = StopPoint.NONE
        ): Long {
            RandomAccessFile(file, "rw").use { raf ->
                val channel = raf.channel
                val generation = readSlots(channel).maxOfOrNull { it.generation }?.plus(1L) ?: 1L

                appendRecord(channel, objectPayload.toByteArray(Charsets.UTF_8))
                if (stopPoint == StopPoint.AFTER_OBJECT_APPEND) throw SimulatedCrash()

                val manifest = state.toByteArray(Charsets.UTF_8)
                val manifestRecord = encodeRecord(manifest)
                val manifestOffset = channel.size()
                writeFully(channel, ByteBuffer.wrap(manifestRecord), manifestOffset)
                channel.force(true)
                if (stopPoint == StopPoint.AFTER_MANIFEST_APPEND) throw SimulatedCrash()

                val slotIndex = ((generation - 1L) % SLOT_COUNT).toInt()
                val slotBytes = encodeSlot(generation, manifestOffset, manifestRecord.size, sha256(manifestRecord))
                val slotOffset = slotIndex.toLong() * SLOT_SIZE
                if (stopPoint == StopPoint.DURING_SLOT_WRITE) {
                    writeFully(channel, ByteBuffer.wrap(slotBytes.copyOf(TORN_SLOT_BYTES)), slotOffset)
                    channel.force(true)
                    throw SimulatedCrash()
                }

                writeFully(channel, ByteBuffer.wrap(slotBytes), slotOffset)
                channel.force(true)
                if (stopPoint == StopPoint.AFTER_SLOT_WRITE_BEFORE_READBACK) throw SimulatedCrash()

                val confirmed = readSlots(channel).any {
                    it.generation == generation && it.manifestOffset == manifestOffset
                }
                check(confirmed) { "Commit slot failed read-back validation" }
                return manifestOffset
            }
        }

        fun recover(): String {
            RandomAccessFile(file, "r").use { raf ->
                val channel = raf.channel
                val valid = readSlots(channel).sortedByDescending { it.generation }
                for (slot in valid) {
                    val record = readRecord(channel, slot.manifestOffset, slot.manifestLength) ?: continue
                    if (!sha256(record).contentEquals(slot.manifestDigest)) continue
                    val payload = decodeRecord(record) ?: continue
                    return String(payload, Charsets.UTF_8)
                }
            }
            throw IllegalStateException("No valid committed manifest; refusing empty-vault recovery")
        }

        private fun appendRecord(channel: FileChannel, payload: ByteArray) {
            val record = encodeRecord(payload)
            writeFully(channel, ByteBuffer.wrap(record), channel.size())
            channel.force(true)
        }

        private fun readSlots(channel: FileChannel): List<Slot> =
            (0 until SLOT_COUNT).mapNotNull { index ->
                val bytes = ByteArray(SLOT_SIZE)
                val buffer = ByteBuffer.wrap(bytes)
                val count = channel.read(buffer, index.toLong() * SLOT_SIZE)
                if (count != SLOT_SIZE) return@mapNotNull null
                decodeSlot(bytes)
            }

        private fun readRecord(channel: FileChannel, offset: Long, length: Int): ByteArray? {
            if (offset < (SLOT_SIZE * SLOT_COUNT).toLong() || length < RECORD_HEADER_SIZE + DIGEST_SIZE) return null
            if (offset + length > channel.size()) return null
            val bytes = ByteArray(length)
            val buffer = ByteBuffer.wrap(bytes)
            var position = offset
            while (buffer.hasRemaining()) {
                val count = channel.read(buffer, position)
                if (count <= 0) return null
                position += count
            }
            return bytes
        }
    }

    private data class Slot(
        val generation: Long,
        val manifestOffset: Long,
        val manifestLength: Int,
        val manifestDigest: ByteArray
    )

    companion object {
        private const val SLOT_SIZE = 64
        private const val SLOT_COUNT = 2
        private const val SLOT_MAGIC = 0x4E56534C // NVSL
        private const val RECORD_MAGIC = 0x4E565243 // NVRC
        private const val DIGEST_SIZE = 32
        private const val RECORD_HEADER_SIZE = 8
        private const val TORN_SLOT_BYTES = 19

        private fun encodeRecord(payload: ByteArray): ByteArray =
            ByteBuffer.allocate(RECORD_HEADER_SIZE + payload.size + DIGEST_SIZE)
                .putInt(RECORD_MAGIC)
                .putInt(payload.size)
                .put(payload)
                .put(sha256(payload))
                .array()

        private fun decodeRecord(record: ByteArray): ByteArray? {
            if (record.size < RECORD_HEADER_SIZE + DIGEST_SIZE) return null
            val buffer = ByteBuffer.wrap(record)
            if (buffer.int != RECORD_MAGIC) return null
            val length = buffer.int
            if (length < 0 || record.size != RECORD_HEADER_SIZE + length + DIGEST_SIZE) return null
            val payload = ByteArray(length).also(buffer::get)
            val digest = ByteArray(DIGEST_SIZE).also(buffer::get)
            return payload.takeIf { sha256(it).contentEquals(digest) }
        }

        private fun encodeSlot(
            generation: Long,
            manifestOffset: Long,
            manifestLength: Int,
            manifestDigest: ByteArray
        ): ByteArray {
            val prefix = ByteBuffer.allocate(56)
                .putInt(SLOT_MAGIC)
                .putLong(generation)
                .putLong(manifestOffset)
                .putInt(manifestLength)
                .put(manifestDigest)
                .array()
            return prefix + sha256(prefix).copyOf(8)
        }

        private fun decodeSlot(bytes: ByteArray): Slot? {
            if (bytes.size != SLOT_SIZE) return null
            val prefix = bytes.copyOfRange(0, 56)
            if (!sha256(prefix).copyOf(8).contentEquals(bytes.copyOfRange(56, 64))) return null
            val buffer = ByteBuffer.wrap(prefix)
            if (buffer.int != SLOT_MAGIC) return null
            val generation = buffer.long
            val offset = buffer.long
            val length = buffer.int
            val digest = ByteArray(DIGEST_SIZE).also(buffer::get)
            if (generation <= 0L || offset < (SLOT_SIZE * SLOT_COUNT).toLong() || length <= 0) return null
            return Slot(generation, offset, length, digest)
        }

        private fun sha256(bytes: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(bytes)

        private fun writeFully(channel: FileChannel, source: ByteBuffer, offset: Long) {
            var position = offset
            while (source.hasRemaining()) {
                val count = channel.write(source, position)
                check(count > 0) { "No progress while writing test container" }
                position += count
            }
        }
    }
}
