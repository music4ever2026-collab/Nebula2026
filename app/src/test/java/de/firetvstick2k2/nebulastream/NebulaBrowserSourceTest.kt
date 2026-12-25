package de.firetvstick2k2.nebulastream

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class NebulaBrowserSourceTest {
    private fun encoded(text: String, truncated: Boolean = false): String =
        JSONObject.quote(JSONObject().put("html", text).put("truncated", truncated).toString())

    @Test fun onlyOrdinaryLoadedWebSchemesEligible() {
        assertTrue(BrowserSourcePolicy.eligible("https://example.invalid/path"))
        assertTrue(BrowserSourcePolicy.eligible("http://example.invalid"))
        listOf(null, "about:blank", "data:text/html,test", "file:///test", "content://x", "javascript:test").forEach {
            assertFalse(BrowserSourcePolicy.eligible(it))
        }
    }

    @Test fun decodesWebViewJsonStringAndRetainsOnlyDomPayload() {
        val html = "<html><body>ä &amp; ☀</body></html>"
        val snapshot = BrowserSourcePolicy.decode(encoded(html), "Fixture", 23L)!!
        assertEquals(html, snapshot.text); assertEquals(23L, snapshot.epoch); assertFalse(snapshot.truncated)
        assertTrue(BrowserSourcePolicy.decode(encoded(html, true), "Fixture", 24L)!!.truncated)
    }

    @Test fun invalidEmptyAndOverLimitPayloadRejected() {
        assertNull(BrowserSourcePolicy.decode(null, "", 1))
        assertNull(BrowserSourcePolicy.decode("null", "", 1))
        assertNull(BrowserSourcePolicy.decode(encoded(""), "", 1))
        assertNull(BrowserSourcePolicy.decode(encoded("x".repeat(BrowserSourcePolicy.MAX_CHARS + 1)), "", 1))
    }

    @Test fun paginationDoesNotSplitSurrogatePairOrDuplicateCharacters() {
        val pair = String(Character.toChars(0x1f642))
        val text = "a".repeat(BrowserSourcePolicy.PAGE_CHARS - 1) + pair + "abc"
        assertEquals(2, BrowserSourcePolicy.pageCount(text))
        assertEquals(text, BrowserSourcePolicy.page(text, 0) + BrowserSourcePolicy.page(text, 1))
        assertTrue(BrowserSourcePolicy.page(text, 0).endsWith(pair))
        val lastPair = "a".repeat(BrowserSourcePolicy.PAGE_CHARS - 1) + pair
        assertEquals(1, BrowserSourcePolicy.pageCount(lastPair))
        assertEquals(lastPair, BrowserSourcePolicy.page(lastPair, 0))
    }

    @Test fun truncatedDanglingHighSurrogateAndFilenameMarked() {
        val snapshot = BrowserSourcePolicy.decode(encoded("ok" + '\uD83D', true), "a/b: test", 1)!!
        assertEquals("ok", snapshot.text)
        assertTrue(snapshot.truncated)
        val filename = BrowserSourcePolicy.filename(snapshot, Date(0))
        assertFalse(filename.contains('/')); assertFalse(filename.contains(':'))
        assertTrue(filename.endsWith("_excerpt.txt"))
    }

    @Test fun readScriptHasBoundedTopLevelSerializationWithoutExternalRequests() {
        val script = BrowserSourcePolicy.readDomScript
        assertTrue(script.contains("cap = 524288"))
        assertTrue(script.contains("visited > 50000"))
        assertTrue(script.contains("window.top !== window"))
        assertFalse(script.contains("contentDocument"))
        assertFalse(script.contains("document.cookie"))
        assertFalse(script.contains("fetch("))
        assertFalse(script.contains("XMLHttpRequest"))
        assertFalse(script.contains("localStorage"))
    }
}
