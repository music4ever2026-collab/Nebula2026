package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException

class NfcDataBlockTest {
    private val key = ByteArray(NfcCrypto.KEY_BYTES) { (it * 3).toByte() }
    private val containerId = ByteArray(16) { (it + 1).toByte() }
    private val objectId = ByteArray(16) { (it + 21).toByte() }

    @Test
    fun blockRoundTripsAndProducesManifestReference() {
        val plaintext = ByteArray(4096) { (it % 251).toByte() }
        val encoded = NfcDataBlock.encode(key, containerId, objectId, 0, plaintext, NfcFormat.HEADER_BYTES.toLong())
        assertEquals(NfcDataBlock.FIXED_HEADER_BYTES + plaintext.size + 16, encoded.reference.recordLength)
        assertEquals(plaintext.size, encoded.reference.plainLength)
        assertArrayEquals(
            plaintext,
            NfcDataBlock.decode(key, containerId, encoded.record, objectId, 0, plaintext.size)
        )
    }

    @Test
    fun changingContainerIdFailsAuthentication() {
        val plaintext = byteArrayOf(1, 2, 3, 4)
        val record = NfcDataBlock.encode(key, containerId, objectId, 2, plaintext, 56).record
        try {
            NfcDataBlock.decode(key, ByteArray(16) { 99 }, record, objectId, 2, plaintext.size)
            fail("Block darf nicht in einen anderen Container übernommen werden.")
        } catch (_: AEADBadTagException) {
            // Expected.
        }
    }

    @Test
    fun changingExpectedObjectOrIndexIsRejected() {
        val plaintext = byteArrayOf(9, 8, 7)
        val record = NfcDataBlock.encode(key, containerId, objectId, 4, plaintext, 56).record
        expectIllegalArgument { NfcDataBlock.decode(key, containerId, record, ByteArray(16), 4, 3) }
        expectIllegalArgument { NfcDataBlock.decode(key, containerId, record, objectId, 5, 3) }
    }

    @Test
    fun tamperedCiphertextFailsAuthentication() {
        val record = NfcDataBlock.encode(key, containerId, objectId, 0, byteArrayOf(1, 2, 3), 56).record
        record[record.lastIndex] = (record.last().toInt() xor 1).toByte()
        try {
            NfcDataBlock.decode(key, containerId, record, objectId, 0, 3)
            fail("Manipulierter Block muss abgewiesen werden.")
        } catch (_: AEADBadTagException) {
            // Expected.
        }
    }

    @Test
    fun rejectsTruncatedAndOversizedBlocks() {
        val record = NfcDataBlock.encode(key, containerId, objectId, 0, byteArrayOf(1, 2, 3), 56).record
        expectIllegalArgument { NfcDataBlock.decode(key, containerId, record.copyOf(record.size - 1), objectId, 0, 3) }
        expectIllegalArgument {
            NfcDataBlock.encode(key, containerId, objectId, 0, ByteArray(NfcFormat.BLOCK_BYTES + 1), 56)
        }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Ungültige NFC-Daten wurden akzeptiert.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
