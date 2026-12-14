package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.io.RandomAccessFile

class NebulaVaultContainerTest {

    @Test
    fun createsAndReopensEncryptedContainerWithOriginalFileBytes() {
        val root = Files.createTempDirectory("nebula-vault-roundtrip").toFile()
        try {
            val source = File(root, "private-note.txt").apply {
                writeText("NEBULA Vault round-trip test\nPrivate content stays encrypted.")
            }
            val container = File(root, "nebula.nfault")
            val destination = File(root, "restored")

            NebulaVaultContainer.create(container, listOf(source), "test-password-123".toCharArray())

            assertTrue(container.isFile)
            val encryptedText = String(container.readBytes(), Charsets.ISO_8859_1)
            assertFalse(encryptedText.contains("private-note.txt"))
            assertFalse(encryptedText.contains("Private content stays encrypted."))

            NebulaVaultContainer.extract(container, destination, File(root, "private-work"), "test-password-123".toCharArray())

            assertArrayEquals(source.readBytes(), File(destination, source.name).readBytes())
        } finally {
            root.deleteRecursively()
        }
    }


    @Test
    fun createsAndReopensAnEmptyContainer() {
        val root = Files.createTempDirectory("nebula-vault-empty").toFile()
        try {
            val container = File(root, "empty.nfault")
            val destination = File(root, "restored")

            NebulaVaultContainer.create(container, emptyList(), "empty-vault-password".toCharArray())

            assertTrue(container.isFile)
            assertTrue(container.length() > 57L)
            NebulaVaultContainer.extract(
                container,
                destination,
                File(root, "private-work"),
                "empty-vault-password".toCharArray()
            )
            assertTrue(destination.isDirectory)
            assertTrue(destination.listFiles().orEmpty().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun verifyAuthenticatesWithoutExtractingPlaintext() {
        val root = Files.createTempDirectory("nebula-vault-verify-only").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("verification only") }
            val container = File(root, "verify.nfault")
            NebulaVaultContainer.create(container, listOf(source), "verify-password".toCharArray())

            NebulaVaultContainer.verify(container, "verify-password".toCharArray())
            assertTrue(root.listFiles().orEmpty().none { it.name == "restored" })
            assertTrue(runCatching {
                NebulaVaultContainer.verify(container, "wrong-password".toCharArray())
            }.isFailure)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun verifyRejectsTamperedEncryptedPayload() {
        val root = Files.createTempDirectory("nebula-vault-verify-tamper").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("verification tamper") }
            val container = File(root, "verify.nfault")
            NebulaVaultContainer.create(container, listOf(source), "verify-password".toCharArray())
            val bytes = container.readBytes()
            bytes[bytes.lastIndex - 2] = (bytes[bytes.lastIndex - 2].toInt() xor 0x20).toByte()
            container.writeBytes(bytes)

            assertTrue(runCatching {
                NebulaVaultContainer.verify(container, "verify-password".toCharArray())
            }.isFailure)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun wrongPasswordIsRejectedBeforeDestinationIsCreated() {
        val root = Files.createTempDirectory("nebula-vault-wrong-password").toFile()
        try {
            val source = File(root, "sample.bin").apply { writeBytes(ByteArray(4096) { it.toByte() }) }
            val container = File(root, "nebula.nfault")
            val destination = File(root, "must-not-exist")
            NebulaVaultContainer.create(container, listOf(source), "correct-password".toCharArray())

            val result = runCatching {
                NebulaVaultContainer.extract(container, destination, File(root, "private-work"), "incorrect-password".toCharArray())
            }

            assertTrue(result.isFailure)
            assertFalse(destination.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun refusesToOverwriteContainerOrExtractedFiles() {
        val root = Files.createTempDirectory("nebula-vault-no-overwrite").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("original") }
            val container = File(root, "nebula.nfault")
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())

            assertTrue(runCatching {
                NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())
            }.isFailure)

            val destination = File(root, "restored").apply { mkdirs() }
            File(destination, source.name).writeText("keep-existing")
            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, destination, File(root, "private-work"), "password".toCharArray())
            }.isFailure)
            assertTrue(File(destination, source.name).readText() == "keep-existing")
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsTamperedPayloadBeforeExtractingAnything() {
        val root = Files.createTempDirectory("nebula-vault-tamper").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("tamper detection") }
            val container = File(root, "nebula.nfault")
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())

