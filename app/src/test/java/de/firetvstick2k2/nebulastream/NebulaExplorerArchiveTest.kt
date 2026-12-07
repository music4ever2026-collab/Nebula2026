package de.firetvstick2k2.nebulastream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class NebulaExplorerArchiveTest {
    @Test
    fun zipRoundTripPreservesEntryContentAndFolders() {
        val archive = ByteArrayOutputStream()
        NebulaExplorerArchive.createZip(
            archive,
            sequenceOf(
                NebulaExplorerArchive.Source("Music", directory = true),
                NebulaExplorerArchive.Source("Music/test.txt", directory = false) {
                    ByteArrayInputStream("NEBULA".toByteArray())
                }
            ),
            compressionLevel = 6
        )

        val files = linkedMapOf<String, ByteArray>()
        val folders = mutableListOf<String>()
        NebulaExplorerArchive.extractZip(
            ByteArrayInputStream(archive.toByteArray()),
            createDirectory = { folders += it },
            openOutput = { path ->
                object : ByteArrayOutputStream() {
                    override fun close() { files[path] = toByteArray() }
                }
            }
        )
        assertTrue("Music" in folders)
        assertEquals("NEBULA", String(files.getValue("Music/test.txt")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun extractionRejectsZipSlipPaths() {
        val archive = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("../outside.txt"))
            zip.write(1)
            zip.closeEntry()
        }
        NebulaExplorerArchive.extractZip(
            ByteArrayInputStream(archive.toByteArray()),
            createDirectory = {},
            openOutput = { ByteArrayOutputStream() }
        )
    }

    @Test
    fun zip4jRoundTripSupportsAesPassword() {
        val temp = java.nio.file.Files.createTempDirectory("nebula-zip-test").toFile()
        try {
            val archive = ByteArrayOutputStream()
            NebulaExplorerArchive.createZipArchive(
                archive, temp,
                sequenceOf(NebulaExplorerArchive.Source("secure.txt", false, 6L) {
                    ByteArrayInputStream("SECRET".toByteArray())
                }),
                level = 6, password = "nebula-pass".toCharArray()
            )
            val files = linkedMapOf<String, ByteArray>()
            NebulaExplorerArchive.extractZipArchive(
                ByteArrayInputStream(archive.toByteArray()), temp, "nebula-pass".toCharArray(),
                createDirectory = {},
                openOutput = { path -> object : ByteArrayOutputStream() {
                    override fun close() { files[path] = toByteArray() }
                } }
            )
            assertEquals("SECRET", String(files.getValue("secure.txt")))
        } finally {
            temp.deleteRecursively()
        }
    }
    @Test
    fun sevenZipRoundTripSupportsLzma2Preset() {
        val temp = java.nio.file.Files.createTempDirectory("nebula-7z-test").toFile()
        try {
            val archive = ByteArrayOutputStream()
            NebulaExplorerArchive.createSevenZip(
                archive, temp,
                sequenceOf(NebulaExplorerArchive.Source("docs/readme.txt", false) {
                    ByteArrayInputStream("NEBULA 7Z".toByteArray())
                }),
                preset = 1
            )
            val files = linkedMapOf<String, ByteArray>()
            NebulaExplorerArchive.extractSevenZip(
                ByteArrayInputStream(archive.toByteArray()), temp,
                createDirectory = {},
                openOutput = { path -> object : ByteArrayOutputStream() {
                    override fun close() { files[path] = toByteArray() }
                } }
            )
            assertEquals("NEBULA 7Z", String(files.getValue("docs/readme.txt")))
        } finally {
            temp.deleteRecursively()
        }
    }
    @Test
    fun supportsStoreOnlyCompressionLevel() {
        val archive = ByteArrayOutputStream()
        NebulaExplorerArchive.createZip(
            archive,
            sequenceOf(NebulaExplorerArchive.Source("plain.txt", false) {
                ByteArrayInputStream("plain".toByteArray())
            }),
            compressionLevel = 0
        )
        assertTrue(archive.size() > 0)
    }
}
