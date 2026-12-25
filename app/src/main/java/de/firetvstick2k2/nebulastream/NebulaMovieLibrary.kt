package de.firetvstick2k2.nebulastream

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

// Local metadata only. The content URI remains owned by Android/its provider;
// no video data is ever opened or copied by this store.
internal data class MovieMediaRef(val uri: String, val name: String, val bytes: Long, val modified: Long)
internal data class MovieShelf(val id: String, val name: String)
internal data class MovieRecord(
    val id: String, val title: String, val media: MovieMediaRef, val added: Long,
    val watched: Long = 0, val position: Long = 0, val duration: Long = 0,
    val cover: String? = null, val shelves: Set<String> = emptySet()
) {
    val continuing: Boolean get() = NebulaMovieLibrary.resumeValid(position, duration)
}
internal enum class MovieOrder { TITLE, ADDED, WATCHED }
internal data class MovieImport(val added: Int, val existing: Int, val unavailable: Int, val limited: Boolean)

internal class NebulaMovieLibrary(private val root: File) {
    companion object {
        const val MAX_MOVIES = 5000
        const val MAX_SHELVES = 128
        const val MAX_MEMBERSHIPS = 32
        const val MAX_TITLE = 180
        const val MAX_INDEX_BYTES = 8 * 1024 * 1024
        const val MAX_COVER_BYTES = 8 * 1024 * 1024
        fun resumeValid(position: Long, duration: Long) =
            position > 5_000 && duration > 10_000 && position < duration - 10_000
        private fun validText(text: String, max: Int) =
            text.isNotBlank() && text.length <= max && text.none { Character.isISOControl(it) }
        private fun validId(id: String) = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
        private fun validUri(raw: String): Boolean {
            if (raw.length !in 1..8192 || raw.any { Character.isISOControl(it) }) return false
            return runCatching {
                val uri = URI(raw)
                uri.scheme == "content" && !uri.rawAuthority.isNullOrEmpty() &&
                    uri.rawUserInfo == null && uri.rawFragment == null && uri.rawQuery == null &&
                    !uri.rawPath.isNullOrEmpty()
            }.getOrDefault(false)
        }
        fun validMedia(ref: MovieMediaRef) =
            validUri(ref.uri) && validText(ref.name, 512) && ref.bytes > 0 && ref.modified >= 0
        fun sameMedia(expected: MovieMediaRef, actual: MovieMediaRef) =
            validMedia(actual) && expected.uri == actual.uri && expected.name == actual.name &&
                expected.bytes == actual.bytes && expected.modified == actual.modified
        private fun title(name: String): String =
            name.substringBeforeLast('.', name).filterNot { Character.isISOControl(it) }
                .take(MAX_TITLE).trim().ifBlank { "—" }
        private fun id() = UUID.randomUUID().toString()
    }

