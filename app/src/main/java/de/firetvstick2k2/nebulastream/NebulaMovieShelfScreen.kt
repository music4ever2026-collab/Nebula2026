package de.firetvstick2k2.nebulastream

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal class MovieShelfUiState {
    var revision by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var shelf by mutableStateOf<String?>(null)
    var continuing by mutableStateOf(false)
    var order by mutableStateOf(MovieOrder.TITLE)
    var page by mutableIntStateOf(0)
    var checkpointError by mutableStateOf(false)
    var checkpointPending by mutableIntStateOf(0)
}

// Serialized bounded writes from actual player snapshots. Idle worker expires;
// no permanent audio/background service or file writes from previews.
internal class MovieCheckpointWriter {
    private val worker = ThreadPoolExecutor(1, 1, 20, TimeUnit.SECONDS, ArrayBlockingQueue(64)).apply {
        allowCoreThreadTimeOut(true)
    }
    private val main = Handler(Looper.getMainLooper())
    fun submit(library: NebulaMovieLibrary, media: MovieMediaRef, position: Long, duration: Long,
               force: Boolean, done: (Boolean) -> Unit) {
        if (duration <= 0) return
        try {
            worker.execute {
                val result = runCatching { library.watch(media, position, duration, System.currentTimeMillis(), force) }
                if (force || result.isFailure || result.getOrDefault(false)) main.post { done(result.isSuccess) }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { main.post { done(false) } }
    }
}

private val MovieWood = Color(0xFF3B2517)
private val MovieShelfBack = Color(0xFF18110C)
private val MovieGold = Color(0xFFF0D0A0)
private val MovieCoverDecoder = Semaphore(1)
private const val MOVIE_PAGE = 24
private fun DivxVideo.movieRef() = MovieMediaRef(uri.toString(), name, size, modified)
private fun movieVideoName(name: String) = name.substringAfterLast('.', "").lowercase() in
    setOf("mp4","m4v","mkv","avi","divx","mov","wmv","webm","mpg","mpeg","ts","m2ts","3gp","vob","flv","asf")

private fun inspectMovie(context: Context, uri: Uri): MovieMediaRef? {
    if (uri.scheme != "content") return null
    return runCatching {
        val document = DocumentsContract.isDocumentUri(context, uri)
        val name = if (document) DocumentsContract.Document.COLUMN_DISPLAY_NAME else MediaStore.MediaColumns.DISPLAY_NAME
        val size = if (document) DocumentsContract.Document.COLUMN_SIZE else MediaStore.MediaColumns.SIZE
        val modified = if (document) DocumentsContract.Document.COLUMN_LAST_MODIFIED else MediaStore.MediaColumns.DATE_MODIFIED
        context.contentResolver.query(uri, arrayOf(name, size, modified), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val label = cursor.getString(0).orEmpty()
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (!mime.startsWith("video/") && !movieVideoName(label)) return@use null
            MovieMediaRef(uri.toString(), label, cursor.getLong(1), cursor.getLong(2).coerceAtLeast(0))
                .takeIf { NebulaMovieLibrary.validMedia(it) }
        }
    }.getOrNull()
}

private fun persistentMovie(context: Context, uri: Uri): MovieMediaRef? {
    val ref = inspectMovie(context, uri) ?: return null
    return runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ref
    }.getOrNull()
}

private fun coverBytes(context: Context, uri: Uri): ByteArray =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            require(read > 0 && out.size() + read <= NebulaMovieLibrary.MAX_COVER_BYTES)
            out.write(buffer, 0, read)
        }
        out.toByteArray().also { require(it.isNotEmpty()) }
    } ?: error("Cover unavailable")

private fun decodeCover(bytes: ByteArray): Bitmap {
    require(bytes.size in 1..NebulaMovieLibrary.MAX_COVER_BYTES)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096 &&
        bounds.outWidth.toLong() * bounds.outHeight <= 16_000_000L)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 440) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: error("Malformed cover")
}