            val bytes = container.readBytes()
            bytes[bytes.lastIndex - 4] = (bytes[bytes.lastIndex - 4].toInt() xor 0x40).toByte()
            container.writeBytes(bytes)
            val destination = File(root, "restored")

            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, destination, File(root, "private-work"), "password".toCharArray())
            }.isFailure)
            assertFalse(destination.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsDuplicateSourceFilenamesBeforeCreatingContainer() {
        val root = Files.createTempDirectory("nebula-vault-duplicate-names").toFile()
        try {
            val firstDir = File(root, "first").apply { mkdirs() }
            val secondDir = File(root, "second").apply { mkdirs() }
            val first = File(firstDir, "same.txt").apply { writeText("one") }
            val second = File(secondDir, "same.txt").apply { writeText("two") }
            val container = File(root, "duplicate.nfault")

            assertTrue(runCatching {
                NebulaVaultContainer.create(container, listOf(first, second), "password".toCharArray())
            }.isFailure)
            assertFalse(container.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsOutOfRangeKdfIterationsBeforePasswordDerivation() {
        val root = Files.createTempDirectory("nebula-vault-kdf-header").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("header validation") }
            val container = File(root, "nebula.nfault")
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())

            val bytes = container.readBytes()
            ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN).putInt(9, 1)
            container.writeBytes(bytes)

            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, File(root, "restored"), File(root, "private-work"), "password".toCharArray())
            }.isFailure)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsSourceFilesAboveTheTenGiBContainerLimitBeforeCreatingOutput() {
        val root = Files.createTempDirectory("nebula-vault-size-limit").toFile()
        try {
            val oversized = File(root, "oversized.bin").apply {
                RandomAccessFile(this, "rw").use {
                    it.setLength(NebulaVaultContainer.MAX_CONTAINER_BYTES + 1L)
                }
            }
            val container = File(root, "must-not-exist.nfault")

            assertTrue(runCatching {
                NebulaVaultContainer.create(container, listOf(oversized), "password".toCharArray())
            }.isFailure)
            assertFalse(container.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun privateWorkspaceIsCleanedAfterSuccessfulExtraction() {
        val root = Files.createTempDirectory("nebula-vault-workspace-cleanup").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("cleanup check") }
            val container = File(root, "nebula.nfault")
            val destination = File(root, "restored")
            val privateWork = File(root, "private-work").apply { mkdirs() }
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())

            NebulaVaultContainer.extract(container, destination, privateWork, "password".toCharArray())

            assertTrue(privateWork.listFiles().orEmpty().isEmpty())
            assertArrayEquals(source.readBytes(), File(destination, source.name).readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun privateWorkspaceIsCleanedAfterAuthenticationFailure() {
        val root = Files.createTempDirectory("nebula-vault-workspace-failure").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("failure cleanup check") }
            val container = File(root, "nebula.nfault")
            val privateWork = File(root, "private-work").apply { mkdirs() }
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())

            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, File(root, "restored"), privateWork, "wrong-password".toCharArray())
            }.isFailure)

            assertTrue(privateWork.listFiles().orEmpty().isEmpty())
            assertFalse(File(root, "restored").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsOverlappingPrivateWorkspaceAndDestinationDirectories() {
        val root = Files.createTempDirectory("nebula-vault-overlapping-paths").toFile()
        try {
            val source = File(root, "sample.txt").apply { writeText("path validation") }
            val container = File(root, "nebula.nfault")
            NebulaVaultContainer.create(container, listOf(source), "password".toCharArray())
            val sharedRoot = File(root, "shared").apply { mkdirs() }
            val nestedWorkspace = File(sharedRoot, "private-work").apply { mkdirs() }
            val nestedDestination = File(sharedRoot, "destination").apply { mkdirs() }

            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, sharedRoot, nestedWorkspace, "password".toCharArray())
            }.isFailure)
            assertTrue(runCatching {
                NebulaVaultContainer.extract(container, nestedDestination, sharedRoot, "password".toCharArray())
            }.isFailure)
            assertTrue(sharedRoot.listFiles().orEmpty().all { it == nestedWorkspace || it == nestedDestination })
        } finally {
            root.deleteRecursively()
        }
    }
}
