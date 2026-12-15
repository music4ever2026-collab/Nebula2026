package de.firetvstick2k2.nebulastream.vault.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class NfcFormatTest {
    @Test
    fun headerRoundTripsWithFixedV1Parameters() {
        val header = NfcFormat.Header(ByteArray(16) { it.toByte() }, ByteArray(16) { (it + 1).toByte() })
        val decoded = NfcFormat.decodeHeader(NfcFormat.encodeHeader(header))
        assertArrayEquals(header.containerId, decoded.containerId)
        assertArrayEquals(header.salt, decoded.salt)
        assertEquals(NfcCrypto.ARGON2_MEMORY_KIB, decoded.argonMemoryKiB)
    }

    @Test
    fun footerRoundTripsAndChecksActualFileLength() {
        val manifestOffset = NfcFormat.HEADER_BYTES.toLong() + 100L
        val manifestLength = 200L
        val total = manifestOffset + manifestLength + NfcFormat.FOOTER_BYTES
        val footer = NfcFormat.Footer(manifestOffset, manifestLength, total)
        val decoded = NfcFormat.decodeFooter(NfcFormat.encodeFooter(footer), total)
        assertEquals(manifestOffset, decoded.manifestOffset)
        assertEquals(manifestLength, decoded.manifestLength)
        assertEquals(total, decoded.totalLength)
    }

    @Test
    fun rejectsUnsupportedHeaderFlags() {
        val bytes = NfcFormat.encodeHeader(
            NfcFormat.Header(ByteArray(16), ByteArray(16))
        )
        bytes[7] = 1
        expectIllegalArgument { NfcFormat.decodeHeader(bytes) }
    }

    @Test
    fun rejectsFooterLengthMismatch() {
        val footer = NfcFormat.Footer(56, 20, 108)
        expectIllegalArgument { NfcFormat.decodeFooter(NfcFormat.encodeFooter(footer), 109) }
    }

    @Test
    fun validatesRelativePathsAndRejectsTraversal() {
        assertEquals("Pictures/holiday.jpg", NfcFormat.validateRelativePath("Pictures/holiday.jpg"))
        expectIllegalArgument { NfcFormat.validateRelativePath("../outside.txt") }
        expectIllegalArgument { NfcFormat.validateRelativePath("/absolute.txt") }
        expectIllegalArgument { NfcFormat.validateRelativePath("folder//file.txt") }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
            fail("Ungültige NFC-Daten wurden akzeptiert.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
