package de.firetvstick2k2.nebulastream.vault.nfc

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.security.SecureRandom

/**
 * Streaming NFC v1 container writer and random-access reader.
 *
 * The writer does not close the caller's output stream. The reader does not close
 * the caller's channel; call close() to clear its derived key.
 */
internal object NfcContainer {
    data class SourceEntry(
        val path: String,
        val directory: Boolean,
        val size: Long,
        val openStream: (() -> InputStream)? = null
    )

    data class Created(
        val containerId: ByteArray,
        val totalLength: Long,
        val entries: Int
    )

    fun write(
        output: OutputStream,
        password: CharArray,
        sources: List<SourceEntry>
    ): Created {
        require(sources.size <= NfcFormat.MAX_ENTRIES) { "Zu viele NFC-Einträge." }
        validateSources(sources)

        val salt = NfcCrypto.newSalt()
        val containerId = ByteArray(16).also(SecureRandom()::nextBytes)
        val header = NfcFormat.Header(containerId, salt)
        val key = NfcCrypto.deriveKey(password, salt)
        val counter = CountingOutputStream(output)
        try {
            counter.write(NfcFormat.encodeHeader(header))
            val manifestEntries = ArrayList<NfcManifest.Entry>(sources.size)
            var totalBlocks = 0

            sources.forEach { source ->
                val objectId = ByteArray(16).also(SecureRandom()::nextBytes)
                val blocks = ArrayList<NfcManifest.BlockRef>()
                if (!source.directory) {
                    val streamFactory = requireNotNull(source.openStream)
                    streamFactory().use { input ->
                        var remaining = source.size
                        var blockIndex = 0
                        while (remaining > 0L) {
                            require(totalBlocks < NfcFormat.MAX_TOTAL_BLOCKS) {
                                "NFC-Container enthält zu viele Datenblöcke."
                            }
                            val blockSize = minOf(NfcFormat.BLOCK_BYTES.toLong(), remaining).toInt()
                            val plaintext = readExactly(input, blockSize)
                            val encoded = NfcDataBlock.encode(
                                key = key,
                                containerId = containerId,
                                objectId = objectId,
                                blockIndex = blockIndex,
                                plaintext = plaintext,
                                offset = counter.count
                            )
                            counter.write(encoded.record)
                            blocks += encoded.reference
                            remaining -= blockSize
                            blockIndex++
                            totalBlocks++
                            plaintext.fill(0)
                        }
                        require(input.read() == -1) { "Quelldatei ist größer als die angegebene Dateigröße: ${source.path}" }
                    }
                }
                manifestEntries += NfcManifest.Entry(
                    objectId = objectId,
                    path = source.path,
                    directory = source.directory,
                    size = source.size,
                    blocks = blocks
                )
            }

            val manifestPlaintext = NfcManifest.encode(manifestEntries)
            val manifestOffset = counter.count
            val manifestRecord = NfcManifestRecord.encode(key, containerId, manifestPlaintext)
            val totalLength = manifestOffset + manifestRecord.size + NfcFormat.FOOTER_BYTES
            require(totalLength <= NfcFormat.MAX_CONTAINER_BYTES) {
                "NFC-Container überschreitet 10 GiB."
            }
            counter.write(manifestRecord)
            counter.write(
                NfcFormat.encodeFooter(
                    NfcFormat.Footer(
                        manifestOffset = manifestOffset,
                        manifestLength = manifestRecord.size.toLong(),
                        totalLength = totalLength
                    )
                )
            )
            require(counter.count == totalLength) { "Interner NFC-Längenfehler." }
            output.flush()
            return Created(containerId.copyOf(), totalLength, sources.size)
        } finally {
            key.fill(0)
        }
    }

    fun open(channel: SeekableByteChannel, password: CharArray): Reader {
        val fileLength = channel.size()
        require(fileLength in (NfcFormat.HEADER_BYTES + NfcFormat.FOOTER_BYTES).toLong()..NfcFormat.MAX_CONTAINER_BYTES) {
            "Ungültige NFC-Containergröße."
        }
        val headerBytes = readAt(channel, 0L, NfcFormat.HEADER_BYTES)
        val header = NfcFormat.decodeHeader(headerBytes)
        val footerBytes = readAt(channel, fileLength - NfcFormat.FOOTER_BYTES, NfcFormat.FOOTER_BYTES)
        val footer = NfcFormat.decodeFooter(footerBytes, fileLength)
        val key = NfcCrypto.deriveKey(password, header.salt)
        try {
            val manifestLength = footer.manifestLength.toInt()
            val manifestRecord = readAt(channel, footer.manifestOffset, manifestLength)
            val manifestPlaintext = NfcManifestRecord.decode(key, header.containerId, manifestRecord)
            val entries = NfcManifest.decode(manifestPlaintext, footer.manifestOffset)
            return Reader(channel, header, footer, key, entries)
        } catch (failure: Throwable) {
            key.fill(0)
            throw failure
        }
    }

