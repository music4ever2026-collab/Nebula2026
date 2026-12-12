package de.firetvstick2k2.nebulastream

import android.Manifest
import androidx.compose.ui.res.stringResource
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import android.net.Uri

private val LibraryBlue = Color(0xFF087BFF)
private val LibraryBg = Color(0xFF050A14)
private val LibraryMuted = Color(0xFF94A3B8)

private data class LibraryTrack(
    val id: Long, val title: String, val artist: String, val album: String,
    val folder: String, val relativePath: String, val fileName: String, val uri: String, val duration: Long, val albumId: Long
)
private data class LibraryPlaylist(val name: String, val trackIds: List<Long>)

@Composable
fun NebulaMusicLibraryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val musicController = rememberNebulaMusicController()
    var currentMediaId by remember { mutableStateOf<String?>(null) }
    DisposableEffect(musicController) {
        val controller = musicController
        if (controller == null) return@DisposableEffect onDispose { }
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentMediaId = mediaItem?.mediaId
            }
            override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                currentMediaId = player.currentMediaItem?.mediaId
            }
        }
        controller.addListener(listener)
        currentMediaId = controller.currentMediaItem?.mediaId
        onDispose { controller.removeListener(listener) }
    }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    var tracks by remember { mutableStateOf<List<LibraryTrack>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var folderFilter by remember { mutableStateOf<String?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var playlists by remember { mutableStateOf(loadLibraryPlaylists(context)) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var addingToPlaylist by remember { mutableStateOf(false) }
    var playlistFolderPath by remember { mutableStateOf("") }
    var playlistFileSearch by remember { mutableStateOf("") }
    var showFolderBrowser by remember { mutableStateOf(false) }
    var folderBrowserPath by remember { mutableStateOf("") }
    var createName by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var showAddTo by remember { mutableStateOf(false) }
    var showPlaylistManager by remember { mutableStateOf(false) }
    var showFavorites by remember { mutableStateOf(false) }
    val tracksMode = stringResource(R.string.music_tab_tracks)
    var libraryMode by remember { mutableStateOf(tracksMode) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var favoriteIds by remember {
        mutableStateOf(context.getSharedPreferences("nebula_music_favorites", 0)
            .getStringSet("ids", emptySet())?.toSet() ?: emptySet())
    }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences("nebula_music_favorites", 0)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "ids") favoriteIds = p.getStringSet("ids", emptySet())?.toSet() ?: emptySet()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val playlistImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Backup konnte nicht gelesen werden")
                val root = JSONObject(json)
                val imported = root.getJSONArray("playlists")
                val byPath = tracks.associateBy { it.relativePath.trim('/') + "/" + it.fileName }
                val byName = tracks.groupBy { it.fileName.lowercase() }
                val restored = (0 until imported.length()).map { i ->
                    val item = imported.getJSONObject(i)
                    val entries = item.getJSONArray("tracks")
                    val ids = (0 until entries.length()).mapNotNull { n ->
                        val entry = entries.getJSONObject(n)
                        val key = entry.optString("relativePath").trim('/') + "/" + entry.optString("fileName")
                        (byPath[key] ?: byName[entry.optString("fileName").lowercase()]?.firstOrNull())?.id
                    }
                    LibraryPlaylist(item.getString("name"), ids)
                }
                playlists = (playlists.filterNot { old -> restored.any { it.name.equals(old.name, true) } } + restored)
                saveLibraryPlaylists(context, playlists)
                selectedPlaylist = null
                showPlaylistManager = true
            }.onFailure { error ->
                android.widget.Toast.makeText(context, context.getString(R.string.music_import_failed), android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }

    LaunchedEffect(granted) {
        if (granted) {
            val result = mutableListOf<LibraryTrack>()
            val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID
            ) + (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                arrayOf(MediaStore.Audio.Media.RELATIVE_PATH) else emptyArray())
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
            context.contentResolver.query(collection, projection, selection, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH) else -1
                val storageRoot = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val path = cursor.getString(dataCol).orEmpty()
                    val relativePath = if (relativePathCol >= 0) {
                        cursor.getString(relativePathCol).orEmpty().trim('/').let { if (it.isBlank()) "" else "$it/" }
                    } else {
                        path.removePrefix("$storageRoot/").substringBeforeLast('/', "").trim('/').let {
                            if (it.isBlank()) "" else "$it/"
                        }
                    }
                    val folder = relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "Interner Speicher" }
                    result += LibraryTrack(id, cursor.getString(titleCol) ?: "Unbekannter Titel",
                        cursor.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Unbekannter Interpret",
                        cursor.getString(albumCol).orEmpty(), folder.substringAfterLast('/'),
                        relativePath, path.substringAfterLast('/').ifBlank { cursor.getString(titleCol).orEmpty() },
                        ContentUris.withAppendedId(collection, id).toString(), cursor.getLong(durationCol), cursor.getLong(albumIdCol))
                }
            }
            tracks = result
        }
    }

    val visibleTracks = tracks.filter { track ->
        (folderFilter == null || track.folder == folderFilter) &&
            (!showFavorites || track.id.toString() in favoriteIds) &&
            (query.isBlank() || track.title.contains(query, true) ||
                track.artist.contains(query, true) || track.album.contains(query, true) ||
                track.folder.contains(query, true))
    }
    val playlistFolderTracks = tracks.filter { it.relativePath.trim('/') == playlistFolderPath.trim('/') }
        .filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true) }
    val activePlaylist = playlists.firstOrNull { it.name == selectedPlaylist }
    val albumGroups = tracks.filter { it.album.isNotBlank() }.groupBy { it.album }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    val artistGroups = tracks.filter { it.artist.isNotBlank() }.groupBy { it.artist }.toSortedMap(String.CASE_INSENSITIVE_ORDER)

    Column(Modifier.fillMaxSize().background(LibraryBg).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = if (selectedPlaylist != null || folderFilter != null) {
                { selectedPlaylist = null; folderFilter = null; selectedIds = emptySet() }
            } else onBack) {
                Icon(Icons.Default.ArrowBack, null, tint = LibraryBlue)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.music_library_title), color = LibraryBlue, fontSize = 11.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text(selectedPlaylist ?: folderFilter ?: "Bibliothek", color = Color.White,
                    fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = { showPlaylistManager = true }) {
                Icon(Icons.Default.PlaylistAdd, stringResource(R.string.music_tab_playlists), tint = LibraryBlue)
            }
        }

        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text(stringResource(R.string.music_library_search), fontSize = 12.sp) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LibraryBlue,
                unfocusedBorderColor = LibraryMuted.copy(alpha = .4f), focusedTextColor = Color.White,
                unfocusedTextColor = Color.White, cursorColor = LibraryBlue))

        Spacer(Modifier.height(6.dp))
        if (!granted) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.MusicNote, null, tint = LibraryBlue, modifier = Modifier.size(44.dp))
                    Text(stringResource(R.string.music_access_required), color = Color.White)
                    Button(onClick = { permissionLauncher.launch(permission) }) { Text(stringResource(R.string.music_access_allow)) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = libraryMode == "Tracks" && folderFilter == null && selectedPlaylist == null,
                    onClick = { libraryMode = "Tracks"; folderFilter = null; selectedPlaylist = null; showFavorites = false; addingToPlaylist = false },
                    label = { Text(stringResource(R.string.music_tab_all)) })
                FilterChip(selected = libraryMode == "Folders", onClick = {
                    libraryMode = "Folders"; folderFilter = null; selectedPlaylist = null
                    showFavorites = false; addingToPlaylist = false
                    selectedAlbum = null; selectedArtist = null
                    folderBrowserPath = ""; showFolderBrowser = true
                }, label = { Text(stringResource(R.string.music_tab_folders)) })
                FilterChip(selected = showFavorites, onClick = {
                    showFavorites = !showFavorites
                    selectedPlaylist = null
                    folderFilter = null
                    libraryMode = tracksMode
                    addingToPlaylist = false
                }, label = { Text(stringResource(R.string.player_add_favorite)) })
                FilterChip(selected = selectedPlaylist != null, onClick = { showPlaylistManager = true },
                    label = { Text(stringResource(R.string.music_tab_playlists)) })
                FilterChip(selected = libraryMode == tracksMode, onClick = {
                    libraryMode = tracksMode; selectedAlbum = null; selectedArtist = null
                }, label = { Text(stringResource(R.string.music_tab_tracks)) })
                FilterChip(selected = libraryMode == "Albums", onClick = {
                    libraryMode = "Albums"; selectedAlbum = null; selectedArtist = null
                    selectedPlaylist = null; folderFilter = null
                }, label = { Text(stringResource(R.string.music_tab_albums)) })
                FilterChip(selected = libraryMode == "Artists", onClick = {
                    libraryMode = "Artists"; selectedAlbum = null; selectedArtist = null
                    selectedPlaylist = null; folderFilter = null
                }, label = { Text(stringResource(R.string.music_tab_artists)) })
            }
            Text(stringResource(R.string.music_library_count, visibleTracks.size), color = LibraryMuted, fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 5.dp))

            if (libraryMode == stringResource(R.string.music_tab_folders) && folderFilter == null && selectedPlaylist == null) {
                Text(stringResource(R.string.music_folders), color = LibraryBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Button(onClick = { folderBrowserPath = ""; showFolderBrowser = true }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)) {
                    Icon(Icons.Default.Folder, null)
                    Text(stringResource(R.string.music_folder_browser_open), modifier = Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.weight(1f))
            }

            val displayed = when {
                addingToPlaylist -> playlistFolderTracks
                selectedPlaylist != null -> {
                    val ids = activePlaylist?.trackIds.orEmpty()
                    ids.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
                        .filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) }
                }
                selectedAlbum != null -> tracks.filter { it.album == selectedAlbum }
                selectedArtist != null -> tracks.filter { it.artist == selectedArtist }
                else -> visibleTracks
            }

            if (libraryMode == stringResource(R.string.music_tab_albums) && selectedAlbum == null && selectedPlaylist == null) {
                LazyColumn(Modifier.weight(1f)) {
                    items(albumGroups.entries.toList(), key = { it.key }) { entry ->
                        Row(Modifier.fillMaxWidth().clickable { selectedAlbum = entry.key }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, null, tint = LibraryBlue)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(entry.key, color = Color.White, fontSize = 14.sp, maxLines = 1)
                                Text(entry.value.first().artist + " · " + entry.value.size + " Titel", color = LibraryMuted, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = .06f))
                    }
                }
            } else if (libraryMode == stringResource(R.string.music_tab_artists) && selectedArtist == null && selectedPlaylist == null) {
                LazyColumn(Modifier.weight(1f)) {
                    items(artistGroups.entries.toList(), key = { it.key }) { entry ->
                        Row(Modifier.fillMaxWidth().clickable { selectedArtist = entry.key }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.GraphicEq, null, tint = LibraryBlue)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(entry.key, color = Color.White, fontSize = 14.sp, maxLines = 1)
                                Text(entry.value.map { it.album }.filter { it.isNotBlank() }.distinct().size.toString() + " Alben · " + entry.value.size + " Titel", color = LibraryMuted, fontSize = 11.sp)
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = .06f))
                    }
                }
            } else {
            if (selectedPlaylist != null && !addingToPlaylist) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val playlistTracks = activePlaylist?.trackIds.orEmpty().mapNotNull { id ->
                            tracks.firstOrNull { it.id == id }
                        }
                        val queue = playlistTracks.map { item ->
                            MediaItem.Builder().setMediaId(item.id.toString()).setUri(item.uri)
                                .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title)
                                    .setArtist(item.artist).setAlbumTitle(item.album)
                                    .setArtworkUri(Uri.parse("content://media/external/audio/albumart/" + item.albumId)).build()).build()
                        }
                        if (queue.isNotEmpty()) musicController?.let {
                            it.setMediaItems(queue, 0, 0L); it.prepare(); it.play()
                        }
                    }, modifier = Modifier.weight(1f),
                        enabled = activePlaylist?.trackIds?.isNotEmpty() == true,
                        colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)) {
                        Text(stringResource(R.string.player_play))
                    }
                    OutlinedButton(onClick = { addingToPlaylist = true; playlistFolderPath = ""; selectedIds = emptySet() },
                        modifier = Modifier.weight(1f)) { Text(stringResource(R.string.music_add_tracks)) }
                }
            } else if (addingToPlaylist) {
                Spacer(Modifier.height(1.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (addingToPlaylist) stringResource(R.string.music_select_tracks) else if (selectedPlaylist != null) stringResource(R.string.music_tab_playlists).uppercase() else stringResource(R.string.music_tab_tracks).uppercase(), color = LibraryBlue,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { selectedIds = if (selectedIds.size == displayed.size) emptySet() else displayed.map { it.id }.toSet() }) {
                    Text(if (selectedIds.size == displayed.size && displayed.isNotEmpty()) "Keine" else stringResource(R.string.music_select_all),
                        color = LibraryBlue, fontSize = 11.sp)
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                items(displayed, key = { it.id }) { track ->
                    val marked = track.id in selectedIds
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = marked, onCheckedChange = {
                            selectedIds = if (it) selectedIds + track.id else selectedIds - track.id
                        }, colors = CheckboxDefaults.colors(checkedColor = LibraryBlue))
                        IconButton(onClick = {
                            musicController?.let { controller ->
                                // Queue the complete current view (playlist, folder, or library)
                                // and start at the tapped track so Previous/Next traverse that view.
                                val queue = displayed.map { queuedTrack ->
                                    MediaItem.Builder().setMediaId(queuedTrack.id.toString())
                                        .setUri(queuedTrack.uri)
                                        .setMediaMetadata(MediaMetadata.Builder()
                                            .setTitle(queuedTrack.title)
                                            .setArtist(queuedTrack.artist)
                                            .setAlbumTitle(queuedTrack.album)
                                            .setArtworkUri(Uri.parse("content://media/external/audio/albumart/" + queuedTrack.albumId))
                                            .build())
                                        .build()
                                }
                                val startIndex = displayed.indexOfFirst { it.id == track.id }
                                if (queue.isNotEmpty() && startIndex >= 0) {
                                    controller.setMediaItems(queue, startIndex, 0L)
                                    controller.prepare()
                                    controller.play()
                                    currentMediaId = track.id.toString()
                                }
                            }
                        }, modifier = Modifier.size(34.dp)) {
                            Icon(if (currentMediaId == track.id.toString()) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.music_play_title),
                                tint = if (currentMediaId == track.id.toString()) LibraryBlue else LibraryMuted)
                        }
                        Column(Modifier.weight(1f).padding(start = 4.dp).clickable {
                            selectedIds = if (marked) selectedIds - track.id else selectedIds + track.id
                        }) {
                            Text(track.title, color = if (currentMediaId == track.id.toString()) LibraryBlue else Color.White,
                                fontSize = 13.sp, maxLines = 1,
                                fontWeight = if (currentMediaId == track.id.toString()) FontWeight.Bold else FontWeight.Medium)
                            Text(track.artist + "  ·  " + track.folder, color = LibraryMuted, fontSize = 10.sp, maxLines = 1)
                        }
                        if (selectedPlaylist != null) {
                            TextButton(onClick = {
                                playlists = playlists.map { p ->
                                    if (p.name == selectedPlaylist) p.copy(trackIds = p.trackIds - track.id) else p
                                }
                                saveLibraryPlaylists(context, playlists)
                            }) { Text(stringResource(R.string.music_remove), color = LibraryMuted, fontSize = 10.sp) }
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = .06f))
                }
            }
            if (selectedIds.isNotEmpty()) {
                Button(onClick = {
                    if (addingToPlaylist && selectedPlaylist != null) {
                        playlists = playlists.map { playlist ->
                            if (playlist.name == selectedPlaylist) {
                                playlist.copy(trackIds = (playlist.trackIds + selectedIds).distinct())
                            } else playlist
                        }
                        saveLibraryPlaylists(context, playlists)
                        addingToPlaylist = false
                        selectedIds = emptySet()
                    } else showAddTo = true
                }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)) {
                    Text(if (addingToPlaylist) stringResource(R.string.music_move_to_playlist_count, selectedIds.size) else stringResource(R.string.music_add_to_playlist_count, selectedIds.size))
                }
            }
            }
        }
    }

    if (showFolderBrowser || (addingToPlaylist && selectedPlaylist != null)) {
        val playlistPicker = addingToPlaylist && selectedPlaylist != null
        val path = if (playlistPicker) playlistFolderPath else folderBrowserPath
        val prefix = path.trim('/').let { if (it.isBlank()) "" else "$it/" }
        val childFolders = tracks.mapNotNull { track ->
            val relative = track.relativePath.trim('/')
            if (!relative.startsWith(prefix)) null else relative.removePrefix(prefix).substringBefore('/').takeIf { it.isNotBlank() }
        }.distinct().sortedBy { it.lowercase() }
        val folderTracks = tracks.filter { it.relativePath.trim('/') == path.trim('/') }
        val filenameMatches = if (playlistPicker && playlistFileSearch.isNotBlank()) {
            val term = playlistFileSearch.trim()
            tracks.filter { it.fileName.contains(term, ignoreCase = true) }
                .sortedBy { it.fileName.lowercase() }
        } else emptyList()
        Dialog(onDismissRequest = { showFolderBrowser = false; addingToPlaylist = false; selectedIds = emptySet(); playlistFileSearch = "" },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = LibraryBg) {
                Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (playlistPicker) "TITEL ZUR PLAYLIST" else stringResource(R.string.music_folders), color = LibraryBlue, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text(if (playlistPicker) selectedPlaylist ?: "Playlist" else path.trim('/').ifBlank { "Interner Speicher" }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (playlistPicker) Text(path.trim('/').ifBlank { "Interner Speicher" }, color = LibraryMuted, fontSize = 11.sp)
                        }
                        TextButton(onClick = { showFolderBrowser = false; addingToPlaylist = false; selectedIds = emptySet() }) { Text(stringResource(R.string.music_close), color = LibraryBlue) }
                    }
                    if (path.isNotBlank()) TextButton(onClick = {
                        val parent = path.trimEnd('/').substringBeforeLast('/', "")
                        if (playlistPicker) playlistFolderPath = if (parent.isBlank()) "" else "$parent/"
                        else folderBrowserPath = if (parent.isBlank()) "" else "$parent/"
                        selectedIds = emptySet()
                    }) { Icon(Icons.Default.ArrowBack, null, tint = LibraryBlue); Text(stringResource(R.string.music_parent_folder), color = LibraryBlue) }
                    HorizontalDivider(color = LibraryBlue.copy(alpha = .4f))
                    if (playlistPicker) {
                        OutlinedTextField(
                            value = playlistFileSearch,
                            onValueChange = { playlistFileSearch = it },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.music_search_filename), color = LibraryMuted, fontSize = 14.sp) },
                            trailingIcon = {
                                if (playlistFileSearch.isNotEmpty()) TextButton(onClick = { playlistFileSearch = "" }) {
                                    Text(stringResource(R.string.music_delete), color = LibraryBlue)
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LibraryBlue,
                                unfocusedBorderColor = LibraryMuted.copy(alpha = .4f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = LibraryBlue
                            )
                        )
                    }
                    if (playlistPicker && playlistFileSearch.isNotBlank()) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.music_file_matches, filenameMatches.size), color = LibraryBlue, fontSize = 11.sp)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                val matchIds = filenameMatches.map { it.id }.toSet()
                                selectedIds = if (matchIds.all { it in selectedIds }) selectedIds - matchIds else selectedIds + matchIds
                            }) { Text(stringResource(R.string.music_select_matches), color = LibraryBlue, fontSize = 11.sp) }
                        }
                    } else if (playlistPicker) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.music_tab_folders).uppercase(), color = LibraryBlue, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { selectedIds = if (folderTracks.isNotEmpty() && folderTracks.all { it.id in selectedIds }) selectedIds - folderTracks.map { it.id }.toSet() else selectedIds + folderTracks.map { it.id } }) { Text(stringResource(R.string.music_select_all), color = LibraryBlue) }
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        if (playlistPicker && playlistFileSearch.isNotBlank()) {
                            items(filenameMatches, key = { "search-track-" + it.id }) { track ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = track.id in selectedIds,
                                        onCheckedChange = { checked -> selectedIds = if (checked) selectedIds + track.id else selectedIds - track.id },
                                        colors = CheckboxDefaults.colors(checkedColor = LibraryBlue))
                                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                        Text(track.fileName, color = Color.White, fontSize = 13.sp, maxLines = 2)
                                        Text("${track.title} · ${track.folder}", color = LibraryMuted, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = .06f))
                            }
                        } else {
                        items(childFolders, key = { "folder-" + it }) { child ->
                            val childPath = prefix + child
                            val folderIds = tracks.filter { it.relativePath.trim('/') == childPath || it.relativePath.trim('/').startsWith(childPath + "/") }.map { it.id }.toSet()
                            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = LibraryBlue, modifier = Modifier.size(25.dp))
                                Text(child, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp).clickable {
                                    if (playlistPicker) playlistFolderPath += "$child/" else folderBrowserPath += "$child/"
                                    selectedIds = emptySet()
                                })
                                if (playlistPicker) TextButton(onClick = { selectedIds = selectedIds + folderIds }) { Text(stringResource(R.string.music_add_folder), color = LibraryBlue) }
                                else Text(stringResource(R.string.music_track_count, folderIds.size), color = LibraryMuted, fontSize = 11.sp)
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = .07f))
                        }
                        items(folderTracks, key = { "track-" + it.id }) { track ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (playlistPicker) Checkbox(checked = track.id in selectedIds, onCheckedChange = { selectedIds = if (it) selectedIds + track.id else selectedIds - track.id }, colors = CheckboxDefaults.colors(checkedColor = LibraryBlue))
                                else Icon(Icons.Default.MusicNote, null, tint = LibraryMuted)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(track.title, color = Color.White, fontSize = 14.sp, maxLines = 1)
                                    Text(track.artist, color = LibraryMuted, fontSize = 11.sp, maxLines = 1)
                                }
                                if (!playlistPicker) IconButton(onClick = {
                                    val queue = folderTracks.map { item -> MediaItem.Builder().setMediaId(item.id.toString()).setUri(item.uri).setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).build()).build() }
                                    val index = folderTracks.indexOfFirst { it.id == track.id }
                                    musicController?.let { it.setMediaItems(queue, index, 0L); it.prepare(); it.play() }
                                }) { Icon(Icons.Default.PlayArrow, null, tint = LibraryBlue) }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = .05f))
                        }
                        }
                    }
                    if (playlistPicker) Button(onClick = {
                        playlists = playlists.map { playlist -> if (playlist.name == selectedPlaylist) playlist.copy(trackIds = (playlist.trackIds + selectedIds).distinct()) else playlist }
                        saveLibraryPlaylists(context, playlists)
                        addingToPlaylist = false; selectedIds = emptySet(); playlistFolderPath = ""; playlistFileSearch = ""
                    }, enabled = selectedIds.isNotEmpty(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)) {
                        Text(stringResource(R.string.music_move_to_playlist_count, selectedIds.size))
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(onDismissRequest = { showCreate = false }, containerColor = Color(0xFF0A1428),
            title = { Text(stringResource(R.string.music_create_playlist), color = Color.White) },
            text = { OutlinedTextField(value = createName, onValueChange = { createName = it },
                label = { Text(stringResource(R.string.music_playlist_name)) }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val name = createName.trim()
                if (name.isNotEmpty() && playlists.none { it.name.equals(name, true) }) {
                    playlists = playlists + LibraryPlaylist(name, emptyList())
                    saveLibraryPlaylists(context, playlists)
                    selectedPlaylist = name
                    showFavorites = false
                    addingToPlaylist = false
                }
                createName = ""; showCreate = false; showPlaylistManager = true
            }) { Text(stringResource(R.string.music_create), color = LibraryBlue) } },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(stringResource(R.string.music_cancel)) } })
    }

    if (showPlaylistManager) {
        AlertDialog(onDismissRequest = { showPlaylistManager = false }, containerColor = Color(0xFF0A1428),
            title = { Text(stringResource(R.string.music_my_playlists), color = Color.White) },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            runCatching { exportLibraryPlaylists(context, playlists, tracks) }
                                .onSuccess { uri ->
                                    android.widget.Toast.makeText(context, context.getString(R.string.music_backup_saved), android.widget.Toast.LENGTH_LONG).show()
                                }
                                .onFailure { error ->
                                    android.widget.Toast.makeText(context, context.getString(R.string.music_export_failed), android.widget.Toast.LENGTH_LONG).show()
                                }
                        }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LibraryBlue)) {
                            Text(stringResource(R.string.music_export))
                        }
                        OutlinedButton(onClick = {
                            playlistImportLauncher.launch(arrayOf("application/json", "text/json", "text/plain"))
                        }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.music_import))
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(playlists.sortedBy { it.name.lowercase() }, key = { it.name }) { playlist ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable {
                                    selectedPlaylist = playlist.name; folderFilter = null
                                    libraryMode = tracksMode; showFavorites = false; addingToPlaylist = false
                                    selectedIds = emptySet(); showPlaylistManager = false
                                }.padding(vertical = 6.dp)) {
                                    Text(playlist.name, color = Color.White, fontSize = 13.sp)
                                    Text(stringResource(R.string.music_track_count, playlist.trackIds.size), color = LibraryMuted, fontSize = 10.sp)
                                }
                                TextButton(onClick = {
                                    playlists = playlists.filterNot { it.name == playlist.name }
                                    if (selectedPlaylist == playlist.name) selectedPlaylist = null
                                    saveLibraryPlaylists(context, playlists)
                                }) { Text(stringResource(R.string.music_delete), color = Color(0xFFFF7185), fontSize = 10.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCreate = true; showPlaylistManager = false }) {
                Text(stringResource(R.string.music_create_playlist), color = LibraryBlue)
            } },
            dismissButton = { TextButton(onClick = { showPlaylistManager = false }) { Text(stringResource(R.string.music_close)) } })
    }

    if (showAddTo) {
        AlertDialog(onDismissRequest = { showAddTo = false }, containerColor = Color(0xFF0A1428),
            title = { Text(stringResource(R.string.music_add_to_playlist_title), color = Color.White) },
            text = { Column {
                playlists.sortedBy { it.name.lowercase() }.forEach { playlist ->
                    TextButton(onClick = {
                        playlists = playlists.map { p ->
                            if (p.name == playlist.name) p.copy(trackIds = (p.trackIds + selectedIds).distinct()) else p
                        }
                        saveLibraryPlaylists(context, playlists)
                        selectedIds = emptySet(); showAddTo = false
                    }) { Text(stringResource(R.string.music_playlist_track_count, playlist.trackIds.size).let { "${playlist.name} · $it" }, color = Color.White) }
                }
                if (playlists.isEmpty()) Text(stringResource(R.string.music_create_first_playlist), color = LibraryMuted)
            } },
            confirmButton = { TextButton(onClick = { showCreate = true; showAddTo = false }) {
                Text("+ " + stringResource(R.string.music_create_playlist), color = LibraryBlue)
            } },
            dismissButton = { TextButton(onClick = { showAddTo = false }) { Text(stringResource(R.string.music_cancel)) } })
    }
}