// The sidecar is from the exact MediaStore folder of this local video, never
// a remote lookup. If the photo collection is not accessible, manual cover
// assignment works without asking for broad photo permission.
private fun matchingMovieCover(context: Context, movie: MovieRecord, indexed: DivxVideo?): Uri? {
    if (Build.VERSION.SDK_INT < 29 || indexed == null || !NebulaMovieLibrary.sameMedia(movie.media, indexed.movieRef())) return null
    val stem = indexed.name.substringBeforeLast('.', indexed.name)
    val filenames = arrayOf("$stem.jpg", "$stem.jpeg", "$stem.png", "$stem-poster.jpg", "$stem-poster.png", "$stem.poster.jpg")
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val relative = indexed.folderPath.trim('/').let { if (it.isEmpty()) "" else "$it/" }
    return runCatching {
        context.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID, MediaStore.MediaColumns.SIZE),
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME} IN (?,?,?,?,?,?)",
            arrayOf(relative, *filenames), null)?.use { cursor ->
            var found: Uri? = null
            while (cursor.moveToNext() && found == null) {
                if (cursor.getLong(1) in 1..NebulaMovieLibrary.MAX_COVER_BYTES.toLong())
                    found = Uri.withAppendedPath(collection, cursor.getLong(0).toString())
            }
            found
        }
    }.getOrNull()
}

private data class MovieShelfDialog(val operation: String, val id: String? = null)

