package de.firetvstick2k2.nebulastream

import java.io.OutputStream

// Extended M3U is portable between Android, Windows and other players.
// Export the stored stream URLs, not the original import address.
internal fun m3uMetadataComma(line: String): Int {
    var quoted = false
    for (i in line.indices) {
        if (line[i] == '"') quoted = !quoted
        if (!quoted && line[i] == ',') return i
    }
    return -1
}

internal fun m3uExportFileName(name: String): String {
    val safe = name.map { if (it.isISOControl() || it in "\\/:*?\"<>|") '_' else it }
        .joinToString("").trim().trim('.').take(80).ifBlank { "playlist" }
    return "$safe.m3u"
}

internal fun writeM3u(playlist: TvPlaylist, output: OutputStream) {
    var total = 0L
    var count = 0
    fun line(value: String) {
        require(value.length <= 64 * 1024)
        val bytes = (value + "\n").toByteArray(Charsets.UTF_8)
        total += bytes.size
        require(total <= 64L * 1024 * 1024)
        output.write(bytes)
    }
    fun clean(value: String) = value.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()
    fun attr(value: String) = clean(value).replace('"', '\'')
    require(playlist.channels.isNotEmpty())
    line("#EXTM3U")
    for (channel in playlist.channels) {
        val urls = (sequenceOf(channel.streamUrl) + channel.sources.asSequence().map { it.url }).distinct()
        val title = clean(channel.name).ifBlank { "Unknown" }
        val metadata = "#EXTINF:-1 tvg-id=\"${attr(channel.tvgId)}\" tvg-logo=\"${attr(channel.logo)}\" group-title=\"${attr(channel.group)}\" tvg-type=\"${attr(channel.tvgType)}\",$title"
        for (url in urls) {
            require(url.isNotBlank() && url == url.trim() && url.none { it.isISOControl() })
            require(listOf("http://", "https://", "rtsp://").any { url.startsWith(it, true) })
            require(++count <= 100000)
            line(metadata)
            line(url)
        }
    }
}
