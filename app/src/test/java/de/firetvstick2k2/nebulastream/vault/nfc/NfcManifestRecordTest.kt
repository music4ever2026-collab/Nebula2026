package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException

class NfcManifestRecordTest {
    @Test
    fun encryptedManifestRoundTrips() {
        val key = ByteArray(NfcCrypto.KEY_BYTES) { it.toByte() }
        val containerId = ByteArray(16) { (it + 10).toByte() }
        val manifest = NfcManifest.encode(emptyList())
        val record = NfcManifestRecord.encode(key, containerId, manifest)
        assertArrayEquals(manifest, NfcManifestRecord.decode(key, containerId, record))
    }

    @Test
    fun changingContainerIdFailsAuthentication() {
        val key = ByteArray(NfcCrypto.KEY_BYTES) { (it * 7).toByte() }
        val id = ByteArray(16) { it.toByte() }
        val record = NfcManifestRecord.encode(key, id, byteArrayOf(1, 2, 3))
        try {
            NfcManifestRecord.decode(key, ByteArray(16) { (it + 1).toByte() }, record)
            fail("Manifest darf nicht in einen anderen Container übernommen werden.")
        } catch (_: AEADBadTagException) {
            // Expected.
        }
    }

    @Test
    fun rejectsMalformedRecordLength() {
        val key = ByteArray(NfcCrypto.KEY_BYTES)
        try {
            NfcManifestRecord.decode(key, ByteArray(16), byteArrayOf(2, 0, 0))
            fail("Abgeschnittener Manifest-Datensatz muss abgewiesen werden.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
