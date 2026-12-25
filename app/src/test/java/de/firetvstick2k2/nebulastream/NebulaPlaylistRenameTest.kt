package de.firetvstick2k2.nebulastream

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class NebulaPlaylistRenameTest {
    private val source = TvStreamSource("https://example.invalid/stream", "fixture")
    private val first = TvPlaylist("one", "First", listOf(TvChannel("Channel", "https://example.invalid/one", sources = listOf(source))))
    private val second = TvPlaylist("two", "Second", listOf(TvChannel("Other", "https://example.invalid/two")))
    private val snapshot = listOf(first, second)

    @Test fun renameNonActiveKeepsIdsOrderAndReferences() {
        val updated = renamePlaylistById(snapshot, "two", " Renamed ")!!
        assertSame(first, updated[0])
        assertSame(second.channels, updated[1].channels)
        assertEquals(listOf("one", "two"), updated.map { it.id })
        assertEquals("Renamed", updated[1].name)
        assertEquals(first.channels, updated[0].channels)
    }

    @Test fun duplicateInvalidAndMissingTargetAreRejected() {
        assertNull(renamePlaylistById(snapshot, "two", " FIRST "))
        assertNull(renamePlaylistById(snapshot, "two", " "))
        assertNull(renamePlaylistById(snapshot, "two", "x".repeat(101)))
        assertNull(renamePlaylistById(snapshot, "two", "a\u0000b"))
        assertNull(renamePlaylistById(snapshot, "missing", "Valid"))
        assertNull(renamePlaylistById(snapshot + second, "two", "Valid"))
    }

    @Test fun sameNameIsNoOpAndOwnCaseChangeAllowed() {
        assertSame(snapshot, renamePlaylistById(snapshot, "one", "First"))
        assertEquals("FIRST", renamePlaylistById(snapshot, "one", "FIRST")!![0].name)
    }

    private val json = """[{"id":"one","name":"First","channels":[{"url":"https://example.invalid/one","sources":[{"uri":"x"}]}],"unknown":{"flag":true}},{"id":"two","name":"Second","channels":[{"url":"https://example.invalid/two","tvgType":"radio"}],"custom":42}]"""
    @Test fun jsonOnlyNameChangesAndUnknownFieldsSurvive() {
        val before = JSONArray(json)
        val after = JSONArray(patchPlaylistNameJson(json, snapshot, "two", "New")!!)
        assertEquals(before.getJSONObject(0).toString(), after.getJSONObject(0).toString())
        assertEquals("New", after.getJSONObject(1).getString("name"))
        assertEquals(before.getJSONObject(1).getJSONArray("channels").toString(), after.getJSONObject(1).getJSONArray("channels").toString())
        assertEquals(42, after.getJSONObject(1).getInt("custom"))
    }
    @Test fun corruptOrStaleJsonNotOverwritten() {
        assertNull(patchPlaylistNameJson("broken", snapshot, "two", "New"))
        assertNull(patchPlaylistNameJson(json.replace("Second", "Changed elsewhere"), snapshot, "two", "New"))
        assertNull(patchPlaylistNameJson(json.replace("two", "one"), snapshot, "two", "New"))
        assertNull(patchPlaylistNameJson(json, snapshot.dropLast(1), "one", "New"))
    }
}
