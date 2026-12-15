package de.firetvstick2k2.nebulastream.vault.nfc

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Authenticated, independently encrypted data-block records for NFC v1.
 *
 * Record layout (41-byte fixed header):
 * type(1), objectId(16), blockIndex(4), plainLength(4),
 * nonce(12), ciphertextLength(4), ciphertext + GCM tag.
 */
internal object NfcDataBlock {
    const val FIXED_HEADER_BYTES = 41
    private const val TAG_BYTES = NfcCrypto.GCM_TAG_BITS / 8
    private const val AAD_BYTES = 2 + 1 + 16 + 16 + 4 + 4

    data class Encoded(
        val record: ByteArray,
        val reference: NfcManifest.BlockRef
    )

    fun encode(
        key: ByteArray,
        containerId: ByteArray,
        objectId: ByteArray,
        blockIndex: Int,
        plaintext: ByteArray,
        offset: Long
    ): Encoded {
        require(containerId.size == 16) { "Ungültige NFC-Container-ID." }
        require(objectId.size == 16) { "Ungültige NFC-Objekt-ID." }
        require(blockIndex >= 0) { "Ungültiger NFC-Blockindex." }
        require(plaintext.size in 1..NfcFormat.BLOCK_BYTES) { "Ungültige NFC-Blockgröße." }
        require(offset >= NfcFormat.HEADER_BYTES.toLong()) { "NFC-Datenblock liegt vor dem Datenbereich." }

        val aad = associatedData(containerId, objectId, blockIndex, plaintext.size)
        val sealed = NfcCrypto.seal(key, plaintext, aad)
        val cipherLength = sealed.ciphertextAndTag.size
        val recordLength = FIXED_HEADER_BYTES + cipherLength
        require(offset <= NfcFormat.MAX_CONTAINER_BYTES - recordLength) {
            "NFC-Datenblock überschreitet die maximale Containergröße."
        }

        val record = ByteBuffer.allocate(recordLength).order(ByteOrder.BIG_ENDIAN)
            .put(NfcFormat.RECORD_FILE_BLOCK.toByte())
            .put(objectId)
            .putInt(blockIndex)
            .putInt(plaintext.size)
            .put(sealed.nonce)
            .putInt(cipherLength)
            .put(sealed.ciphertextAndTag)
            .array()

        return Encoded(
            record = record,
            reference = NfcManifest.BlockRef(
                offset = offset,
                recordLength = record.size,
                blockIndex = blockIndex,
                plainLength = plaintext.size
            )
        )
    }

    fun decode(
        key: ByteArray,
        containerId: ByteArray,
        record: ByteArray,
        expectedObjectId: ByteArray,
        expectedBlockIndex: Int,
        expectedPlainLength: Int
    ): ByteArray {
        require(containerId.size == 16) { "Ungültige NFC-Container-ID." }
        require(expectedObjectId.size == 16) { "Ungültige NFC-Objekt-ID." }
        require(expectedBlockIndex >= 0) { "Ungültiger NFC-Blockindex." }
        require(expectedPlainLength in 1..NfcFormat.BLOCK_BYTES) { "Ungültige NFC-Blockgröße." }
        require(record.size == FIXED_HEADER_BYTES + expectedPlainLength + TAG_BYTES) {
            "Ungültige NFC-Datensatzgröße."
        }

        val input = ByteBuffer.wrap(record).order(ByteOrder.BIG_ENDIAN)
        require((input.get().toInt() and 0xff) == NfcFormat.RECORD_FILE_BLOCK) {
            "Ungültiger NFC-Datensatztyp."
        }
        val objectId = ByteArray(16).also(input::get)
        require(objectId.contentEquals(expectedObjectId)) { "NFC-Objekt-ID stimmt nicht mit dem Inhaltsverzeichnis überein." }

        val blockIndex = input.int
        require(blockIndex == expectedBlockIndex) { "NFC-Blockindex stimmt nicht mit dem Inhaltsverzeichnis überein." }
        val plainLength = input.int
        require(plainLength == expectedPlainLength) { "NFC-Blocklänge stimmt nicht mit dem Inhaltsverzeichnis überein." }

        val nonce = ByteArray(NfcCrypto.NONCE_BYTES).also(input::get)
        val cipherLength = input.int
        require(cipherLength == plainLength + TAG_BYTES && cipherLength == input.remaining()) {
            "Ungültige NFC-verschlüsselte Nutzdatenlänge."
        }
        val ciphertext = ByteArray(cipherLength).also(input::get)
        return NfcCrypto.open(
            key,
            NfcCrypto.SealedPayload(nonce, ciphertext),
            associatedData(containerId, objectId, blockIndex, plainLength)
        ).also { plaintext ->
            require(plaintext.size == expectedPlainLength) { "Entschlüsselte NFC-Blocklänge ist ungültig." }
        }
    }

    private fun associatedData(
        containerId: ByteArray,
        objectId: ByteArray,
        blockIndex: Int,
        plainLength: Int
    ): ByteArray = ByteBuffer.allocate(AAD_BYTES).order(ByteOrder.BIG_ENDIAN)
        .putShort(NfcFormat.VERSION.toShort())
        .put(NfcFormat.RECORD_FILE_BLOCK.toByte())
        .put(containerId)
        .put(objectId)
        .putInt(blockIndex)
        .putInt(plainLength)
        .array()
}
