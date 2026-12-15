package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files

class NfcContainerFileStoreTest {
    @Test
    fun createsAndAtomicallyReplacesACompleteContainer() {
        val directory = Files.createTempDirectory("nebula-nfc-store-")
        val target = directory.resolve("private.nfc")
        val password = "transaction password".toCharArray()
        try {
            Files.write(target, byteArrayOf(9, 8, 7))
            val payload = "new authenticated content".toByteArray()
            val created = NfcContainerFileStore.createOrReplace(
                target,
                password,
                listOf(NfcContainer.SourceEntry("note.txt", false, payload.size.toLong()) {
                    ByteArrayInputStream(payload)
                })
            )
            FileChannelCheck.verify(target, password, payload)
            assertEquals(Files.size(target), created.totalLength)
            assertEquals(1, created.entries)
            assertEquals(1L, Files.list(directory).use { it.count() })
        } finally {
            password.fill('\u0000')
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun sourceFailureLeavesExistingTargetUntouchedAndCleansTemporaryFile() {
        val directory = Files.createTempDirectory("nebula-nfc-fail-")
        val target = directory.resolve("private.nfc")
        val original = byteArrayOf(4, 5, 6, 7)
        val password = "transaction password".toCharArray()
        try {
            Files.write(target, original)
            try {
                NfcContainerFileStore.createOrReplace(
                    target,
                    password,
                    listOf(NfcContainer.SourceEntry("broken.bin", false, 5) {
                        ByteArrayInputStream(byteArrayOf(1, 2))
                    })
                )
                throw AssertionError("Short source stream should fail.")
            } catch (_: java.io.EOFException) {
                // Expected.
            }
            assertArrayEquals(original, Files.readAllBytes(target))
            assertEquals(1L, Files.list(directory).use { it.count() })
        } finally {
            password.fill('\u0000')
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun unsupportedAtomicReplacementPreservesOriginalAndCleansTemporaryFile() {
        val directory = Files.createTempDirectory("nebula-nfc-atomic-")
        val target = directory.resolve("private.nfc")
        val original = byteArrayOf(3, 1, 4, 1, 5)
        val password = "transaction password".toCharArray()
        try {
            Files.write(target, original)
            try {
                NfcContainerFileStore.createOrReplace(
                    target,
                    password,
                    listOf(NfcContainer.SourceEntry("ok.txt", false, 2) {
                        ByteArrayInputStream(byteArrayOf(6, 2))
                    }),
                    NfcContainerFileStore.AtomicReplacer { _, _ ->
                        throw AtomicMoveNotSupportedException("temp", "target", "test provider")
                    }
                )
                throw AssertionError("Unsupported atomic move should fail.")
            } catch (_: AtomicMoveNotSupportedException) {
                // The injected provider failure must propagate; no fallback is allowed.
            }
            assertArrayEquals(original, Files.readAllBytes(target))
            assertEquals(1L, Files.list(directory).use { it.count() })
        } finally {
            password.fill('\u0000')
            directory.toFile().deleteRecursively()
        }
    }

    private object FileChannelCheck {
        fun verify(path: java.nio.file.Path, password: CharArray, expected: ByteArray) {
            java.nio.channels.FileChannel.open(path, java.nio.file.StandardOpenOption.READ).use { channel ->
                NfcContainer.open(channel, password).use { reader ->
                    val output = ByteArrayOutputStream()
                    reader.extract("note.txt", output)
                    assertArrayEquals(expected, output.toByteArray())
                }
            }
        }
    }
}
