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
            openOutput = { path -> ByteArrayOutputStream().also { files[path] = it.toByteArray() }.let { output ->
                object : java.io.ByteArrayOutputStream() {
                    override fun close() {
                        files[path] = toByteArray()
                    }
                }
            } }
        )
        assertTrue("Music/" in folders)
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
