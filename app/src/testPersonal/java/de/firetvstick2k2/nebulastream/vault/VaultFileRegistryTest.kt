package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VaultFileRegistryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun metadataIsEncryptedAndSurvivesRegistryReopen() {
        val password = "registry-test-password".toCharArray()
        val (_, key) = VaultCryptoStore.create(password)
        password.fill('\u0000')
        try {
            val directory = temporaryFolder.newFolder("vault")
            val registry = VaultFileRegistry(directory, key)
            val entry = registry.register("Private-photo.jpg", "image/jpeg", 123_456L)

            assertTrue(entry.storageName.endsWith(".nvf"))
            assertNotEquals("Private-photo.jpg", entry.storageName)
            assertEquals(listOf(entry), VaultFileRegistry(directory, key).list())

            val encryptedFiles = directory.listFiles().orEmpty().filter { it.name.startsWith("index-") }
            assertTrue(encryptedFiles.isNotEmpty())
            encryptedFiles.forEach { file ->
                val raw = String(file.readBytes(), Charsets.ISO_8859_1)
                assertFalse(raw.contains("Private-photo.jpg"))
                assertFalse(raw.contains("image/jpeg"))
            }
            assertTrue(java.io.File(directory, "index.current").isFile)
        } finally {
            key.close()
        }
    }

    @Test
    fun registerAndRemovePublishNewEncryptedGenerations() {
        val password = "registry-mutation-password".toCharArray()
        val (_, key) = VaultCryptoStore.create(password)
        password.fill('\u0000')
        try {
            val directory = temporaryFolder.newFolder("vault-mutations")
            val registry = VaultFileRegistry(directory, key)
            val first = registry.register("first.txt", "text/plain", 10)
            val second = registry.register("second.bin", "application/octet-stream", 20)

            assertEquals(2, registry.list().size)
            assertNotNull(registry.remove(first.id))
            assertNull(registry.remove(first.id))
            assertEquals(listOf(second), registry.list())
            assertTrue(directory.listFiles().orEmpty().count { it.name.startsWith("index-") } >= 3)
        } finally {
            key.close()
        }
    }

    @Test
    fun invalidMetadataIsRejectedBeforeWriting() {
        val password = "registry-validation-password".toCharArray()
        val (_, key) = VaultCryptoStore.create(password)
        password.fill('\u0000')
        try {
            val registry = VaultFileRegistry(temporaryFolder.newFolder("vault-invalid"), key)
            val failure = runCatching { registry.register(" ", "image/png", 1) }.exceptionOrNull()
            assertNotNull(failure)
            assertTrue(registry.list().isEmpty())
        } finally {
            key.close()
        }
    }
}
