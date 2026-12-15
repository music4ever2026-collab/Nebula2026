package de.firetvstick2k2.nebulastream.vault.nfc

import java.io.IOException
import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Crash-conscious local-file transaction layer for NFC containers.
 *
 * A complete new container is staged beside the destination, flushed, reopened,
 * and every data block is authenticated before an atomic replacement is attempted.
 * No non-atomic fallback is permitted.
 */
internal object NfcContainerFileStore {\n    private val DISCARD_OUTPUT = object : OutputStream() {\n        override fun write(value: Int) = Unit\n        override fun write(buffer: ByteArray, offset: Int, length: Int) = Unit\n    }
    internal fun interface AtomicReplacer {
        @Throws(IOException::class)
        fun replace(source: Path, target: Path)
    }

    fun createOrReplace(
        target: Path,
        password: CharArray,
        sources: List<NfcContainer.SourceEntry>
    ): NfcContainer.Created = createOrReplace(target, password, sources, ::atomicReplace)

    internal fun createOrReplace(
        target: Path,
        password: CharArray,
        sources: List<NfcContainer.SourceEntry>,
        replacer: AtomicReplacer
    ): NfcContainer.Created {
        val absoluteTarget = target.toAbsolutePath().normalize()
        val parent = absoluteTarget.parent
            ?: throw IOException("Für den NFC-Container fehlt ein Zielverzeichnis.")
        if (!Files.isDirectory(parent)) {
            throw IOException("Das Zielverzeichnis für den NFC-Container existiert nicht.")
        }
        if (Files.exists(absoluteTarget) && Files.isDirectory(absoluteTarget)) {
            throw IOException("Das NFC-Ziel ist ein Verzeichnis.")
        }

        val prefix = ".${absoluteTarget.fileName}."
        val temporary = Files.createTempFile(parent, prefix, ".nfc-tmp")
        var committed = false
        try {
            val created = FileChannel.open(
                temporary,
                StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING
            ).use { channel ->
                val output = Channels.newOutputStream(channel)
                val result = NfcContainer.write(output, password, sources)
                output.flush()
                channel.force(true)
                result
            }

            validateCompleteContainer(temporary, password, created)
            replacer.replace(temporary, absoluteTarget)
            committed = true
            return created
        } finally {
            if (!committed) {
                Files.deleteIfExists(temporary)
            }
        }
    }

    private fun validateCompleteContainer(
        path: Path,
        password: CharArray,
        expected: NfcContainer.Created
    ) {
        FileChannel.open(path, StandardOpenOption.READ).use { channel ->
            require(channel.size() == expected.totalLength) {
                "Die temporäre NFC-Datei hat eine unerwartete Länge."
            }
            NfcContainer.open(channel, password).use { reader ->
                require(reader.header.containerId.contentEquals(expected.containerId)) {
                    "Die Container-ID der temporären NFC-Datei stimmt nicht."
                }
                require(reader.entries.size == expected.entries) {
                    "Die Anzahl der NFC-Einträge stimmt nicht."
                }
                reader.entries.forEach { entry ->
                    if (!entry.directory) {
                        // Reading every file authenticates every AES-GCM block before commit.
                        reader.extract(entry.path, DISCARD_OUTPUT)
                    }
                }
            }
        }
    }

    private fun atomicReplace(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (unsupported: AtomicMoveNotSupportedException) {
            throw IOException(
                "Der Speicher unterstützt keine atomare NFC-Ersetzung. Das Original wurde nicht absichtlich überschrieben.",
                unsupported
            )
        }
    }
}
