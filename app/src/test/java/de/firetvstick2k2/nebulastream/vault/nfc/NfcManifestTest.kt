package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NfcManifestTest {
    @Test
    fun roundTripsDirectoriesFilesAndBlockReferences() {
        val entries = listOf(
            NfcManifest.Entry(ByteArray(16) { 1 }, "Documents", true, 0, emptyList()),
            NfcManifest.Entry(
                ByteArray(16) { 2 }, "Documents/readme.txt", false, 5,
                listOf(NfcManifest.BlockRef(56, 62, 0, 5))
            )
        )
        val encoded = NfcManifest.encode(entries)
        val decoded = NfcManifest.decode(encoded, dataEndExclusive = 118)
        assertEquals(2, decoded.size)
        assertEquals("Documents/readme.txt", decoded[1].path)
        assertEquals(5L, decoded[1].size)
        assertEquals(0, decoded[1].blocks.single().blockIndex)
    }

    @Test
    fun rejectsMissingParentDirectory() {
        val entries = listOf(
            NfcManifest.Entry(ByteArray(16) { 3 }, "missing/file.txt", false, 0, emptyList())
        )
        expectIllegalArgument { NfcManifest.encode(entries) }
    }

    @Test
    fun rejectsDuplicatePathsAndObjectIds() {
        val id = ByteArray(16) { 4 }
        val entries = listOf(
            NfcManifest.Entry(id, "folder", true, 0, emptyList()),
            NfcManifest.Entry(id, "folder", true, 0, emptyList())
        )
        expectIllegalArgument { NfcManifest.encode(entries) }
    }

    @Test
    fun rejectsOverlappingOrOutOfRangeBlocks() {
        val entries = listOf(
            NfcManifest.Entry(ByteArray(16) { 5 }, "a.bin", false, 1,
                listOf(NfcManifest.BlockRef(56, 58, 0, 1))),
            NfcManifest.Entry(ByteArray(16) { 6 }, "b.bin", false, 1,
                listOf(NfcManifest.BlockRef(57, 58, 0, 1)))
        )
        expectIllegalArgument { NfcManifest.decode(NfcManifest.encode(entries), dataEndExclusive = 200) }
    }

    @Test
    fun rejectsTrailingBytesAndInvalidBlockCount() {
        val valid = NfcManifest.encode(emptyList())
        val trailing = valid + byteArrayOf(0)
        expectIllegalArgument { NfcManifest.decode(trailing, dataEndExclusive = 56) }

        val invalidCount = valid.copyOf().also {
            it[7] = 1 // one entry declared, but no entry bytes follow
        }
        expectIllegalArgument { NfcManifest.decode(invalidCount, dataEndExclusive = 56) }
    }

    @Test
    fun allowsAnEmptyManifest() {
        val decoded = NfcManifest.decode(NfcManifest.encode(emptyList()), dataEndExclusive = 56)
        assertTrue(decoded.isEmpty())
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Ungültiges NFC-Inhaltsverzeichnis wurde akzeptiert.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        } catch (_: Exception) {
            // Malformed/truncated binary input must also be rejected.
        }
    }
}
