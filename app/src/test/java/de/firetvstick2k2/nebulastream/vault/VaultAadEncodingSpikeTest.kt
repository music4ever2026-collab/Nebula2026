package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Test-only canonical AAD encoding spike; not a production container format. */
class VaultAadEncodingSpikeTest {

    @Test
    fun vmkKeysetAadMatchesFixedBinaryVector() {
        val vaultId = ByteArray(16) { it.toByte() }
        val encoded = VaultAadEncodingSpike.encode(
            VaultAadEncodingSpike.Purpose.VMK_KEYSET,
            listOf(VaultAadEncodingSpike.Field(1, vaultId))
        )
        assertEquals(
            "4e564144000100010001000100000010000102030405060708090a0b0c0d0e0f",
            encoded.toHex()
        )
    }

    @Test
    fun objectKeysetAadMatchesFixedBinaryVector() {
        val vaultId = ByteArray(16) { it.toByte() }
        val objectId = ByteArray(16) { (it + 16).toByte() }
        val encoded = VaultAadEncodingSpike.encode(
            VaultAadEncodingSpike.Purpose.OBJECT_KEYSET,
            listOf(
                VaultAadEncodingSpike.Field(1, vaultId),
                VaultAadEncodingSpike.Field(2, objectId)
            )
        )
        assertEquals(
            "4e564144000100020002000100000010000102030405060708090a0b0c0d0e0f" +
                "000200000010101112131415161718191a1b1c1d1e1f",
            encoded.toHex()
        )
    }

    @Test
    fun decoderRoundTripsCanonicalObjectAad() {
        val fields = listOf(
            VaultAadEncodingSpike.Field(1, ByteArray(16) { it.toByte() }),
            VaultAadEncodingSpike.Field(2, ByteArray(16) { (it + 16).toByte() })
        )
        val encoded = VaultAadEncodingSpike.encode(VaultAadEncodingSpike.Purpose.OBJECT_KEYSET, fields)
        val decoded = VaultAadEncodingSpike.decode(encoded)
        assertEquals(VaultAadEncodingSpike.Purpose.OBJECT_KEYSET, decoded.first)
        assertEquals(2, decoded.second.size)
        assertArrayEquals(fields[0].value, decoded.second[0].value)
        assertArrayEquals(fields[1].value, decoded.second[1].value)
    }

    @Test
    fun encoderRejectsMissingDuplicateUnsortedAndWrongLengthFields() {
        val vaultId = ByteArray(16)
        val objectId = ByteArray(16)
        assertRejected {
            VaultAadEncodingSpike.encode(VaultAadEncodingSpike.Purpose.VMK_KEYSET, emptyList())
        }
        assertRejected {
            VaultAadEncodingSpike.encode(
                VaultAadEncodingSpike.Purpose.OBJECT_KEYSET,
                listOf(VaultAadEncodingSpike.Field(1, vaultId))
            )
        }
        assertRejected {
            VaultAadEncodingSpike.encode(
                VaultAadEncodingSpike.Purpose.OBJECT_KEYSET,
                listOf(VaultAadEncodingSpike.Field(2, objectId), VaultAadEncodingSpike.Field(1, vaultId))
            )
        }
        assertRejected {
            VaultAadEncodingSpike.encode(
                VaultAadEncodingSpike.Purpose.OBJECT_KEYSET,
                listOf(VaultAadEncodingSpike.Field(1, vaultId), VaultAadEncodingSpike.Field(1, objectId))
            )
        }
        assertRejected {
            VaultAadEncodingSpike.encode(
                VaultAadEncodingSpike.Purpose.VMK_KEYSET,
                listOf(VaultAadEncodingSpike.Field(1, ByteArray(15)))
            )
        }
    }

    @Test
    fun decoderRejectsTruncationTrailingBytesAndUnsupportedVersion() {
        val valid = VaultAadEncodingSpike.encode(
            VaultAadEncodingSpike.Purpose.VMK_KEYSET,
            listOf(VaultAadEncodingSpike.Field(1, ByteArray(16)))
        )
        assertRejected { VaultAadEncodingSpike.decode(valid.copyOf(valid.size - 1)) }
        assertRejected { VaultAadEncodingSpike.decode(valid + byteArrayOf(0)) }
        val unsupportedVersion = valid.copyOf().also { it[5] = 2 }
        assertRejected { VaultAadEncodingSpike.decode(unsupportedVersion) }
    }