private fun loadLibraryPlaylists(context: android.content.Context): List<LibraryPlaylist> {
    val raw = context.getSharedPreferences("nebula_music_library", 0).getString("playlists", "[]") ?: "[]"
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val ids = item.getJSONArray("ids")
            LibraryPlaylist(item.getString("name"), (0 until ids.length()).map { ids.getLong(it) })
        }
    }.getOrDefault(emptyList())
}

private fun saveLibraryPlaylists(context: android.content.Context, playlists: List<LibraryPlaylist>) {
    val array = JSONArray()
    playlists.forEach { playlist ->
        val item = JSONObject().put("name", playlist.name)
        val ids = JSONArray()
        playlist.trackIds.forEach(ids::put)
        item.put("ids", ids)
        array.put(item)
    }
    context.getSharedPreferences("nebula_music_library", 0).edit().putString("playlists", array.toString()).apply()
}

private fun exportLibraryPlaylists(
    context: android.content.Context,
    playlists: List<LibraryPlaylist>,
    tracks: List<LibraryTrack>
): Uri {
    val root = JSONObject()
        .put("format", "nebula-playlists")
        .put("version", 1)
        .put("createdAt", System.currentTimeMillis())
    val byId = tracks.associateBy { it.id }
    val playlistArray = JSONArray()
    playlists.forEach { playlist ->
        val item = JSONObject().put("name", playlist.name)
        val entries = JSONArray()
        playlist.trackIds.forEach { id ->
            val track = byId[id] ?: return@forEach
            entries.put(JSONObject()
                .put("fileName", track.fileName)
                .put("relativePath", track.relativePath)
                .put("title", track.title)
                .put("artist", track.artist)
                .put("album", track.album))
        }
        item.put("tracks", entries)
        playlistArray.put(item)
    }
    root.put("playlists", playlistArray)
    val resolver = context.contentResolver
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
            "NEBULA_Playlists_${java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.GERMANY).format(java.util.Date())}.json")
        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/NEBULA")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        MediaStore.Downloads.EXTERNAL_CONTENT_URI else android.provider.MediaStore.Files.getContentUri("external")
    val uri = resolver.insert(collection, values) ?: error("Datei in Downloads konnte nicht angelegt werden")
    try {
        resolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(root.toString(2)) }
            ?: error("Backup-Datei konnte nicht geschrieben werden")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
        }
    } catch (error: Throwable) {
        resolver.delete(uri, null, null)
        throw error
    }
    return uri
}
