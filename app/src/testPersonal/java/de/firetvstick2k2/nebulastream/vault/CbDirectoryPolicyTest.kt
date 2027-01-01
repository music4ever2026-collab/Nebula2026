package de.firetvstick2k2.nebulastream.vault

import org.junit.Test
import org.junit.Assert.*

class CbDirectoryPolicyTest {
    @Test fun followsPagesBeyondFirstEvenWhenShort() {
        val first = CbTagCatalog().append(listOf(CbTag("alpha"), CbTag("charlie")))
        assertTrue(first.hasMore); assertEquals(2, first.nextPage)
        val second = first.append(listOf(CbTag("delta"), CbTag("zulu")))
        assertEquals(listOf("alpha", "charlie", "delta", "zulu"), second.entries.map { it.name })
        assertEquals(3, second.nextPage); assertTrue(second.hasMore)
    }
    @Test fun repeatedOrEmptyPageTerminates() {
        val first = CbTagCatalog().append(listOf(CbTag("Alpha", 2)))
        assertFalse(first.append(listOf(CbTag("alpha", 9))).hasMore)
        assertFalse(first.append(emptyList()).hasMore)
    }
    @Test fun mergesDistinctNamesAndFiltersCaseInsensitively() {
        val page = CbTagCatalog().append(listOf(CbTag("ZULU"), CbTag("#alpha"), CbTag("ALPHA"), CbTag("bad\nname")))
        assertEquals(listOf("alpha", "ZULU"), page.entries.map { it.name })
        assertEquals(listOf("ZULU"), page.matching("#zu").map { it.name })
    }
    @Test fun alphabetGroupsAndFetchHint(){
        val page = CbTagCatalog().append(listOf(CbTag("charlie"), CbTag("Cherry"), CbTag("delta"), CbTag("7days")))
        assertEquals(listOf("charlie", "Cherry"), page.matching("", "C").map { it.name })
        assertEquals(listOf("Cherry"), page.matching("err", "C").map { it.name })
        assertEquals(listOf("7days"), page.matching("", "#").map { it.name })
        assertTrue(page.pastLetter("C")); assertFalse(page.pastLetter("Z")); assertFalse(page.pastLetter("#"))
    }
    @Test fun explicitPageCap() {
        val last = CbTagCatalog(nextPage = CbTagCatalog.MAX_PAGES).append(listOf(CbTag("omega")))
        assertTrue(last.capped); assertFalse(last.hasMore)
        assertEquals(last, last.append(listOf(CbTag("unused"))))
    }
    @Test fun favoritesRoundTripAndCaseInsensitiveToggle() {
        val a = CbFavoriteIds.toggle(emptyList(), "sample_room")
        val b = CbFavoriteIds.toggle(a, "another-room")
        assertEquals(listOf("another-room", "sample_room"), CbFavoriteIds.decode(CbFavoriteIds.encode(b)))
        assertEquals(listOf("another-room"), CbFavoriteIds.toggle(b, "SAMPLE_ROOM"))
        assertTrue(CbFavoriteIds.contains(b, "Another-Room"))
    }
    @Test fun noUrlsOrControlCharactersPersist() {
        listOf("https://example.org/a", "user?token=a", "a\nb", "", "../room").forEach {
            assertFalse(CbFavoriteIds.valid(it))
            assertTrue(runCatching { CbFavoriteIds.toggle(emptyList(), it) }.isFailure)
        }
    }
    @Test fun corruptOrDuplicateFileFailsClosed() {
        assertTrue(runCatching { CbFavoriteIds.decode("broken\n".toByteArray()) }.isFailure)
        assertTrue(runCatching { CbFavoriteIds.decode("CB_FAVORITES_V1\nRoom\nroom\n".toByteArray()) }.isFailure)
        assertEquals(emptyList<String>(), CbFavoriteIds.decode(CbFavoriteIds.encode(emptyList())))
    }
    @Test fun boundedFavorites() {
        val full = List(CbFavoriteIds.MAX_COUNT) { "room_$it" }
        assertTrue(runCatching { CbFavoriteIds.toggle(full, "other") }.isFailure)
        assertEquals(CbFavoriteIds.MAX_COUNT - 1, CbFavoriteIds.toggle(full, "room_0").size)
    }
}
