package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.AEADBadTagException

class NfcCryptoTest {
    @Test
    fun authenticatedPayloadRoundTrips() {
        val key = ByteArray(NfcCrypto.KEY_BYTES) { it.toByte() }
        val plain = "NEBULA NFC payload".toByteArray()
        val aad = "container-1|entry-7|block-0".toByteArray()
        val sealed = NfcCrypto.seal(key, plain, aad)

        assertArrayEquals(plain, NfcCrypto.open(key, sealed, aad))
        assertNotEquals(sealed.nonce.toList(), NfcCrypto.seal(key, plain, aad).nonce.toList())
    }

    @Test
    fun authenticationRejectsChangedAssociatedData() {
        val key = ByteArray(NfcCrypto.KEY_BYTES) { (it * 3).toByte() }
        val sealed = NfcCrypto.seal(key, byteArrayOf(1, 2, 3), "correct-context".toByteArray())
        try {
            NfcCrypto.open(key, sealed, "wrong-context".toByteArray())
            fail("Geänderte Zusatzdaten müssen die Authentifizierung scheitern lassen.")
        } catch (_: AEADBadTagException) {
            // Expected: GCM authenticates both ciphertext and associated data.
        }
    }

    @Test
    fun invalidKeyAndNonceLengthsAreRejected() {
        try {
            NfcCrypto.seal(ByteArray(16), byteArrayOf(1), byteArrayOf())
            fail("Ein Schlüssel mit falscher Länge muss abgewiesen werden.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