    @Test
    fun decoderRejectsDuplicateFieldsAndOversizedDeclaredLength() {
        val valid = VaultAadEncodingSpike.encode(
            VaultAadEncodingSpike.Purpose.OBJECT_KEYSET,
            listOf(
                VaultAadEncodingSpike.Field(1, ByteArray(16)),
                VaultAadEncodingSpike.Field(2, ByteArray(16))
            )
        )
        val duplicateId = valid.copyOf().also {
            // Second field ID begins after prefix (10), first field header (6), and value (16).
            it[32] = 0
            it[33] = 1
        }
        assertRejected { VaultAadEncodingSpike.decode(duplicateId) }

        val oversizedLength = valid.copyOf().also {
            // First field length occupies bytes 12..15 (big-endian).
            it[12] = 0
            it[13] = 0
            it[14] = 4
            it[15] = 1
        }
        assertRejected { VaultAadEncodingSpike.decode(oversizedLength) }
    }

    private fun assertRejected(block: () -> Unit) {
        assertNotNull("Malformed or non-canonical AAD must be rejected", runCatching(block).exceptionOrNull())
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

/**
 * Wire layout: magic[4] | version[u16 BE] | purpose[u16 BE] | fieldCount[u16 BE] |
 * repeated(fieldId[u16 BE] | valueLength[u32 BE] | value).
 */
internal object VaultAadEncodingSpike {
    enum class Purpose(val wireId: Int) {
        VMK_KEYSET(1),
        OBJECT_KEYSET(2);

        companion object {
            fun fromWireId(value: Int): Purpose =
                values().firstOrNull { it.wireId == value }
                    ?: throw IllegalArgumentException("Unknown AAD purpose")
        }
    }

    data class Field(val id: Int, val value: ByteArray)

    private val MAGIC = byteArrayOf(0x4e, 0x56, 0x41, 0x44)
    private const val VERSION = 1
    private const val PREFIX_SIZE = 10
    private const val FIELD_HEADER_SIZE = 6
    private const val MAX_FIELDS = 2
    private const val MAX_FIELD_BYTES = 1024
    private const val MAX_ENCODED_BYTES = 8192

    fun encode(purpose: Purpose, fields: List<Field>): ByteArray {
        validateFields(purpose, fields)
        val totalSize = PREFIX_SIZE + fields.sumOf { FIELD_HEADER_SIZE + it.value.size }
        require(totalSize <= MAX_ENCODED_BYTES) { "AAD exceeds maximum encoded size" }
        return ByteBuffer.allocate(totalSize).order(ByteOrder.BIG_ENDIAN).apply {
            put(MAGIC)
            putShort(VERSION.toShort())
            putShort(purpose.wireId.toShort())
            putShort(fields.size.toShort())
            fields.forEach { field ->
                putShort(field.id.toShort())
                putInt(field.value.size)
                put(field.value)
            }
        }.array()
    }

    fun decode(encoded: ByteArray): Pair<Purpose, List<Field>> {
        require(encoded.size in PREFIX_SIZE..MAX_ENCODED_BYTES) { "AAD encoded size is outside allowed bounds" }
        val input = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(MAGIC.size)
        input.get(magic)
        require(magic.contentEquals(MAGIC)) { "Invalid AAD magic" }
        require((input.short.toInt() and 0xffff) == VERSION) { "Unsupported AAD encoding version" }
        val purpose = Purpose.fromWireId(input.short.toInt() and 0xffff)
        val count = input.short.toInt() and 0xffff
        require(count in 1..MAX_FIELDS) { "Invalid AAD field count" }

        val fields = ArrayList<Field>(count)
        repeat(count) {
            require(input.remaining() >= FIELD_HEADER_SIZE) { "Truncated AAD field header" }
            val fieldId = input.short.toInt() and 0xffff
            val length = input.int
            require(length in 0..MAX_FIELD_BYTES) { "AAD field length is outside allowed bounds" }
            require(input.remaining() >= length) { "Truncated AAD field value" }
            fields += Field(fieldId, ByteArray(length).also(input::get))
        }
        require(!input.hasRemaining()) { "Trailing bytes after AAD fields" }
        validateFields(purpose, fields)
        require(encode(purpose, fields).contentEquals(encoded)) { "Non-canonical AAD encoding" }
        return purpose to fields
    }

    private fun validateFields(purpose: Purpose, fields: List<Field>) {
        val requiredIds = when (purpose) {
            Purpose.VMK_KEYSET -> listOf(1)
            Purpose.OBJECT_KEYSET -> listOf(1, 2)
        }
        require(fields.size == requiredIds.size) { "Unexpected AAD field count for purpose" }
        require(fields.map { it.id } == requiredIds) {
            "AAD fields are missing, duplicated, unknown or out of order"
        }
        fields.forEach { require(it.value.size <= MAX_FIELD_BYTES) { "AAD field is too large" } }
        require(fields[0].value.size == 16) { "Vault ID must be exactly 16 bytes" }
        if (purpose == Purpose.OBJECT_KEYSET) {
            require(fields[1].value.size == 16) { "Object ID must be exactly 16 bytes" }
        }
    }
}