    private data class State(val movies: List<MovieRecord>, val shelves: List<MovieShelf>)
    private val index = File(root, "library.json")
    private var state: State
    init {
        check(root.isDirectory || root.mkdirs()) { "Movie library directory unavailable." }
        check(Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS)) { "Invalid library root." }
        state = if (index.exists()) readIndex() else State(emptyList(), emptyList())
    }

    private fun validate(s: State) {
        require(s.movies.size <= MAX_MOVIES && s.shelves.size <= MAX_SHELVES)
        val shelfIds = s.shelves.map { it.id }.toSet()
        require(shelfIds.size == s.shelves.size)
        require(s.shelves.all { validId(it.id) && validText(it.name, 100) })
        require(s.shelves.map { it.name.lowercase(Locale.ROOT) }.toSet().size == s.shelves.size)
        require(s.movies.map { it.id }.toSet().size == s.movies.size)
        require(s.movies.map { it.media.uri }.toSet().size == s.movies.size)
        val covers = s.movies.mapNotNull { it.cover }
        require(covers.toSet().size == covers.size)
        require(s.movies.all { m ->
            validId(m.id) && validText(m.title, MAX_TITLE) && validMedia(m.media) && m.added > 0 &&
                m.watched >= 0 && m.position >= 0 && m.duration >= 0 &&
                (m.position == 0L || resumeValid(m.position, m.duration)) &&
                (m.cover == null || m.cover.matches(Regex("cover-[0-9a-f-]{36}\\.(jpg|png)")) &&
                    validId(m.cover.substringAfter("cover-").substringBeforeLast('.'))) &&
                m.shelves.size <= MAX_MEMBERSHIPS && shelfIds.containsAll(m.shelves)
        })
    }

    private fun readIndex(): State {
        check(Files.isRegularFile(index.toPath(), LinkOption.NOFOLLOW_LINKS))
        val data = FileInputStream(index).use { input ->
            val length = index.length()
            require(length in 1..MAX_INDEX_BYTES.toLong())
            val bytes = ByteArray(length.toInt())
            var offset = 0
            while (offset < bytes.size) {
                val n = input.read(bytes, offset, bytes.size - offset)
                check(n > 0); offset += n
            }
            check(input.read() == -1)
            bytes.toString(Charsets.UTF_8)
        }
        val json = JSONObject(data)
        require(json.getInt("version") == 1)
        val movies = json.getJSONArray("movies")
        val shelves = json.getJSONArray("shelves")
        require(movies.length() <= MAX_MOVIES && shelves.length() <= MAX_SHELVES)
        val result = State(
            List(movies.length()) { i ->
                val m = movies.getJSONObject(i)
                val assignments = m.getJSONArray("shelves")
                require(assignments.length() <= MAX_MEMBERSHIPS)
                val assigned = List(assignments.length()) { assignments.getString(it) }
                require(assigned.toSet().size == assigned.size)
                MovieRecord(
                    m.getString("id"), m.getString("title"),
                    MovieMediaRef(m.getString("uri"), m.getString("name"), m.getLong("bytes"), m.getLong("modified")),
                    m.getLong("added"), m.getLong("watched"), m.getLong("position"), m.getLong("duration"),
                    if (m.isNull("cover")) null else m.getString("cover"), assigned.toSet()
                )
            },
            List(shelves.length()) { i -> shelves.getJSONObject(i).let { MovieShelf(it.getString("id"), it.getString("name")) } }
        )
        validate(result)
        return result
    }

    private fun save(next: State, cancelled: () -> Boolean = { false }) {
        check(!cancelled()) { "Import cancelled." }
        validate(next)
        check(Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS))
        if (index.exists()) check(Files.isRegularFile(index.toPath(), LinkOption.NOFOLLOW_LINKS))
        val data = JSONObject().put("version", 1)
            .put("movies", JSONArray(next.movies.map { m ->
                JSONObject().put("id", m.id).put("title", m.title).put("uri", m.media.uri)
                    .put("name", m.media.name).put("bytes", m.media.bytes).put("modified", m.media.modified)
                    .put("added", m.added).put("watched", m.watched).put("position", m.position)
                    .put("duration", m.duration).put("cover", m.cover ?: JSONObject.NULL)
                    .put("shelves", JSONArray(m.shelves.toList()))
            })).put("shelves", JSONArray(next.shelves.map { s -> JSONObject().put("id", s.id).put("name", s.name) }))
            .toString().toByteArray(Charsets.UTF_8)
        require(data.size <= MAX_INDEX_BYTES)
        val temp = File.createTempFile("movie-index-", ".tmp", root)
        try {
            FileOutputStream(temp).use { out -> out.write(data); out.fd.sync() }
            check(!cancelled()) { "Import cancelled." }
            Files.move(temp.toPath(), index.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            state = next
        } finally { temp.delete() }
    }

    private fun snapshot(m: MovieRecord) = m.copy(shelves = m.shelves.toSet())
    @Synchronized fun count() = state.movies.size
    @Synchronized fun shelves() = state.shelves.toList()
    @Synchronized fun get(id: String) = snapshot(state.movies.single { it.id == id })
    @Synchronized fun view(shelf: String?, continuing: Boolean, order: MovieOrder, search: String = ""): List<MovieRecord> {
        val query = search.trim()
        val movies = state.movies.filter {
            (shelf == null || shelf in it.shelves) && (!continuing || it.continuing) &&
                (query.isBlank() || it.title.contains(query, ignoreCase = true))
        }
        val titleOrder = compareBy<MovieRecord> { it.title.lowercase(Locale.ROOT) }.thenBy { it.added }
        val ordered = when (order) {
            MovieOrder.TITLE -> movies.sortedWith(titleOrder)
            MovieOrder.ADDED -> movies.sortedWith(compareByDescending<MovieRecord> { it.added }.then(titleOrder))
            MovieOrder.WATCHED -> movies.sortedWith(compareByDescending<MovieRecord> { it.watched }.then(titleOrder))
        }
        return ordered.map(::snapshot)
    }

    @Synchronized fun importMovies(refs: Iterable<MovieMediaRef>, now: Long, cancelled: () -> Boolean = { false }): MovieImport {
        require(now > 0)
        val movies = state.movies.toMutableList()
        val known = movies.map { it.media.uri }.toHashSet()
        var added = 0; var existing = 0; var unavailable = 0; var seen = 0; var limited = false
        for (ref in refs) {
            check(!cancelled()) { "Import cancelled." }
            if (++seen > 20_000) { limited = true; break }
            if (!validMedia(ref)) { unavailable++; continue }
            if (ref.uri in known) { existing++; continue }
            if (movies.size >= MAX_MOVIES) { limited = true; break }
            known += ref.uri
            movies += MovieRecord(id(), title(ref.name), ref, now)
            added++
        }
        if (added > 0) save(state.copy(movies = movies), cancelled)
        return MovieImport(added, existing, unavailable, limited)
    }

    private fun replace(movie: MovieRecord) = save(state.copy(movies = state.movies.map { if (it.id == movie.id) movie else it }))
    @Synchronized fun rename(id: String, title: String) {
        val clean = title.trim(); require(validText(clean, MAX_TITLE))
        val old = get(id); if (old.title != clean) replace(old.copy(title = clean))
    }
    @Synchronized fun relink(id: String, actual: MovieMediaRef) {
        require(validMedia(actual) && state.movies.none { it.id != id && it.media.uri == actual.uri })
        val old = get(id); if (!sameMedia(old.media, actual)) replace(old.copy(media = actual, watched = 0, position = 0, duration = 0))
    }
    @Synchronized fun createShelf(name: String): MovieShelf {
        val clean = name.trim()
        require(validText(clean, 100) && state.shelves.size < MAX_SHELVES && state.shelves.none { it.name.equals(clean, true) })
        val shelf = MovieShelf(id(), clean)
        save(state.copy(shelves = state.shelves + shelf)); return shelf
    }
    @Synchronized fun renameShelf(id: String, name: String) {
        val clean = name.trim()
        require(validText(clean, 100) && state.shelves.any { it.id == id } &&
            state.shelves.none { it.id != id && it.name.equals(clean, true) })
        save(state.copy(shelves = state.shelves.map { if (it.id == id) it.copy(name = clean) else it }))
    }
    @Synchronized fun deleteShelf(id: String) {
        if (state.shelves.none { it.id == id }) return
        save(State(state.movies.map { it.copy(shelves = it.shelves - id) }, state.shelves.filterNot { it.id == id }))
    }
    @Synchronized fun assign(id: String, shelfIds: Iterable<String>) {
        val ids = shelfIds.asSequence().distinct().take(MAX_MEMBERSHIPS + 1).toSet()
        require(ids.size <= MAX_MEMBERSHIPS && state.shelves.map { it.id }.toSet().containsAll(ids))
        val old = get(id); if (old.shelves != ids) replace(old.copy(shelves = ids))
    }
    @Synchronized fun resumeAt(media: MovieMediaRef, duration: Long): Long {
        val entry = state.movies.firstOrNull { sameMedia(it.media, media) }
        return entry?.position?.takeIf { resumeValid(it, duration) } ?: 0L
    }
    @Synchronized fun watch(media: MovieMediaRef, position: Long, duration: Long, now: Long, force: Boolean = false): Boolean {
        require(now > 0)
        if (duration <= 0) return false
        val old = state.movies.firstOrNull { sameMedia(it.media, media) } ?: return false
        val resume = position.takeIf { resumeValid(it, duration) } ?: 0L
        if (!force && old.watched > 0 && abs(old.position - resume) < 30_000 &&
            old.duration == duration && (old.position == 0L) == (resume == 0L)) return false
        replace(old.copy(watched = now, position = resume, duration = duration)); return true
    }

    private fun coverFile(name: String?) = name?.let { File(root, it) }
    @Synchronized fun coverFor(id: String): File? = coverFile(get(id).cover)?.takeIf {
        Files.isRegularFile(it.toPath(), LinkOption.NOFOLLOW_LINKS) && it.length() in 1..MAX_COVER_BYTES.toLong()
    }
    @Synchronized fun setCover(id: String, extension: String, source: InputStream, cancelled: () -> Boolean = { false }) {
        require(extension == "jpg" || extension == "png")
        val old = get(id)
        val name = "cover-${UUID.randomUUID()}.$extension"
        val target = File(root, name)
        check(target.createNewFile())
        var committed = false
        try {
            FileOutputStream(target).use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    check(!cancelled()) { "Cover cancelled." }
                    val read = source.read(buffer)
                    if (read < 0) break
                    check(read > 0)
                    total += read; require(total <= MAX_COVER_BYTES)
                    out.write(buffer, 0, read)
                }
                require(total >= 8)
                out.fd.sync()
            }
            val magic = ByteArray(8)
            FileInputStream(target).use { require(it.read(magic) == magic.size) }
            require(if (extension == "jpg") magic[0] == 0xff.toByte() && magic[1] == 0xd8.toByte() && magic[2] == 0xff.toByte()
                else magic.contentEquals(byteArrayOf(137.toByte(),80,78,71,13,10,26,10)))
            save(state.copy(movies = state.movies.map { if (it.id == id) old.copy(cover = name) else it }), cancelled)
            committed = true
        } finally { if (!committed) target.delete() }
        deleteOwnedCover(old.cover)
    }
    private fun deleteOwnedCover(name: String?) {
        val file = coverFile(name) ?: return
        if (Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) file.delete()
    }
    @Synchronized fun clearCover(id: String) {
        val old = get(id); if (old.cover == null) return
        replace(old.copy(cover = null)); deleteOwnedCover(old.cover)
    }
    @Synchronized fun remove(id: String) {
        val old = get(id)
        save(state.copy(movies = state.movies.filterNot { it.id == id }))
        deleteOwnedCover(old.cover)
        // Never delete or overwrite the referenced original content URI.
    }
}
