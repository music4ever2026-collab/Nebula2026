package de.firetvstick2k2.nebulastream

import org.junit.Assert.*
import org.junit.Test

class EpgFallbackTest {
    private fun show(start: Long, end: Long, id: String = "ZDF.de") =
        EpgProgramme(id, "Test", "", "", start, end)

    @Test fun preservesPrimaryAndOnlyAddsNonOverlappingRows() {
        val primary = show(20, 40)
        val rows = supplementEpg(listOf(primary), listOf(
            show(10, 30), show(20, 40), show(5, 20), show(40, 50), show(40, 50)))
        assertEquals(listOf(show(5, 20), primary, show(40, 50)), rows)
    }

    @Test fun findsEmptyAndPartiallyCoveredChannels() {
        val ids = setOf("ZDF.de", "575368")
        assertEquals(ids, epgGaps(ids, listOf(show(1, EPG_HOUR)), 1))
        assertEquals(setOf("575368"), epgGaps(ids, listOf(show(1, 6 * EPG_HOUR)), 1))
    }

    @Test fun avoidsLanguageAndRegionalSubstitution() {
        val ids = setOf("575368", "ZDF.de", "DW.de")
        assertEquals("575368", epgAlternateIds(ids, true)["PULS24.at"])
        assertEquals("ZDF.de", epgAlternateIds(ids, false)["ZDF.de@HD"])
        assertNull(epgAlternateIds(ids, false)["DW.de@English"])
        assertNull(epgAlternateIds(ids, false)["ZDF.at"])
    }
}