@Composable
internal fun NebulaMovieShelfScreen(
    library: NebulaMovieLibrary, ui: MovieShelfUiState, videos: List<DivxVideo>, hasPermission: Boolean,
    scanning: Boolean, requestPermission: () -> Unit, onBack: () -> Unit, onPlay: (MovieRecord, DivxVideo) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<MovieRecord>>(emptyList()) }
    var shelves by remember { mutableStateOf<List<MovieShelf>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<MovieShelfDialog?>(null) }
    var coverTarget by remember { mutableStateOf<String?>(null) }
    var relinkTarget by remember { mutableStateOf<String?>(null) }
    var filterMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val indexed = remember(videos) { videos.associateBy { it.uri.toString() } }
    val displayFolders = remember(videos) { videos.map { it.folderPath }.distinct().sorted() }

    LaunchedEffect(library, ui.revision, ui.shelf, ui.continuing, ui.order, ui.query) {
        withContext(Dispatchers.IO) {
            library.shelves() to library.view(ui.shelf, ui.continuing, ui.order, ui.query)
        }.let { snapshot ->
            shelves = snapshot.first
            records = snapshot.second
            ui.page = ui.page.coerceIn(0, ((records.size - 1).coerceAtLeast(0)) / MOVIE_PAGE)
        }
    }
    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true; notice = null
        scope.launch {
            try { block(); ui.revision++ }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { notice = context.getString(R.string.movie_error) }
            finally { busy = false }
        }
    }
    fun report(result: MovieImport, extraUnavailable: Int = 0) {
        notice = context.getString(R.string.movie_import_result, result.added, result.existing, result.unavailable + extraUnavailable) +
            if (result.limited) " · " + context.getString(R.string.movie_limit) else ""
        ui.page = 0
    }

    val addDocuments = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) perform {
            val job = kotlin.coroutines.coroutineContext
            val selected = uris.take(NebulaMovieLibrary.MAX_MOVIES)
            val (result, missing) = withContext(Dispatchers.IO) {
                val actual = selected.mapNotNull { if(job.isActive) persistentMovie(context, it) else null }
                library.importMovies(actual, System.currentTimeMillis()) { !job.isActive } to (uris.size - actual.size)
            }
            report(result, missing)
        }
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = coverTarget; coverTarget = null
        if (uri != null && id != null) perform {
            val job = kotlin.coroutines.coroutineContext
            withContext(Dispatchers.IO) {
                MovieCoverDecoder.withPermit {
                    val bytes = coverBytes(context, uri)
                    val bitmap = decodeCover(bytes)
                    bitmap.recycle()
                    val ext = if (bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte()) "jpg" else "png"
                    library.setCover(id, ext, ByteArrayInputStream(bytes)) { !job.isActive }
                }
            }
        }
    }
    val pickRelink = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = relinkTarget; relinkTarget = null
        if (uri != null && id != null) perform {
            withContext(Dispatchers.IO) {
                val cleaned = persistentMovie(context, uri) ?: error("Unavailable")
                library.relink(id, cleaned)
            }
        }
    }
    fun addIndexed(selection: List<DivxVideo>) {
        perform {
            val job = kotlin.coroutines.coroutineContext
            val refs = selection.take(20_000).map { it.movieRef() }
            // The existing MediaStore scan supplied these refs. Avoid a new
            // provider query for every film in a large folder; cards and the
            // explicit play action check current identity independently.
            val result = withContext(Dispatchers.IO) {
                library.importMovies(refs, System.currentTimeMillis()) { !job.isActive }
            }
            report(if(selection.size > refs.size) result.copy(limited = true) else result)
        }
    }
    fun play(record: MovieRecord) {
        perform {
            val current = withContext(Dispatchers.IO) { inspectMovie(context, Uri.parse(record.media.uri)) }
            if (current == null || !NebulaMovieLibrary.sameMedia(record.media, current)) {
                notice = context.getString(R.string.movie_missing); return@perform
            }
            val uri = Uri.parse(current.uri)
            onPlay(record, DivxVideo(uri.lastPathSegment?.toLongOrNull() ?: record.id.hashCode().toLong(),
                record.title, indexed[current.uri]?.folderPath.orEmpty(), uri, current.bytes, current.modified))
        }
    }

    val pages = maxOf(1, (records.size + MOVIE_PAGE - 1) / MOVIE_PAGE)
    val shown = records.drop(ui.page * MOVIE_PAGE).take(MOVIE_PAGE)
    Column(Modifier.fillMaxSize().background(MovieShelfBack).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.explorer_action_back), color = MovieGold) }
            Text(stringResource(R.string.movie_library_title), fontSize = 24.sp, color = MovieGold, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { addDocuments.launch(arrayOf("video/*")) }, enabled = !busy) { Text(stringResource(R.string.movie_add_files)) }
            Button(onClick = { if (hasPermission) dialog = MovieShelfDialog("indexed") else requestPermission() },
                enabled = !busy && !scanning) { Text(stringResource(R.string.movie_add_indexed)) }
            Button(onClick = { if (hasPermission) dialog = MovieShelfDialog("folder") else requestPermission() },
                enabled = !busy && !scanning) { Text(stringResource(R.string.movie_add_folder)) }
            Button(onClick = { dialog = MovieShelfDialog("newShelf") }, enabled = !busy) { Text(stringResource(R.string.movie_shelf_new)) }
            if (ui.shelf != null) {
                TextButton(onClick = { dialog = MovieShelfDialog("renameShelf", ui.shelf) }, enabled = !busy) { Text(stringResource(R.string.movie_shelf_rename)) }
                TextButton(onClick = { dialog = MovieShelfDialog("deleteShelf", ui.shelf) }, enabled = !busy) { Text(stringResource(R.string.movie_shelf_delete)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { filterMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                    Text(if (ui.continuing) stringResource(R.string.movie_continue) else shelves.firstOrNull { it.id == ui.shelf }?.name
                        ?: stringResource(R.string.movie_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = filterMenu, onDismissRequest = { filterMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.movie_all)) }, onClick = {
                        ui.shelf = null; ui.continuing = false; ui.page = 0; filterMenu = false
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.movie_continue)) }, onClick = {
                        ui.shelf = null; ui.continuing = true; ui.page = 0; filterMenu = false
                    })
                    shelves.forEach { shelf -> DropdownMenuItem(text = { Text(shelf.name) }, onClick = {
                        ui.shelf = shelf.id; ui.continuing = false; ui.page = 0; filterMenu = false
                    }) }
                }
            }
            Box(Modifier.weight(1f)) {
                val sortLabels = listOf(stringResource(R.string.movie_sort_title), stringResource(R.string.movie_sort_added), stringResource(R.string.movie_sort_watched))
                OutlinedButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text(sortLabels[ui.order.ordinal], maxLines = 1, overflow = TextOverflow.Ellipsis) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    MovieOrder.entries.forEach { order -> DropdownMenuItem(text = { Text(sortLabels[order.ordinal]) }, onClick = {
                        ui.order = order; ui.page = 0; sortMenu = false
                    }) }
                }
            }
        }
        OutlinedTextField(value = ui.query, onValueChange = { ui.query = it.take(180); ui.page = 0 },
            placeholder = { Text(stringResource(R.string.movie_search)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), enabled = !busy)
        if (busy || ui.checkpointPending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (shown.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.movie_empty), color = MovieGold)
        } else LazyVerticalGrid(columns = GridCells.Adaptive(140.dp), modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { record ->
                MovieTile(record, library, indexed[record.media.uri], ui.revision, busy || ui.checkpointPending > 0,
                    onPlay = { play(record) }, onAction = { action ->
                        if (!busy) when(action) {
                            "cover" -> { coverTarget = record.id; pickCover.launch(arrayOf("image/jpeg", "image/png")) }
                            "clearCover" -> perform { withContext(Dispatchers.IO) { library.clearCover(record.id) } }
                            else -> dialog = MovieShelfDialog(action, record.id)
                        }
                    })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { ui.page-- }, enabled = ui.page > 0 && !busy) { Text("◀") }
            Text("${records.size} · ${ui.page + 1} / $pages", color = MovieGold)
            Button(onClick = { ui.page++ }, enabled = ui.page + 1 < pages && !busy) { Text("▶") }
        }
        notice?.let { Text(it, color = MovieGold, modifier = Modifier.padding(vertical = 4.dp)) }
        if (ui.checkpointError) Text(stringResource(R.string.movie_error), color = MovieGold)
    }

    dialog?.let { spec ->
        val record = records.firstOrNull { it.id == spec.id }
        val shelf = shelves.firstOrNull { it.id == spec.id }
        when (spec.operation) {
            "indexed" -> MovieIndexedPicker(videos, onDismiss = { dialog = null }, onAdd = { dialog = null; addIndexed(it) })
            "folder" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text(stringResource(R.string.movie_add_folder)) },
                text = { LazyColumn(Modifier.heightIn(max = 350.dp)) { items(displayFolders) { path ->
                    TextButton(onClick = {
                        dialog = null
                        addIndexed(videos.filter { it.folderPath == path || (path.isNotEmpty() && it.folderPath.startsWith("$path/")) })
                    }) { Text(path.ifBlank { "/" }) }
                } } }, confirmButton = {}, dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } })
            "newShelf", "renameShelf", "rename" -> {
                val title = when (spec.operation) {
                    "newShelf" -> stringResource(R.string.movie_shelf_new)
                    "renameShelf" -> stringResource(R.string.movie_shelf_rename)
                    else -> stringResource(R.string.movie_rename)
                }
                var value by remember(spec) { mutableStateOf(record?.title ?: shelf?.name.orEmpty()) }
                AlertDialog(onDismissRequest = { dialog = null }, title = { Text(title) },
                    text = { OutlinedTextField(value, { value = it.take(if(spec.operation == "rename") 180 else 100) }, singleLine = true) },
                    confirmButton = { TextButton(onClick = {
                        dialog = null
                        perform { withContext(Dispatchers.IO) {
                            when(spec.operation) {
                                "newShelf" -> library.createShelf(value)
                                "renameShelf" -> library.renameShelf(spec.id!!, value)
                                else -> library.rename(spec.id!!, value)
                            }
                        } }
                    }, enabled = value.isNotBlank()) { Text(stringResource(R.string.action_save)) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } })
            }
            "assign" -> {
                var checked by remember(spec) { mutableStateOf(record?.shelves.orEmpty()) }
                AlertDialog(onDismissRequest = { dialog = null }, title = { Text(stringResource(R.string.movie_assign)) },
                    text = { LazyColumn(Modifier.heightIn(max = 350.dp)) { items(shelves, key = { it.id }) { sh ->
                        Row(Modifier.fillMaxWidth().clickable { checked = if(sh.id in checked) checked - sh.id else checked + sh.id },
                            verticalAlignment = Alignment.CenterVertically) { Checkbox(sh.id in checked, onCheckedChange = null); Text(sh.name) }
                    } } }, confirmButton = { TextButton(onClick = {
                        dialog = null; perform { withContext(Dispatchers.IO) { library.assign(spec.id!!, checked) } }
                    }, enabled = checked.size <= NebulaMovieLibrary.MAX_MEMBERSHIPS) { Text(stringResource(R.string.action_save)) } },
                    dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } })
            }
            "remove", "deleteShelf", "relink" -> AlertDialog(onDismissRequest = { dialog = null },
                title = { Text(stringResource(if (spec.operation == "relink") R.string.movie_relink else R.string.movie_remove)) },
                text = { Text(stringResource(if (spec.operation == "relink") R.string.movie_relink_confirm else R.string.movie_remove_confirm)) },
                confirmButton = { TextButton(onClick = {
                    dialog = null
                    if(spec.operation == "relink") { relinkTarget = spec.id; pickRelink.launch(arrayOf("video/*")) }
                    else perform {
                        withContext(Dispatchers.IO) {
                            if(spec.operation == "deleteShelf") library.deleteShelf(spec.id!!) else library.remove(spec.id!!)
                        }
                        if(spec.operation == "deleteShelf") { ui.shelf = null; ui.continuing = false; ui.page = 0 }
                    }
                }) { Text(stringResource(R.string.action_ok)) } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } })
        }
    }
}

