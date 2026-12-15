package de.firetvstick2k2.nebulastream.vault.nfc

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** Bounded, deterministic binary codec for the encrypted NFC v1 directory index. */
internal object NfcManifest {
    private const val SCHEMA_VERSION = 1
    private const val DIRECTORY = 1
    private const val FILE = 2
    private const val MAX_BLOCKS_PER_FILE = NfcFormat.MAX_TOTAL_BLOCKS

    data class BlockRef(
        val offset: Long,
        val recordLength: Int,
        val blockIndex: Int,
        val plainLength: Int
    )

    data class Entry(
        val objectId: ByteArray,
        val path: String,
        val directory: Boolean,
        val size: Long,
        val blocks: List<BlockRef>
    )

    fun encode(entries: List<Entry>): ByteArray {
        validate(entries, dataEndExclusive = null)
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { data ->
            data.writeInt(SCHEMA_VERSION)
            data.writeInt(entries.size)
            entries.forEach { entry ->
                data.writeByte(if (entry.directory) DIRECTORY else FILE)
                data.write(entry.objectId)
                val pathBytes = entry.path.toByteArray(StandardCharsets.UTF_8)
                data.writeShort(pathBytes.size)
                data.write(pathBytes)
                data.writeLong(entry.size)
                data.writeInt(entry.blocks.size)
                entry.blocks.forEach { block ->
                    data.writeLong(block.offset)
                    data.writeInt(block.recordLength)
                    data.writeInt(block.blockIndex)
                    data.writeInt(block.plainLength)
                }
            }
        }
        val encoded = output.toByteArray()
        require(encoded.size <= NfcFormat.MAX_MANIFEST_BYTES) { "NFC-Inhaltsverzeichnis überschreitet 32 MiB." }
        return encoded
    }

    fun decode(bytes: ByteArray, dataEndExclusive: Long): List<Entry> {
        require(bytes.isNotEmpty() && bytes.size <= NfcFormat.MAX_MANIFEST_BYTES) {
            "Ungültige NFC-Inhaltsverzeichnisgröße."
        }
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val schema = input.readInt()
        require(schema == SCHEMA_VERSION) { "Nicht unterstützte NFC-Inhaltsverzeichnisversion: $schema" }
        val count = input.readInt()
        require(count in 0..NfcFormat.MAX_ENTRIES) { "Ungültige Anzahl von NFC-Einträgen." }

        val entries = ArrayList<Entry>(count)
        repeat(count) {
            val type = input.readUnsignedByte()
            require(type == DIRECTORY || type == FILE) { "Unbekannter NFC-Eintragstyp." }
            val objectId = ByteArray(16).also(input::readFully)
            val pathLength = input.readUnsignedShort()
            require(pathLength in 1..NfcFormat.MAX_PATH_UTF8_BYTES) { "Ungültige NFC-Pfadlänge." }
            val pathBytes = ByteArray(pathLength).also(input::readFully)
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val path = decoder.decode(ByteBuffer.wrap(pathBytes)).toString()
            val size = input.readLong()
            val blockCount = input.readInt()
            require(blockCount in 0..MAX_BLOCKS_PER_FILE) { "Ungültige Anzahl von NFC-Datenblöcken." }
            val blocks = ArrayList<BlockRef>(blockCount)
            repeat(blockCount) {
                blocks += BlockRef(
                    offset = input.readLong(),
                    recordLength = input.readInt(),
                    blockIndex = input.readInt(),
                    plainLength = input.readInt()
                )
            }
            entries += Entry(objectId, path, type == DIRECTORY, size, blocks)
        }
        require(input.available() == 0) { "Unerwartete Daten am Ende des NFC-Inhaltsverzeichnisses." }
        validate(entries, dataEndExclusive)
        return entries
    }

