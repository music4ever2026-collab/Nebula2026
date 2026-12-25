package de.firetvstick2k2.nebulastream

import org.json.JSONArray

internal fun validPlaylistName(playlists: List<TvPlaylist>, id: String, name: String): Boolean {
    val clean = name.trim()
    return clean.isNotBlank() && clean.length <= 100 && clean.none { Character.isISOControl(it) } &&
        playlists.count { it.id == id } == 1 &&
        (playlists.first { it.id == id }.name == clean ||
            playlists.none { it.id != id && it.name.equals(clean, ignoreCase = true) })
}

// Retain exact playlist ID, original channel/source objects and list order.
internal fun renamePlaylistById(playlists: List<TvPlaylist>, id: String, name: String): List<TvPlaylist>? {
    if (!validPlaylistName(playlists, id, name)) return null
    val clean = name.trim()
    if (playlists.first { it.id == id }.name == clean) return playlists
    return playlists.map { if (it.id == id) it.copy(name = clean) else it }
}

// Patch only the named JSON field, never reparse stream URLs or rewrite
// unknown metadata. Fail closed if saved library changed or was corrupt.
internal fun patchPlaylistNameJson(raw: String, snapshot: List<TvPlaylist>, id: String, name: String): String? {
    if (!validPlaylistName(snapshot, id, name)) return null
    return runCatching {
        val array = JSONArray(raw)
        require(array.length() == snapshot.size)
        val ids = HashSet<String>()
        for (index in snapshot.indices) {
            val item = array.getJSONObject(index)
            val old = snapshot[index]
            require(item.getString("id") == old.id && item.optString("name", "Playlist") == old.name && ids.add(old.id))
            require(item.has("channels") && item.getJSONArray("channels").length() == old.channels.size)
            if (old.id == id) item.put("name", name.trim())
        }
        array.toString()
    }.getOrNull()
}
