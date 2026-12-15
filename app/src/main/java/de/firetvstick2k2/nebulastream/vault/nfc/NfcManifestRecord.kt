package de.firetvstick2k2.nebulastream.vault.nfc

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Authenticated encryption envelope for the NFC v1 manifest record. */
internal object NfcManifestRecord {
    private const val FIXED_BYTES = 1 + NfcCrypto.NONCE_BYTES + 4
    private const val TAG_BYTES = NfcCrypto.GCM_TAG_BITS / 8

    fun encode(key: ByteArray, containerId: ByteArray, plaintextManifest: ByteArray): ByteArray {
        require(containerId.size == 16) { "Ungültige NFC-Container-ID." }
        require(plaintextManifest.size <= NfcFormat.MAX_MANIFEST_BYTES) { "NFC-Inhaltsverzeichnis ist zu groß." }
        val aad = associatedData(containerId)
        val sealed = NfcCrypto.seal(key, plaintextManifest, aad)
        val payloadLength = sealed.ciphertextAndTag.size
        require(payloadLength == plaintextManifest.size + TAG_BYTES)
        return ByteBuffer.allocate(FIXED_BYTES + payloadLength).order(ByteOrder.BIG_ENDIAN)
            .put(NfcFormat.RECORD_MANIFEST.toByte())
            .put(sealed.nonce)
            .putInt(payloadLength)
            .put(sealed.ciphertextAndTag)
            .array()
    }

    fun decode(key: ByteArray, containerId: ByteArray, record: ByteArray): ByteArray {
        require(containerId.size == 16) { "Ungültige NFC-Container-ID." }
        require(record.size in (FIXED_BYTES + TAG_BYTES)..(FIXED_BYTES + NfcFormat.MAX_MANIFEST_BYTES + TAG_BYTES)) {
            "Ungültige NFC-Manifest-Datensatzgröße."
        }
        val input = ByteBuffer.wrap(record).order(ByteOrder.BIG_ENDIAN)
        require((input.get().toInt() and 0xff) == NfcFormat.RECORD_MANIFEST) {
            "Ungültiger NFC-Manifest-Datensatztyp."
        }
        val nonce = ByteArray(NfcCrypto.NONCE_BYTES).also(input::get)
        val cipherLength = input.int
        require(cipherLength >= TAG_BYTES && cipherLength == input.remaining()) {
            "Ungültige NFC-Manifest-Nutzdatenlänge."
        }
        val ciphertext = ByteArray(cipherLength).also(input::get)
        val plaintext = NfcCrypto.open(
            key,
            NfcCrypto.SealedPayload(nonce, ciphertext),
            associatedData(containerId)
        )
        require(plaintext.size <= NfcFormat.MAX_MANIFEST_BYTES) { "NFC-Inhaltsverzeichnis ist zu groß." }
        return plaintext
    }

    private fun associatedData(containerId: ByteArray): ByteArray =
        ByteBuffer.allocate(2 + 1 + 16).order(ByteOrder.BIG_ENDIAN)
            .putShort(NfcFormat.VERSION.toShort())
            .put(NfcFormat.RECORD_MANIFEST.toByte())
            .put(containerId)
            .array()
}
