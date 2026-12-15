package de.firetvstick2k2.nebulastream.vault.nfc

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID

/** SAF replacement using a staged container and a verified recovery copy. */
internal object NfcSafContainerStore {
    private const val MIME_TYPE = "application/octet-stream"
    private const val BUFFER_SIZE = 64 * 1024

    class ReplacementException(
        message: String,
        val recoveryDocument: Uri? = null,
        cause: Throwable? = null
    ) : IOException(message, cause)

    fun createOrReplace(
        resolver: ContentResolver,
        parentDocumentUri: Uri,
        existingDocumentUri: Uri?,
        displayName: String,
        source: Path,
        password: CharArray,
        cacheDirectory: Path
    ): Uri {
        require(displayName.isNotBlank() && displayName != "." && displayName != "..")
        require(Files.isRegularFile(source) && Files.size(source) <= NfcFormat.MAX_CONTAINER_BYTES)
        require(Files.isDirectory(cacheDirectory))
        verifyLocalContainer(source, password)

        val token = UUID.randomUUID().toString()
        val pendingName = ".$displayName.$token.pending"
        val backupName = ".$displayName.$token.backup"
        val sourceHash = sha256(source)
        var pending: Uri? = null
        var backup: Uri? = null
        var committed = false
        var originalRemoved = false

        try {
            val pendingDocument = createDocument(resolver, parentDocumentUri, pendingName)
            pending = pendingDocument
            copyFileToDocument(source, pendingDocument, resolver)
            verifyDocument(resolver, pendingDocument, cacheDirectory, password, sourceHash)

            if (existingDocumentUri == null) {
                val result = finalizePending(resolver, parentDocumentUri, pendingDocument, displayName)
                verifyDocument(resolver, result, cacheDirectory, password, sourceHash)
                committed = true
                return result
            }

            val originalHash = sha256(resolver, existingDocumentUri)
            val backupDocument = createDocument(resolver, parentDocumentUri, backupName)
            backup = backupDocument
            copyDocument(resolver, existingDocumentUri, backupDocument)
            if (!MessageDigest.isEqual(originalHash, sha256(resolver, backupDocument))) {
                throw ReplacementException("Die Sicherung des Originals konnte nicht verifiziert werden.", backupDocument)
            }

            val removed = try {
                DocumentsContract.deleteDocument(resolver, existingDocumentUri)
            } catch (failure: Throwable) {
                // The provider may have completed the delete before reporting an error.
                originalRemoved = true
                throw failure
            }
            if (!removed) {
                val originalStillMatches = try {
                    MessageDigest.isEqual(originalHash, sha256(resolver, existingDocumentUri))
                } catch (_: Throwable) {
                    false
                }
                originalRemoved = !originalStillMatches
                throw ReplacementException(
                    if (originalStillMatches) "Das Original konnte nicht entfernt werden; es ist weiterhin unverändert."
                    else "Der Speicheranbieter meldet einen unklaren Löschstatus. Die Sicherung bleibt erhalten.",
                    if (originalRemoved) backupDocument else null
                )
            }
            originalRemoved = true

            val result = try {
                finalizePending(resolver, parentDocumentUri, pendingDocument, displayName)
            } catch (failure: Throwable) {
                restore(resolver, parentDocumentUri, backupDocument, displayName, originalHash)
                originalRemoved = false
                throw ReplacementException("Finalisierung fehlgeschlagen; das Original wurde wiederhergestellt.", cause = failure)
            }

            try {
                verifyDocument(resolver, result, cacheDirectory, password, sourceHash)
            } catch (failure: Throwable) {
                deleteQuietly(resolver, result)
                restore(resolver, parentDocumentUri, backupDocument, displayName, originalHash)
                originalRemoved = false
                throw ReplacementException("Abschlussprüfung fehlgeschlagen; das Original wurde wiederhergestellt.", cause = failure)
            }

            committed = true
            deleteQuietly(resolver, backupDocument)
            backup = null
            return result
        } catch (failure: ReplacementException) {
            throw failure
        } catch (failure: Throwable) {
            val recovery = backup
            if (originalRemoved && recovery != null) {
                try {
                    val oldHash = sha256(resolver, recovery)
                    restore(resolver, parentDocumentUri, recovery, displayName, oldHash)
                    originalRemoved = false
                } catch (restoreFailure: Throwable) {
                    throw ReplacementException(
                        "Wiederherstellung fehlgeschlagen. Die Sicherung muss erhalten bleiben.",
                        recovery,
                        restoreFailure
                    )
                }
            }
            throw ReplacementException(
                "Die NFC-Ersetzung wurde abgebrochen.",
                if (originalRemoved) recovery else null,
                failure
            )
        } finally {
            pending?.let { deleteQuietly(resolver, it) }
            if (committed || !originalRemoved) backup?.let { deleteQuietly(resolver, it) }
        }
    }