@Composable
private fun MovieIndexedPicker(videos: List<DivxVideo>, onDismiss: () -> Unit, onAdd: (List<DivxVideo>) -> Unit) {
    var search by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf<Set<String>>(emptySet()) }
    val shown = remember(videos, search) { videos.filter { it.name.contains(search, true) }.take(20_000) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.movie_add_indexed)) },
        text = {
            Column {
                OutlinedTextField(search, { search = it.take(180) }, placeholder = { Text(stringResource(R.string.movie_search)) }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(shown, key = { it.uri.toString() }) { v ->
                        val id = v.uri.toString()
                        Row(Modifier.fillMaxWidth().clickable {
                            if (id in checked) checked = checked - id
                            else if(checked.size < NebulaMovieLibrary.MAX_MOVIES) checked = checked + id
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(id in checked, onCheckedChange = null)
                            Text(v.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(videos.filter { it.uri.toString() in checked }) }, enabled = checked.isNotEmpty()) { Text("${stringResource(R.string.action_ok)} (${checked.size})") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun MovieTile(record: MovieRecord, library: NebulaMovieLibrary, indexed: DivxVideo?, revision: Int, busy: Boolean,
                      onPlay: () -> Unit, onAction: (String) -> Unit) {
    val context = LocalContext.current
    var menu by remember(record.id) { mutableStateOf(false) }
    val missing by produceState(false, record.media, revision) {
        value = withContext(Dispatchers.IO) { inspectMovie(context, Uri.parse(record.media.uri))?.let {
            !NebulaMovieLibrary.sameMedia(record.media, it)
        } ?: true }
    }
    val cover by produceState<Bitmap?>(null, record.cover, record.media, revision) {
        value = withContext(Dispatchers.IO) {
            MovieCoverDecoder.withPermit {
                runCatching {
                    val own = library.coverFor(record.id)
                    when {
                        own != null -> {
                            require(own.length() in 1..NebulaMovieLibrary.MAX_COVER_BYTES.toLong())
                            decodeCover(own.readBytes())
                        }
                        else -> matchingMovieCover(context, record, indexed)?.let { decodeCover(coverBytes(context, it)) }
                    }
                }.getOrNull()
            }
        }
    }
    Column(Modifier.fillMaxWidth().background(MovieWood, RoundedCornerShape(6.dp)).padding(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.70f).background(MovieShelfBack).clickable(enabled = !busy, onClick = onPlay),
            contentAlignment = Alignment.Center) {
            val bitmap = cover
            if (bitmap != null) Image(bitmap.asImageBitmap(), record.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.Movie, record.title, tint = MovieGold, modifier = Modifier.size(44.dp))
        }
        Text(record.title, color = MovieGold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (missing) Text(stringResource(R.string.movie_missing), color = MovieGold, fontSize = 12.sp)
        else if (record.continuing) Text("${record.position / 60_000} min", color = MovieGold, fontSize = 12.sp)
        Box(Modifier.fillMaxWidth()) {
            TextButton(onClick = { menu = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("⋯", color = MovieGold, fontSize = 20.sp) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf("rename" to R.string.movie_rename, "cover" to R.string.movie_cover,
                    "clearCover" to R.string.movie_clear_cover, "assign" to R.string.movie_assign,
                    "relink" to R.string.movie_relink, "remove" to R.string.movie_remove).forEach { (action, label) ->
                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { menu = false; onAction(action) })
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(5.dp).background(Color(0xFFAC713D)))
    }
}