    private fun validate(entries: List<Entry>, dataEndExclusive: Long?) {
        require(entries.size <= NfcFormat.MAX_ENTRIES) { "Zu viele NFC-Einträge." }
        val paths = HashMap<String, Entry>(entries.size)
        val ids = HashSet<List<Byte>>(entries.size)
        val allBlocks = ArrayList<BlockRef>()
        var totalBlocks = 0

        entries.forEach { entry ->
            NfcFormat.validateRelativePath(entry.path)
            require(entry.objectId.size == 16) { "Ungültige NFC-Objekt-ID." }
            require(ids.add(entry.objectId.toList())) { "Doppelte NFC-Objekt-ID." }
            require(paths.put(entry.path, entry) == null) { "Doppelter NFC-Pfad: ${entry.path}" }
            require(entry.size >= 0L && entry.size <= NfcFormat.MAX_CONTAINER_BYTES) {
                "Ungültige NFC-Dateigröße."
            }
            if (entry.directory) {
                require(entry.size == 0L && entry.blocks.isEmpty()) {
                    "NFC-Ordner darf keine Nutzdatenblöcke enthalten."
                }
            } else {
                val expectedBlocks = if (entry.size == 0L) 0L
                    else (entry.size + NfcFormat.BLOCK_BYTES - 1L) / NfcFormat.BLOCK_BYTES
                require(entry.blocks.size.toLong() == expectedBlocks) {
                    "NFC-Blockanzahl passt nicht zur Dateigröße."
                }
                var accumulated = 0L
                entry.blocks.forEachIndexed { index, block ->
                    require(block.blockIndex == index) { "NFC-Blockindizes müssen lückenlos sein." }
                    require(block.offset >= NfcFormat.HEADER_BYTES.toLong()) { "NFC-Block liegt vor dem Datenbereich." }
                    require(block.recordLength >= 41 + 16) { "NFC-Datensatz ist zu kurz." }
                    require(block.plainLength in 1..NfcFormat.BLOCK_BYTES) { "Ungültige NFC-Blockgröße." }
                    require(block.recordLength == 41 + block.plainLength + 16) {
                        "NFC-Datensatzlänge passt nicht zur Blockgröße."
                    }
                    require(block.offset <= NfcFormat.MAX_CONTAINER_BYTES - block.recordLength) {
                        "NFC-Datenblock überschreitet die maximale Containergröße."
                    }
                    if (index < entry.blocks.lastIndex) {
                        require(block.plainLength == NfcFormat.BLOCK_BYTES) {
                            "Nur der letzte NFC-Dateiblock darf kleiner als 1 MiB sein."
                        }
                    }
                    accumulated += block.plainLength.toLong()
                    if (dataEndExclusive != null) {
                        require(block.offset <= dataEndExclusive - block.recordLength) {
                            "NFC-Datenblock liegt außerhalb des Datenbereichs."
                        }
                    }
                    allBlocks += block
                }
                require(accumulated == entry.size) { "NFC-Blockgrößen passen nicht zur Dateigröße." }
            }
            totalBlocks += entry.blocks.size
            require(totalBlocks <= NfcFormat.MAX_TOTAL_BLOCKS) { "Zu viele NFC-Datenblöcke." }
        }

        entries.forEach { entry ->
            val segments = entry.path.split('/')
            for (index in 1 until segments.size) {
                val parentPath = segments.take(index).joinToString("/")
                val parent = paths[parentPath]
                require(parent != null && parent.directory) {
                    "Übergeordneter NFC-Ordner fehlt oder ist keine Verzeichnisstruktur: $parentPath"
                }
            }
        }

        val sortedBlocks = allBlocks.sortedBy { it.offset }
        var previousEnd = NfcFormat.HEADER_BYTES.toLong()
        sortedBlocks.forEach { block ->
            require(block.offset >= previousEnd) { "NFC-Datenblöcke überschneiden sich." }
            previousEnd = block.offset + block.recordLength
            if (dataEndExclusive != null) {
                require(previousEnd <= dataEndExclusive) { "NFC-Datenblock überschreitet den Datenbereich." }
            }
        }
    }
}