    private fun finalizePending(resolver: ContentResolver, parent: Uri, pending: Uri, name: String): Uri {
        // Always copy into a distinct final document. This keeps the pending URI
        // valid for deterministic cleanup even on providers that rewrite document IDs.
        val finalDocument = createDocument(resolver, parent, name)
        try {
            copyDocument(resolver, pending, finalDocument)
            return finalDocument
        } catch (failure: Throwable) {
            deleteQuietly(resolver, finalDocument)
            throw failure
        }
    }

    private fun restore(resolver: ContentResolver, parent: Uri, backup: Uri, name: String, expectedHash: ByteArray) {
        val restored = createDocument(resolver, parent, name)
        try {
            copyDocument(resolver, backup, restored)
            if (!MessageDigest.isEqual(expectedHash, sha256(resolver, restored))) {
                throw IOException("Die wiederhergestellte Sicherung ist unvollständig.")
            }
        } catch (failure: Throwable) {
            deleteQuietly(resolver, restored)
            throw ReplacementException(
                "Wiederherstellung fehlgeschlagen; die Sicherung bleibt erhalten.",
                backup,
                failure
            )
        }
    }

    private fun verifyLocalContainer(path: Path, password: CharArray) {
        FileChannel.open(path, StandardOpenOption.READ).use { channel ->
            NfcContainer.open(channel, password).use { reader ->
                reader.entries.forEach { if (!it.directory) reader.extract(it.path, DISCARD_OUTPUT) }
            }
        }
    }

    private fun verifyDocument(
        resolver: ContentResolver,
        uri: Uri,
        cacheDirectory: Path,
        password: CharArray,
        expectedHash: ByteArray
    ) {
        val staged = Files.createTempFile(cacheDirectory, "nfc-saf-check-", ".nfc")
        try {
            resolver.openInputStream(uri)?.use { input ->
                Files.newOutputStream(staged, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING).use { output ->
                    input.copyTo(output, BUFFER_SIZE)
                }
            } ?: throw IOException("SAF-Dokument ist nicht lesbar.")
            if (!MessageDigest.isEqual(expectedHash, sha256(staged))) {
                throw IOException("SAF-Kopie stimmt nicht mit der geprüften Quelldatei überein.")
            }
            verifyLocalContainer(staged, password)
        } finally {
            Files.deleteIfExists(staged)
        }
    }

    private fun createDocument(resolver: ContentResolver, parent: Uri, name: String): Uri =
        DocumentsContract.createDocument(resolver, parent, MIME_TYPE, name)
            ?: throw IOException("SAF-Dokument konnte nicht angelegt werden: $name")

    private fun copyFileToDocument(source: Path, target: Uri, resolver: ContentResolver) {
        Files.newInputStream(source).use { input ->
            resolver.openOutputStream(target, "w")?.use { output -> input.copyTo(output, BUFFER_SIZE) }
                ?: throw IOException("SAF-Schreibstrom fehlt.")
        }
    }

    private fun copyDocument(resolver: ContentResolver, source: Uri, target: Uri) {
        resolver.openInputStream(source)?.use { input ->
            resolver.openOutputStream(target, "w")?.use { output -> input.copyTo(output, BUFFER_SIZE) }
                ?: throw IOException("SAF-Schreibstrom fehlt.")
        } ?: throw IOException("SAF-Lesestrom fehlt.")
    }

    private fun sha256(path: Path): ByteArray =
        Files.newInputStream(path).use { digest(it) }

    private fun sha256(resolver: ContentResolver, uri: Uri): ByteArray =
        resolver.openInputStream(uri)?.use { digest(it) } ?: throw IOException("SAF-Dokument ist nicht lesbar.")

    private fun digest(input: InputStream): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count > 0) hash.update(buffer, 0, count)
        }
        buffer.fill(0)
        return hash.digest()
    }

    private fun deleteQuietly(resolver: ContentResolver, uri: Uri) {
        try { DocumentsContract.deleteDocument(resolver, uri) } catch (_: Exception) { }
    }

    private val DISCARD_OUTPUT = object : OutputStream() {
        override fun write(value: Int) = Unit
        override fun write(buffer: ByteArray, offset: Int, length: Int) = Unit
    }
}
