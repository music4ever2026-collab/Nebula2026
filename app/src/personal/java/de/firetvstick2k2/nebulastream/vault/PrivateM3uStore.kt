package de.firetvstick2k2.nebulastream.vault

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.util.UUID

internal data class PrivateM3uChannel(val title: String, val url: String, val group: String = "", val hls: Boolean = false)
internal data class PrivateM3uList(val id: String, val name: String, val count: Int)

// This source set is compiled only into Personal; no public library access.
// Nothing in this core opens streams, sends requests or writes playback history.
internal object PrivateM3u {
    const val MAX_INPUT = 8 * 1024 * 1024
    const val MAX_LIST_BYTES = 16 * 1024 * 1024
    const val MAX_CHANNELS = 10_000
    const val MAX_LISTS = 50
    const val MAX_URL = 4096
    private val groupPattern = Regex("""(?:^|\s)group-title\s*=\s*"([^"]*)""" , RegexOption.IGNORE_CASE)

    fun validName(name: String) = name.isNotBlank() && name.length <= 100 && name.none { Character.isISOControl(it) }
    fun validUrl(raw: String): Boolean {
        if (raw.length !in 1..MAX_URL || raw.any { Character.isISOControl(it) || it.isWhitespace() }) return false
        return runCatching {
            val parsed = URI(raw)
            (parsed.scheme.equals("http", true) || parsed.scheme.equals("https", true)) &&
                !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null &&
                (parsed.port == -1 || parsed.port in 1..65535)
        }.getOrDefault(false)
    }

    private fun clean(value: String, limit: Int) =
        value.filterNot { Character.isISOControl(it) }.trim().take(limit)
    fun validChannel(channel: PrivateM3uChannel) =
        channel.title.isNotBlank() && channel.title.length <= 180 && channel.title.none { Character.isISOControl(it) } &&
            channel.group.length <= 100 && channel.group.none { Character.isISOControl(it) } && validUrl(channel.url)

    private fun resolve(raw: String, base: String?): String? {
        // Leave absolute URLs byte-for-byte unchanged, including signed
        // queries. Only ordinary relative references of a remote list resolve.
        if (validUrl(raw)) return raw
        if (base == null || !validUrl(base)) return null
        return runCatching {
            val uri = URI(raw)
            if (uri.isAbsolute) return@runCatching null
            val resolved = URI(base).resolve(uri).toString()
            if (URI(base).scheme.equals("https", true) && !URI(resolved).scheme.equals("https", true)) return@runCatching null
            resolved.takeIf(::validUrl)
        }.getOrNull()
    }

    fun readText(input: InputStream, cancelled: () -> Boolean = { false }): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            check(!cancelled()) { "Cancelled." }
            val n = input.read(buffer)
            if (n < 0) break
            check(n > 0)
            require(out.size() + n <= MAX_INPUT) { "Playlist limit." }
            out.write(buffer, 0, n)
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    fun parse(text: String, base: String? = null, name: String = "M3U"): List<PrivateM3uChannel> {
        require(text.length <= MAX_INPUT && (base == null || validUrl(base)))
        val lines = text.removePrefix("\uFEFF").lineSequence()
        // HLS segment or rendition URLs are not individual TV channels.
        // Remote HLS is opened by its original manifest URI; local manifest
        // with no authorized remote base cannot be safely represented.
        val hls = lines.any { line ->
            val t = line.trim()
            t.startsWith("#EXT-X-TARGETDURATION", true) || t.startsWith("#EXT-X-STREAM-INF", true) ||
                t.startsWith("#EXT-X-MEDIA-SEQUENCE", true) || t.startsWith("#EXT-X-I-FRAME-STREAM-INF", true) ||
                t.startsWith("#EXT-X-MAP", true)
        }
        if (hls) {
            require(base != null) { "Remote HLS manifest required." }
            return listOf(PrivateM3uChannel(clean(name, 180).ifBlank { "HLS" }, base, hls = true))
        }
        val result = ArrayList<PrivateM3uChannel>()
        val seen = HashSet<String>()
        var title = ""; var group = ""
        text.removePrefix("\uFEFF").lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("#EXTINF:", true)) {
                // Comma outside quoted attributes starts the display title.
                var quoted = false
                var comma = -1
                for (i in trimmed.indices) {
                    if (trimmed[i] == '"') quoted = !quoted
                    if (trimmed[i] == ',' && !quoted) { comma = i; break }
                }
                val header = if (comma >= 0) trimmed.substring(0, comma) else trimmed
                title = if (comma >= 0) clean(trimmed.substring(comma + 1), 180) else ""
                group = clean(groupPattern.find(header)?.groupValues?.getOrNull(1).orEmpty(), 100)
            } else if (trimmed.isNotBlank() && !trimmed.startsWith("#")) {
                val url = resolve(trimmed, base)
                if (url != null && seen.add(url)) {
                    require(result.size < MAX_CHANNELS) { "Channel limit." }
                    // Never derive a title from a URL/query (which may be secret).
                    result += PrivateM3uChannel(title.ifBlank { "Stream ${result.size + 1}" }, url, group)
                }
                title = ""; group = ""
            }
        }
        require(result.isNotEmpty()) { "No valid streams." }
        return result
    }
}

