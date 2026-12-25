package de.firetvstick2k2.nebulastream.vault

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class PrivateM3uStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val one = PrivateM3uChannel("One", "https://example.invalid/stream?token=fixture%2B1", "Group")
    private val two = PrivateM3uChannel("Two", "http://example.invalid/other")

    @Test fun parserKeepsSignedUrlAndQuotedGroups() {
        val text = "\uFEFF#EXTM3U\n#EXTINF:-1 group-title=\"Group, A\",One\n${one.url}\n#EXTINF:-1,Two\n${two.url}\n${one.url}\n"
        assertEquals(listOf(one.copy(group = "Group, A"), two), PrivateM3u.parse(text))
    }

    @Test fun nonHttpAndUserInfoRejected() {
        assertFalse(PrivateM3u.validUrl("file:///example.mp4"))
        assertFalse(PrivateM3u.validUrl("https://user:pass@example.invalid/video"))
        assertFalse(PrivateM3u.validUrl("https://"))
        assertFalse(PrivateM3u.validUrl("https://example.invalid:99999/video"))
        assertFalse(PrivateM3u.validUrl("https://example.invalid/a b"))
        assertThrows(IllegalArgumentException::class.java) {
            PrivateM3u.parse("file:///x\njavascript:alert(1)\ncontent://provider/item\nsegment.ts")
        }
    }

    @Test fun remoteRelativeReferencesOnlyResolveNormally() {
        val result = PrivateM3u.parse("#EXTINF:-1,Next\n../video.m3u8?x=abc%2F123\nfile:///bad", "https://example.invalid/lists/one.m3u")
        assertEquals("https://example.invalid/video.m3u8?x=abc%2F123", result.single().url)
    }

    @Test fun hlsManifestIsOneStreamNotSegments() {
        val content = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\nchunk-a.ts\n#EXTINF:6,\nchunk-b.ts"
        val base = "https://example.invalid/hls/index.m3u8?token=test"
        assertEquals(listOf(PrivateM3uChannel("HLS test", base, hls = true)), PrivateM3u.parse(content, base, "HLS test"))
        assertThrows(IllegalArgumentException::class.java) { PrivateM3u.parse(content) }
    }

    @Test fun boundedInputAndChannelsCancel() {
        assertThrows(IllegalArgumentException::class.java) {
            PrivateM3u.readText(ByteArrayInputStream(ByteArray(PrivateM3u.MAX_INPUT + 1)))
        }
        assertThrows(IllegalStateException::class.java) {
            PrivateM3u.readText(ByteArrayInputStream(byteArrayOf(1))) { true }
        }
        val text = (0..PrivateM3u.MAX_CHANNELS).joinToString("\n") { "https://example.invalid/$it" }
        assertThrows(IllegalArgumentException::class.java) { PrivateM3u.parse(text) }
    }

    @Test fun storedListRenamePreservesChannelsAndAnotherList() {
        val root = folder.newFolder()
        val store = PrivateM3uStore(root)
        val a = store.add("First", listOf(one)); val b = store.add("Second", listOf(two))
        store.rename(b.id, "Renamed")
        val reopened = PrivateM3uStore(root)
        assertEquals(listOf(a, b.copy(name = "Renamed")), reopened.lists())
        assertEquals(listOf(one), reopened.channels(a.id))
        assertEquals(listOf(two), reopened.channels(b.id))
        assertThrows(IllegalArgumentException::class.java) { reopened.rename(b.id, "FIRST") }
    }

    @Test fun hlsTypeSurvivesPersistence() {
        val root = folder.newFolder()
        val hls = one.copy(hls = true)
        val store = PrivateM3uStore(root)
        val list = store.add("HLS manifest", listOf(hls))
        assertEquals(listOf(hls), PrivateM3uStore(root).channels(list.id))
    }

    @Test fun removeOnlySelectedPrivateList() {
        val root = folder.newFolder()
        val untouched = File(root, "unrelated.txt").apply { writeText("fixture") }
        val store = PrivateM3uStore(root)
        val a = store.add("First", listOf(one)); val b = store.add("Second", listOf(two))
        store.remove(a.id)
        assertFalse(File(root, "${a.id}.json").exists())
        assertTrue(File(root, "${b.id}.json").exists())
        assertEquals("fixture", untouched.readText())
        assertEquals(listOf(b), PrivateM3uStore(root).lists())
    }

    @Test fun cancellationAndCorruptIndexDoNotOverwrite() {
        val root = folder.newFolder()
        val store = PrivateM3uStore(root)
        val a = store.add("First", listOf(one))
        val index = File(root, "index.json")
        val before = index.readBytes()
        assertThrows(IllegalStateException::class.java) { store.add("Second", listOf(two)) { true } }
        assertArrayEquals(before, index.readBytes())
        assertEquals(listOf(a), store.lists())
        index.writeText("broken")
        assertThrows(Exception::class.java) { PrivateM3uStore(root) }
        assertEquals("broken", index.readText())
    }
}
