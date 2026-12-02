package de.firetvstick2k2.nebulastream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesChannelMetadataAndHlsUrls() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="DasErste.de" tvg-logo="https://example.com/ard.png" group-title="Vollprogramm",Das Erste HD
            https://example.com/ard/master.m3u8
            #EXTINF:-1 group-title="Nachrichten",phoenix HD
            https://example.com/phoenix/live.m3u8
        """.trimIndent()

        val channels = parseM3u(playlist)

        assertEquals(2, channels.size)
        assertEquals("Das Erste HD", channels[0].name)
        assertEquals("Vollprogramm", channels[0].group)
        assertEquals("DasErste.de", channels[0].tvgId)
        assertEquals("https://example.com/ard.png", channels[0].logo)
        assertTrue(channels[0].streamUrl.endsWith(".m3u8"))
        assertEquals("phoenix HD", channels[1].name)
        assertEquals("Nachrichten", channels[1].group)
    }

    @Test
    fun supportsUtf8NamesAndExtGroup() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1,KiKA
            #EXTGRP:Kinder / Jugend
            https://example.com/kika/index.m3u8
        """.trimIndent()

        val channel = parseM3u(playlist).single()

        assertEquals("KiKA", channel.name)
        assertEquals("Kinder / Jugend", channel.group)
    }

    @Test
    fun acceptsHttpAndRtspStreams() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1,HTTP
            http://example.com/live
            #EXTINF:-1,RTSP
            rtsp://example.com/live
        """.trimIndent()

        assertEquals(2, parseM3u(playlist).size)
    }

    @Test
    fun rejectsMissingM3uHeader() {
        try {
            parseM3u("#EXTINF:-1,Channel\nhttps://example.com/live.m3u8")
            fail("Expected invalid playlist to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("#EXTM3U"))
        }
    }

    @Test
    fun rejectsPlaylistWithoutStreamEntries() {
        try {
            parseM3u("#EXTM3U\n#EXTINF:-1,Channel")
            fail("Expected empty playlist to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("keine lesbaren Sender"))
        }
    }
}
