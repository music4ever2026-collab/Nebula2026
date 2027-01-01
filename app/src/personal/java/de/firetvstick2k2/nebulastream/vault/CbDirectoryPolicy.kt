package de.firetvstick2k2.nebulastream.vault

import java.util.Locale

/** Pure, bounded directory/filter and favorite-identity rules; no network or player access. */
internal data class CbTag(val name: String, val roomCount: Int = 0)

internal data class CbTagCatalog(
    val entries: List<CbTag> = emptyList(),
    val nextPage: Int = 1,
    val hasMore: Boolean = true,
    val capped: Boolean = false
) {
    companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 50
        const val MAX_TAGS = PAGE_SIZE * MAX_PAGES
        const val BATCH_PAGES = 4
    }
    fun append(page: List<CbTag>): CbTagCatalog {
        if (!hasMore) return this
        val byName = LinkedHashMap<String, CbTag>()
        entries.forEach { byName[it.name.lowercase(Locale.ROOT)] = it }
        var added = 0
        for (tag in page) {
            val name = tag.name.trim().removePrefix("#")
            if (name.isBlank() || name.length > 100 || name.any { Character.isISOControl(it) || Character.getType(it) == Character.FORMAT.toInt() }) continue
            val key = name.lowercase(Locale.ROOT)
            if (key in byName) continue
            if (byName.size >= MAX_TAGS) break
            byName[key] = CbTag(name, tag.roomCount.coerceAtLeast(0)); added++
        }
        // Some servers clamp page size, so a short nonempty page is not proof of completion.
        // Empty/repeated pages terminate; the hard cap is visible and prevents endless requests.
        val limit = nextPage >= MAX_PAGES || byName.size >= MAX_TAGS
        return CbTagCatalog(
            byName.values.sortedWith(compareBy<CbTag> { it.name.lowercase(Locale.ROOT) }.thenBy { it.name }),
            nextPage + 1,
            added > 0 && !limit,
            limit && added > 0
        )
    }

    fun matching(query: String, letter: String = ""): List<CbTag> {
        val filter = query.trim().removePrefix("#")
        return entries.filter { tag ->
            (letter.isEmpty() || initial(tag.name) == letter) && (filter.isEmpty() || tag.name.contains(filter, ignoreCase = true))
        }
    }

    /** Catalog is requested with alphabetical ordering. If a later letter is already
     * present, avoid speculative requests; manual next-page action always remains.
     * This is a fetch hint, not proof that the server returned all entries for a letter.
     */
    fun pastLetter(letter: String): Boolean =
        letter.length == 1 && letter[0] in 'A'..'Z' &&
            entries.any { initial(it.name).let { group -> group != "#" && group > letter } }

    private fun initial(name: String): String {
        val first = name.firstOrNull()?.uppercaseChar()
        return if (first != null && first in 'A'..'Z') first.toString() else "#"
    }
}

/** Only an explicitly saved room identifier, never the rotating stream URL or metadata. */
internal object CbFavoriteIds {
    const val MAX_COUNT = 256
    const val MAX_BYTES = 20_000
    private const val VERSION = "CB_FAVORITES_V1"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")
    fun valid(value: String) = idPattern.matches(value)
    private fun key(value: String) = value.lowercase(Locale.ROOT)
    fun contains(existing: List<String>, username: String) = existing.any { key(it) == key(username) }
    private fun validate(existing: List<String>) {
        require(existing.size <= MAX_COUNT && existing.all(::valid) && existing.map(::key).distinct().size == existing.size)
    }
    fun toggle(existing: List<String>, username: String): List<String> {
        validate(existing); require(valid(username))
        return if (contains(existing, username)) existing.filterNot { key(it) == key(username) }
        else { require(existing.size < MAX_COUNT); listOf(username) + existing }
    }
    fun encode(existing: List<String>): ByteArray {
        validate(existing)
        return (listOf(VERSION) + existing).joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8)
            .also { require(it.size <= MAX_BYTES) }
    }
    fun decode(bytes: ByteArray): List<String> {
        require(bytes.size in 1..MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        require(text.endsWith("\n"))
        val lines = text.dropLast(1).split('\n')
        require(lines.firstOrNull() == VERSION)
        return lines.drop(1).also(::validate)
    }
}
