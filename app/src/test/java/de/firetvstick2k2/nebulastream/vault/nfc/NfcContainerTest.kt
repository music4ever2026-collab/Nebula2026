package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption

class NfcContainerTest {
    @Test
    fun writesAndReadsFilesAndDirectoriesWithStreamingBlocks() {
        val password = "correct horse battery".toCharArray()
        val content = ByteArray(NfcFormat.BLOCK_BYTES + 137) { (it % 239).toByte() }
        val output = ByteArrayOutputStream()
        val created = NfcContainer.write(
            output,
            password,
            listOf(
                NfcContainer.SourceEntry("Documents", true, 0),
                NfcContainer.SourceEntry("Documents/large.bin", false, content.size.toLong()) {
                    ByteArrayInputStream(content)
                },
                NfcContainer.SourceEntry("empty.txt", false, 0) { ByteArrayInputStream(byteArrayOf()) }
            )
        )
        assertEquals(output.size().toLong(), created.totalLength)

        val path = Files.createTempFile("nebula-nfc-", ".nfc")
        try {
            Files.write(path, output.toByteArray())
            FileChannel.open(path, StandardOpenOption.READ).use { channel ->
                NfcContainer.open(channel, password).use { reader ->
                    assertNotNull(reader.find("Documents"))
                    val restored = ByteArrayOutputStream()
                    assertEquals(content.size.toLong(), reader.extract("Documents/large.bin", restored))
                    assertArrayEquals(content, restored.toByteArray())
                    val empty = ByteArrayOutputStream()
                    assertEquals(0L, reader.extract("empty.txt", empty))
                    assertEquals(0, empty.size())
                }
            }
        } finally {
            Files.deleteIfExists(path)
            password.fill('\u0000')
        }
    }

    @Test
    fun rejectsWrongPasswordAndTruncatedContainer() {
        val output = ByteArrayOutputStream()
        NfcContainer.write(
            output,
            "right password".toCharArray(),
            listOf(NfcContainer.SourceEntry("note.txt", false, 4) {
                ByteArrayInputStream("test".toByteArray())
            })
        )
        val path = Files.createTempFile("nebula-nfc-bad-", ".nfc")
        try {
            Files.write(path, output.toByteArray())
            FileChannel.open(path, StandardOpenOption.READ).use { channel ->
                try {
                    NfcContainer.open(channel, "wrong password".toCharArray())
                    fail("Falsches Passwort muss die Manifest-Authentifizierung scheitern lassen.")
                } catch (_: javax.crypto.AEADBadTagException) {
                    // Expected.
                }
            }
            Files.write(path, output.toByteArray().copyOf(output.size() - 3))
            FileChannel.open(path, StandardOpenOption.READ).use { channel ->
                expectIllegalArgument { NfcContainer.open(channel, "right password".toCharArray()) }
            }
        } finally {
            Files.deleteIfExists(path)
        }
    }

    @Test
    fun rejectsMissingParentAndShortSourceBeforeCompleting() {
        expectIllegalArgument {
            NfcContainer.write(
                ByteArrayOutputStream(),
                "password".toCharArray(),
                listOf(NfcContainer.SourceEntry("missing/file.txt", false, 0) { ByteArrayInputStream(byteArrayOf()) })
            )
        }
        try {
            NfcContainer.write(
                ByteArrayOutputStream(),
                "password".toCharArray(),
                listOf(NfcContainer.SourceEntry("short.bin", false, 5) { ByteArrayInputStream(byteArrayOf(1, 2)) })
            )
            fail("Vorzeitig beendeter Quelldatenstrom muss abgewiesen werden.")
        } catch (_: java.io.EOFException) {
            // Expected.
        }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Ungültiger NFC-Container wurde akzeptiert.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