    private fun validateSources(sources: List<SourceEntry>) {
        val paths = HashMap<String, SourceEntry>(sources.size)
        sources.forEach { source ->
            NfcFormat.validateRelativePath(source.path)
            require(paths.put(source.path, source) == null) { "Doppelter NFC-Pfad: ${source.path}" }
            require(source.size in 0L..NfcFormat.MAX_CONTAINER_BYTES) { "Ungültige NFC-Dateigröße." }
            if (source.directory) {
                require(source.size == 0L && source.openStream == null) {
                    "NFC-Ordner darf keine Größe oder Quelldaten besitzen."
                }
            } else {
                require(source.openStream != null) { "Quelldatenstrom fehlt: ${source.path}" }
            }
        }
        sources.forEach { source ->
            val segments = source.path.split('/')
            for (index in 1 until segments.size) {
                val parentPath = segments.take(index).joinToString("/")
                require(paths[parentPath]?.directory == true) {
                    "Übergeordneter NFC-Ordner fehlt: $parentPath"
                }
            }
        }
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = input.read(bytes, offset, length - offset)
            if (count < 0) throw EOFException("Quelldatei wurde vorzeitig beendet.")
            if (count == 0) continue
            offset += count
        }
        return bytes
    }

    private fun readAt(channel: SeekableByteChannel, offset: Long, length: Int): ByteArray {
        require(offset >= 0L && length >= 0)
        val buffer = ByteBuffer.allocate(length)
        synchronized(channel) {
            channel.position(offset)
            while (buffer.hasRemaining()) {
                val count = channel.read(buffer)
                if (count < 0) throw EOFException("NFC-Container ist abgeschnitten.")
                if (count == 0) continue
            }
        }
        return buffer.array()
    }

    internal class Reader internal constructor(
        private val channel: SeekableByteChannel,
        val header: NfcFormat.Header,
        val footer: NfcFormat.Footer,
        private val key: ByteArray,
        entries: List<NfcManifest.Entry>
    ) : AutoCloseable {
        private val entriesByPath = entries.associateBy { it.path }
        private var closed = false

        val entries: List<NfcManifest.Entry> = entries.toList()

        fun find(path: String): NfcManifest.Entry? {
            checkOpen()
            return entriesByPath[path]
        }

        /** Writes a file's plaintext to output in at most 1 MiB chunks. */
        fun extract(path: String, output: OutputStream): Long {
            checkOpen()
            val entry = entriesByPath[path] ?: throw IllegalArgumentException("NFC-Datei wurde nicht gefunden.")
            require(!entry.directory) { "Ein NFC-Ordner kann nicht als Datei gelesen werden." }
            var written = 0L
            entry.blocks.forEach { block ->
                val record = readAt(channel, block.offset, block.recordLength)
                val plaintext = NfcDataBlock.decode(
                    key,
                    header.containerId,
                    record,
                    entry.objectId,
                    block.blockIndex,
                    block.plainLength
                )
                try {
                    output.write(plaintext)
                    written += plaintext.size
                } finally {
                    plaintext.fill(0)
                }
            }
            require(written == entry.size) { "NFC-Dateigröße stimmt nicht mit dem Inhaltsverzeichnis überein." }
            return written
        }

        override fun close() {
            if (!closed) {
                key.fill(0)
                closed = true
            }
        }

        private fun checkOpen() {
            check(!closed) { "NFC-Reader wurde bereits geschlossen." }
        }
    }

    private class CountingOutputStream(private val target: OutputStream) {
        var count: Long = 0L
            private set

        fun write(bytes: ByteArray) {
            require(count <= NfcFormat.MAX_CONTAINER_BYTES - bytes.size) {
                "NFC-Container überschreitet 10 GiB."
            }
            target.write(bytes)
            count += bytes.size
        }
    }
}