internal class PrivateM3uStore(private val root: File) {
    private val index = File(root, "index.json")
    private var lists: List<PrivateM3uList>
    init {
        check(root.isDirectory || root.mkdirs())
        check(Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS))
        lists = if (index.exists()) readIndex() else emptyList()
    }
    private fun validId(id: String) = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
    private fun validIndex(value: List<PrivateM3uList>) =
        value.size <= PrivateM3u.MAX_LISTS && value.map { it.id }.toSet().size == value.size &&
            value.map { it.name.lowercase(java.util.Locale.ROOT) }.toSet().size == value.size &&
            value.all { validId(it.id) && PrivateM3u.validName(it.name) && it.count in 1..PrivateM3u.MAX_CHANNELS }

    private fun readBounded(file: File, cap: Int): ByteArray {
        check(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
        val size = file.length()
        require(size in 1..cap.toLong())
        return FileInputStream(file).use { stream ->
            val bytes = ByteArray(size.toInt())
            var at = 0
            while (at < bytes.size) {
                val n = stream.read(bytes, at, bytes.size - at)
                require(n > 0); at += n
            }
            require(stream.read() == -1)
            bytes
        }
    }

    private fun readIndex(): List<PrivateM3uList> {
        val data = JSONObject(readBounded(index, 128 * 1024).toString(Charsets.UTF_8))
        require(data.getInt("version") == 1)
        val a = data.getJSONArray("lists")
        require(a.length() <= PrivateM3u.MAX_LISTS)
        return List(a.length()) { i ->
            a.getJSONObject(i).let { PrivateM3uList(it.getString("id"), it.getString("name"), it.getInt("count")) }
        }.also { require(validIndex(it)) }
    }

    private fun atomic(file: File, data: ByteArray, cap: Int, cancelled: () -> Boolean = { false }) {
        require(data.size in 1..cap)
        check(!cancelled())
        check(Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS))
        if (file.exists()) require(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
        val tmp = File.createTempFile("private-list-", ".tmp", root)
        try {
            FileOutputStream(tmp).use { out -> out.write(data); out.fd.sync() }
            check(!cancelled())
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { tmp.delete() }
    }

    private fun saveIndex(value: List<PrivateM3uList>, cancelled: () -> Boolean = { false }) {
        require(validIndex(value))
        val json = JSONObject().put("version", 1).put("lists", JSONArray(value.map {
            JSONObject().put("id", it.id).put("name", it.name).put("count", it.count)
        })).toString()
        atomic(index, json.toByteArray(Charsets.UTF_8), 128 * 1024, cancelled)
        lists = value
    }

    @Synchronized fun lists(): List<PrivateM3uList> = lists.toList()

    @Synchronized fun channels(id: String): List<PrivateM3uChannel> {
        val meta = lists.single { it.id == id }
        val array = JSONArray(readBounded(File(root, "$id.json"), PrivateM3u.MAX_LIST_BYTES).toString(Charsets.UTF_8))
        require(array.length() == meta.count && array.length() <= PrivateM3u.MAX_CHANNELS)
        return List(array.length()) { i ->
            val c = array.getJSONObject(i)
            PrivateM3uChannel(c.getString("title"), c.getString("url"), c.getString("group"), c.optBoolean("hls", false))
        }.also { entries ->
            require(entries.all(PrivateM3u::validChannel) && entries.map { it.url }.toSet().size == entries.size)
        }
    }

    @Synchronized fun add(name: String, channels: List<PrivateM3uChannel>, cancelled: () -> Boolean = { false }): PrivateM3uList {
        val clean = name.trim()
        require(PrivateM3u.validName(clean) && lists.size < PrivateM3u.MAX_LISTS &&
            lists.none { it.name.equals(clean, true) } && channels.size in 1..PrivateM3u.MAX_CHANNELS)
        require(channels.all(PrivateM3u::validChannel) && channels.map { it.url }.toSet().size == channels.size)
        val meta = PrivateM3uList(UUID.randomUUID().toString(), clean, channels.size)
        val target = File(root, "${meta.id}.json")
        check(!target.exists())
        val data = JSONArray(channels.map { c ->
            JSONObject().put("title", c.title).put("url", c.url).put("group", c.group).put("hls", c.hls)
        }).toString().toByteArray(Charsets.UTF_8)
        var committed = false
        var wrote = false
        try {
            atomic(target, data, PrivateM3u.MAX_LIST_BYTES, cancelled); wrote = true
            saveIndex(lists + meta, cancelled); committed = true
        } finally { if (!committed && wrote) target.delete() }
        return meta
    }

    @Synchronized fun rename(id: String, name: String) {
        val clean = name.trim()
        require(PrivateM3u.validName(clean) && lists.any { it.id == id } &&
            lists.none { it.id != id && it.name.equals(clean, true) })
        saveIndex(lists.map { if(it.id == id) it.copy(name = clean) else it })
    }

    @Synchronized fun remove(id: String) {
        if (lists.none { it.id == id }) return
        saveIndex(lists.filterNot { it.id == id })
        val file = File(root, "$id.json")
        if (Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) file.delete()
    }
}
