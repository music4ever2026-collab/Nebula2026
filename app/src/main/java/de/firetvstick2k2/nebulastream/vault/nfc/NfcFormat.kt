package de.firetvstick2k2.nebulastream.vault.nfc

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/** Version-one NFC wire-format constants and strict fixed-record codecs. */
internal object NfcFormat {
    const val VERSION = 1
    const val HEADER_BYTES = 56
    const val FOOTER_BYTES = 32
    const val BLOCK_BYTES = 1024 * 1024
    const val MAX_CONTAINER_BYTES = 10L * 1024L * 1024L * 1024L
    const val MAX_ENTRIES = 10_000
    const val MAX_TOTAL_BLOCKS = 10_240
    const val MAX_PATH_UTF8_BYTES = 4_096
    const val MAX_MANIFEST_BYTES = 32 * 1024 * 1024

    const val RECORD_FILE_BLOCK = 1
    const val RECORD_MANIFEST = 2

    private val HEADER_MAGIC = byteArrayOf(0x4e, 0x46, 0x43, 0x46) // NFCF
    private val FOOTER_MAGIC = "NFCEND01".toByteArray(StandardCharsets.US_ASCII)

    data class Header(
        val containerId: ByteArray,
        val salt: ByteArray,
        val argonMemoryKiB: Int = NfcCrypto.ARGON2_MEMORY_KIB,
        val argonIterations: Int = NfcCrypto.ARGON2_ITERATIONS,
        val argonParallelism: Int = NfcCrypto.ARGON2_PARALLELISM
    ) {
        init {
            require(containerId.size == 16) { "Ungültige NFC-Container-ID." }
            require(salt.size == NfcCrypto.SALT_BYTES) { "Ungültiger NFC-Salt." }
            require(argonMemoryKiB == NfcCrypto.ARGON2_MEMORY_KIB)
            require(argonIterations == NfcCrypto.ARGON2_ITERATIONS)
            require(argonParallelism == NfcCrypto.ARGON2_PARALLELISM)
        }
    }

    data class Footer(
        val manifestOffset: Long,
        val manifestLength: Long,
        val totalLength: Long
    ) {
        init {
            require(manifestOffset >= HEADER_BYTES.toLong())
            require(manifestLength >= 1L)
            require(totalLength >= FOOTER_BYTES.toLong())
        }
    }

    fun encodeHeader(header: Header): ByteArray {
        val out = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
        out.put(HEADER_MAGIC)
        out.putShort(VERSION.toShort())
        out.putShort(0) // All flags reserved and required to be zero in v1.
        out.putInt(HEADER_BYTES)
        out.put(header.containerId)
        out.put(header.salt)
        out.putInt(header.argonMemoryKiB)
        out.putInt(header.argonIterations)
        out.putInt(header.argonParallelism)
        return out.array()
    }

    fun decodeHeader(bytes: ByteArray): Header {
        require(bytes.size == HEADER_BYTES) { "Ungültige NFC-Headerlänge." }
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(4).also(input::get)
        require(magic.contentEquals(HEADER_MAGIC)) { "Keine gültige NFC-Datei." }
        val version = input.short.toInt() and 0xffff
        require(version == VERSION) { "Nicht unterstützte NFC-Version: $version" }
        val flags = input.short.toInt() and 0xffff
        require(flags == 0) { "Unbekannte NFC-Headerflags." }
        require(input.int == HEADER_BYTES) { "Ungültige NFC-Headergröße." }
        val id = ByteArray(16).also(input::get)
        val salt = ByteArray(NfcCrypto.SALT_BYTES).also(input::get)
        val memory = input.int
        val iterations = input.int
        val parallelism = input.int
        return Header(id, salt, memory, iterations, parallelism)
    }

    fun encodeFooter(footer: Footer): ByteArray {
        val out = ByteBuffer.allocate(FOOTER_BYTES).order(ByteOrder.BIG_ENDIAN)
        out.put(FOOTER_MAGIC)
        out.putLong(footer.manifestOffset)
        out.putLong(footer.manifestLength)
        out.putLong(footer.totalLength)
        return out.array()
    }

    fun decodeFooter(bytes: ByteArray, actualFileLength: Long): Footer {
        require(bytes.size == FOOTER_BYTES) { "Ungültige NFC-Footergröße." }
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(8).also(input::get)
        require(magic.contentEquals(FOOTER_MAGIC)) { "NFC-Abschlussdatensatz fehlt." }
        val offset = input.long
        val length = input.long
        val total = input.long
        val footer = Footer(offset, length, total)
        require(total == actualFileLength) { "NFC-Dateilänge stimmt nicht mit dem Abschlussdatensatz überein." }
        require(total <= MAX_CONTAINER_BYTES) { "NFC-Container überschreitet 10 GiB." }
        require(offset <= total - FOOTER_BYTES) { "Ungültiger NFC-Manifest-Offset." }
        require(length <= total - FOOTER_BYTES - offset) { "Ungültige NFC-Manifestlänge." }
        require(offset + length == total - FOOTER_BYTES) { "NFC-Manifest liegt nicht direkt vor dem Footer." }
        require(length <= MAX_MANIFEST_BYTES.toLong()) { "NFC-Inhaltsverzeichnis ist zu groß." }
        return footer
    }

    fun validateRelativePath(path: String): String {
        require(path.isNotEmpty()) { "Leerer NFC-Pfad." }
        require(!path.startsWith('/') && !path.startsWith('\\')) { "Absolute NFC-Pfade sind nicht erlaubt." }
        require(!Regex("^[A-Za-z]:").containsMatchIn(path)) { "Laufwerkspfade sind nicht erlaubt." }
        require(!path.contains('\\')) { "NFC-Pfade müssen einheitliche Schrägstriche verwenden." }
        val segments = path.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) { "Ungültiges NFC-Pfadsegment." }
        require(segments.none { it.any { ch -> ch.code == 0 || ch.code < 0x20 } }) { "Steuerzeichen im NFC-Pfad." }
        require(path.toByteArray(StandardCharsets.UTF_8).size <= MAX_PATH_UTF8_BYTES) { "NFC-Pfad ist zu lang." }
        return path
    }
}
