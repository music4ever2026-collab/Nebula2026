package de.firetvstick2k2.nebulastream

import java.io.InputStream
import java.io.OutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.tukaani.xz.LZMA2Options
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod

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
     * ZIP4J staging adapter adds AES-256 encryption while keeping the Explorer
     * storage layer stream-based. All archive paths are validated before use.
     */
    fun createZipArchive(output: OutputStream, tempDirectory: File, sources: Sequence<Source>, level: Int, password: CharArray?) {
        require(level in 0..9) { "ZIP-Packstufe muss zwischen 0 und 9 liegen." }
        val work = File(tempDirectory, "nebula-zip-${System.nanoTime()}")
        check(work.mkdirs()) { "Temporärer ZIP-Arbeitsordner konnte nicht angelegt werden." }
        try {
            val content = File(work, "content").apply { mkdirs() }
            sources.forEach { source ->
                val safeName = normalizeArchivePath(source.archivePath)
                require(safeName.isNotEmpty()) { "Leerer Archivdateiname." }
                val staged = File(content, safeName)
                if (source.directory) check(staged.mkdirs() || staged.isDirectory) { "Ordner konnte nicht vorbereitet werden: $safeName" }
                else {
                    staged.parentFile?.let { check(it.mkdirs() || it.isDirectory) { "Ordner konnte nicht vorbereitet werden: $it" } }
                    val opener = source.open ?: error("Quelldatei kann nicht geöffnet werden: $safeName")
                    opener().use { input -> FileOutputStream(staged).use { input.copyTo(it) } }
                }
            }
            val archiveFile = File(work, "archive.zip")
            val parameters = ZipParameters().apply {
                setCompressionMethod(if (level == 0) CompressionMethod.STORE else CompressionMethod.DEFLATE)
                setCompressionLevel(CompressionLevel.values()[level])
                if (!(password == null || password.isEmpty())) {
                    setEncryptFiles(true)
                    setEncryptionMethod(EncryptionMethod.AES)
                    setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256)
                }
            }
            val zip = if ((password == null || password.size == 0)) ZipFile(archiveFile) else ZipFile(archiveFile, password)
            content.listFiles()?.forEach { file ->
                if (file.isDirectory) zip.addFolder(file, parameters) else zip.addFile(file, parameters)
            }
            check(archiveFile.isFile && archiveFile.length() > 32L) {
                "7z-Archiv wurde nicht korrekt erzeugt (Datei leer oder unvollständig)."
            }
            FileInputStream(archiveFile).buffered().use { it.copyTo(output) }
            output.flush()
        } finally {
            work.deleteRecursively()
        }
    }

    fun extractZipArchive(
        input: InputStream, tempDirectory: File, password: CharArray?,
        createDirectory: (String) -> Unit, openOutput: (String) -> OutputStream
    ) {
        val work = File(tempDirectory, "nebula-zip-in-${System.nanoTime()}")
        check(work.mkdirs()) { "Temporärer ZIP-Arbeitsordner konnte nicht angelegt werden." }
        try {
            val archiveFile = File(work, "input.zip")
            input.use { source -> FileOutputStream(archiveFile).use { source.copyTo(it) } }
            val zip = if ((password == null || password.size == 0)) ZipFile(archiveFile) else ZipFile(archiveFile, password)
            val seen = HashSet<String>()
            zip.fileHeaders.forEach { header ->
                val safePath = normalizeArchivePath(header.fileName)
                require(safePath.isNotEmpty()) { "Ungültiger Archivpfad." }
                require(seen.add(safePath)) { "Doppelter Archiveintrag: $safePath" }
                if (header.isDirectory) createDirectory(safePath)
                else {
                    openOutput(safePath).buffered().use { destination ->
                        zip.getInputStream(header).use { source -> source.copyTo(destination) }
                    }
                }
            }
        } finally {
            work.deleteRecursively()
        }
    }
    /**
     * 7z needs random-access files. Sources and the finished archive are staged
     * in the app cache, then streamed to the selected SAF/iAdb destination.
     * Preset 0 stores files; presets 1..9 use LZMA2.
     */
    fun createSevenZip(
        output: OutputStream,
        tempDirectory: File,
        sources: Sequence<Source>,
        preset: Int
    ) {
        require(preset in 0..9) { "7z-Packstufe muss zwischen 0 und 9 liegen." }
        val work = File(tempDirectory, "nebula-7z-${System.nanoTime()}")
        check(work.mkdirs()) { "Temporärer 7z-Arbeitsordner konnte nicht angelegt werden." }
        try {
            val archiveFile = File(work, "archive.7z")
            val staged = mutableListOf<Pair<File, String>>()
            sources.forEachIndexed { index, source ->
                val safeName = normalizeArchivePath(source.archivePath)
                require(safeName.isNotEmpty()) { "Leerer Archivdateiname." }
                val stagedFile = File(work, "entry-$index")
                if (source.directory) {
                    check(stagedFile.mkdirs()) { "Temporärer Ordner konnte nicht angelegt werden." }
                } else {
                    val opener = source.open ?: error("Quelldatei kann nicht geöffnet werden: $safeName")
                    opener().use { input -> FileOutputStream(stagedFile).use { input.copyTo(it) } }
                }
                staged += stagedFile to safeName
            }
            require(staged.isNotEmpty()) { "Keine Einträge für das 7z-Archiv vorhanden." }
            staged.filter { it.first.isFile }.forEach { (file, name) ->
                check(file.length() > 0L) { "Quelldatei ist leer oder konnte nicht gelesen werden: $name" }
            }
            SevenZOutputFile(archiveFile).use { seven ->
                if (preset == 0) {
                    seven.setContentCompression(SevenZMethod.COPY)
                } else {
                    seven.setContentMethods(listOf(
                        SevenZMethodConfiguration(SevenZMethod.LZMA2, LZMA2Options(preset))
                    ))
                }
                staged.forEach { (file, archivePath) ->
                    val entry = seven.createArchiveEntry(file, archivePath)
                    seven.putArchiveEntry(entry)
                    if (file.isFile) {
                        FileInputStream(file).buffered().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count > 0) seven.write(buffer, 0, count)
                            }
                        }
                    }
                    seven.closeArchiveEntry()
                }
                seven.finish()
            }
            check(archiveFile.isFile && archiveFile.length() > 32L) {
                "7z-Archiv wurde leer erzeugt. Bitte erneut versuchen; die Quelldaten wurden nicht verändert."
            }
            var written = 0L
            FileInputStream(archiveFile).buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) {
                        output.write(buffer, 0, count)
                        written += count
                    }
                }
            }
            output.flush()
            check(written == archiveFile.length()) {
                "7z-Archiv konnte nicht vollständig in den Zielordner geschrieben werden ($written/${archiveFile.length()} Bytes)."
            }
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * Extracts 7z via a bounded temporary file because SevenZFile requires
     * random access. Encrypted archives can be read with a supplied password;
     * this implementation deliberately does not create encrypted 7z files.
     */
    fun extractSevenZip(
        input: InputStream,
        tempDirectory: File,
        password: CharArray? = null,
        createDirectory: (String) -> Unit,
        openOutput: (String) -> OutputStream,
        onProgress: (ExtractedEntry) -> Unit = {}
    ) {
        val work = File(tempDirectory, "nebula-7z-in-${System.nanoTime()}")
        check(work.mkdirs()) { "Temporärer 7z-Arbeitsordner konnte nicht angelegt werden." }
        try {
            val archiveFile = File(work, "input.7z")
            input.use { source -> FileOutputStream(archiveFile).use { source.copyTo(it) } }
            val seen = HashSet<String>()
            val builder = SevenZFile.builder()
                .setFile(archiveFile)
                .setMaxMemoryLimitKiB(256 * 1024)
            if (password != null) builder.setPassword(password)
            builder.get().use { seven ->
                while (true) {
                    val entry = seven.nextEntry ?: break
                    val safePath = normalizeArchivePath(entry.name ?: error("7z-Eintrag ohne Namen."))
                    require(safePath.isNotEmpty()) { "Ungültiger 7z-Archivpfad." }
                    require(seen.add(safePath)) { "Doppelter Archiveintrag: $safePath" }
                    if (entry.isDirectory) {
                        createDirectory(safePath)
                        onProgress(ExtractedEntry(safePath, true, 0L))
                    } else {
                        var written = 0L
                        openOutput(safePath).buffered().use { destination ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = seven.read(buffer)
                                if (count < 0) break
                                destination.write(buffer, 0, count)
                                written += count
                            }
                        }
                        onProgress(ExtractedEntry(safePath, false, written))
                    }
                }
            }
        } finally {
            work.deleteRecursively()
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
        val replaced = raw.replace('\\', '/')
        require(!replaced.startsWith('/') && !Regex("^[A-Za-z]:").containsMatchIn(replaced)) {
            "Absolute Pfade sind in Archiven nicht erlaubt: $raw"
        }
        val parts = replaced.split('/').filter { it.isNotEmpty() && it != "." }
        require(parts.none { it == ".." }) { "Archiv enthält einen unzulässigen Pfad: $raw" }
        return parts.joinToString("/")
    }
}
