package de.firetvstick2k2.nebulastream

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Stream-based ZIP engine for the Explorer.
 *
 * The storage adapter remains responsible for SAF/iAdb permissions and for
 * opening/creating files. This class never assumes a filesystem path.
 */
internal object NebulaExplorerArchive {
    data class Source(
        val archivePath: String,
        val directory: Boolean,
        val open: (() -> InputStream)? = null
    )

    data class ExtractedEntry(
        val path: String,
        val directory: Boolean,
        val size: Long
    )

    fun createZip(
        output: OutputStream,
        sources: Sequence<Source>,
        compressionLevel: Int,
        onProgress: (String, Long) -> Unit = { _, _ -> }
    ) {
        require(compressionLevel in 0..9) { "Komprimierungsstufe muss zwischen 0 und 9 liegen." }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.setLevel(compressionLevel)
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            sources.forEach { source ->
                val safeName = normalizeArchivePath(source.archivePath)
                require(safeName.isNotEmpty()) { "Leerer Archivdateiname." }
                val entryName = if (source.directory) safeName.trimEnd('/') + "/" else safeName
                zip.putNextEntry(ZipEntry(entryName))
                var copied = 0L
                if (!source.directory) {
                    val opener = source.open ?: error("Quelldatei kann nicht geöffnet werden: $safeName")
                    opener().buffered().use { input ->
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            zip.write(buffer, 0, count)
                            copied += count
                            onProgress(safeName, copied)
                        }
                    }
                }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    /**
     * Extracts entries one at a time. The caller must create parent folders
     * and open the destination stream. Zip-slip paths and duplicate entries
     * are rejected before anything is written.
     */
    fun extractZip(
        input: InputStream,
        createDirectory: (String) -> Unit,
        openOutput: (String) -> OutputStream,
        onProgress: (ExtractedEntry) -> Unit = {}
    ) {
        val seen = HashSet<String>()
        ZipInputStream(input.buffered()).use { zip ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val entry = zip.nextEntry ?: break
                val safePath = normalizeArchivePath(entry.name)
                require(safePath.isNotEmpty()) { "Ungültiger Archivpfad." }
                require(seen.add(safePath)) { "Doppelter Archiveintrag: $safePath" }
                if (entry.isDirectory || entry.name.endsWith("/")) {
                    createDirectory(safePath)
                    onProgress(ExtractedEntry(safePath, true, 0L))
                } else {
                    var written = 0L
                    openOutput(safePath).buffered().use { output ->
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            written += count
                        }
                    }
                    onProgress(ExtractedEntry(safePath, false, written))
                }
                zip.closeEntry()
            }
        }
    }

    private fun normalizeArchivePath(raw: String): String {
        val replaced = raw.replace('\\\\', '/')
        require(!replaced.startsWith('/') && !Regex("^[A-Za-z]:").containsMatchIn(replaced)) {
            "Absolute Pfade sind in Archiven nicht erlaubt: $raw"
        }
        val parts = replaced.split('/').filter { it.isNotEmpty() && it != "." }
        require(parts.none { it == ".." }) { "Archiv enthält einen unzulässigen Pfad: $raw" }
        return parts.joinToString("/")
    }
}
