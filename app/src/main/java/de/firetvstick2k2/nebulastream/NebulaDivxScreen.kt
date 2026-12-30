package de.firetvstick2k2.nebulastream

import android.Manifest
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.media.AudioManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.os.Build
import android.view.View
import android.view.WindowManager
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import org.videolan.libvlc.util.VLCVideoLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private fun Context.findDivxActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findDivxActivity()
    else -> null
}

private val DivxBlue = Color(0xFF00A8FF)
private val DivxPanel = Color(0xFF080B12)
private val DivxMuted = Color(0xFF9AA9B8)

internal data class DivxVideo(
    val id: Long,
    val name: String,
    val folderPath: String,
    val uri: Uri,
    val size: Long,
    val modified: Long
)

private data class DivxFolder(
    val path: String,
    val name: String,
    val videos: List<DivxVideo>,
    val childFolders: List<DivxFolder>
)

@Composable
fun NebulaDivxScreen(onFullscreenChanged: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val permission = remember {
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    var videos by remember { mutableStateOf<List<DivxVideo>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var selectedVideo by remember { mutableStateOf<DivxVideo?>(null) }
    var playerQueue by remember { mutableStateOf<List<DivxVideo>>(emptyList()) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showCodecInfo by remember { mutableStateOf(false) }
    var movieShelfOpen by remember { mutableStateOf(false) }
    var selectedMovie by remember { mutableStateOf<MovieRecord?>(null) }
    var movieLibrary by remember { mutableStateOf<NebulaMovieLibrary?>(null) }
    var movieLibraryFailed by remember { mutableStateOf(false) }
    val movieUi = remember { MovieShelfUiState() }
    val movieWriter = remember { MovieCheckpointWriter() }
    LaunchedEffect(movieShelfOpen) {
        if(movieShelfOpen && movieLibrary == null) {
            movieLibraryFailed = false
            try {
                movieLibrary = withContext(Dispatchers.IO) {
                    NebulaMovieLibrary(java.io.File(context.filesDir, "movies"))
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { movieLibraryFailed = true }
        }
    }

    DisposableEffect(selectedVideo != null || movieShelfOpen) {
        onFullscreenChanged(selectedVideo != null || movieShelfOpen)
        onDispose { onFullscreenChanged(false) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) error = "Ohne Medienberechtigung kann Rocky Media Center keine Videoordner anzeigen."
    }

    LaunchedEffect(hasPermission, refreshToken) {
        if (hasPermission) {
            scanning = true
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    val pathColumn = if (Build.VERSION.SDK_INT >= 29) {
                        MediaStore.Video.Media.RELATIVE_PATH
                    } else {
                        MediaStore.Video.Media.DATA
                    }
                    val projection = arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        pathColumn,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_MODIFIED
                    )
                    val found = mutableListOf<DivxVideo>()
                    context.contentResolver.query(
                        collection, projection, null, null,
                        "${MediaStore.Video.Media.DISPLAY_NAME} COLLATE NOCASE ASC"
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                        // Use the same column selected for the current Android version.
                        val pathCol = cursor.getColumnIndexOrThrow(pathColumn)
                        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val rawPath = cursor.getString(pathCol).orEmpty()
                            val folderPath = if (Build.VERSION.SDK_INT >= 29) {
                                rawPath.trim('/')
                            } else {
                                // Convert the absolute file path into a stable folder path.
                                rawPath.substringBeforeLast('/', "").substringAfterLast("storage/emulated/0/")
                                    .ifBlank { "Interner Speicher" }.trim('/')
                            }
                            val uri = Uri.withAppendedPath(collection, id.toString())
                            found += DivxVideo(
                                id = id,
                                name = cursor.getString(nameCol).orEmpty(),
                                folderPath = folderPath,
                                uri = uri,
                                size = cursor.getLong(sizeCol),
                                modified = cursor.getLong(dateCol)
                            )
                        }
                    }
                    found
                }
            }
            result.onSuccess { videos = it }
                .onFailure { error = it.message ?: "Die Videobibliothek konnte nicht gelesen werden." }
            scanning = false
        }
    }

    val rootFolders = remember(videos) { buildDivxFolderTree(videos) }
    val currentFolder = remember(rootFolders, selectedFolderPath) {
        selectedFolderPath?.let { findDivxFolder(rootFolders, it) }
    }
    val parentPath = selectedFolderPath?.substringBeforeLast('/', "").orEmpty().ifBlank { null }

    if (selectedFolderPath != null && currentFolder == null) {
        LaunchedEffect(selectedFolderPath, rootFolders) { selectedFolderPath = null }
    }

    PublishNebulaHeaderActions(
        owner = "DivX",
        actions = if (selectedVideo == null && !movieShelfOpen) buildList {
            if (selectedFolderPath != null) add(NebulaHeaderAction("divx-back") {
                IconButton(onClick = { selectedFolderPath = parentPath }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Zurück", tint = DivxBlue)
                }
            })
            add(NebulaHeaderAction("divx-info") {
                IconButton(onClick = { showCodecInfo = true }) {
                    Icon(Icons.Default.Info, contentDescription = "Codec-Informationen", tint = DivxBlue)
                }
            })
            add(NebulaHeaderAction("divx-refresh") {
                IconButton(onClick = { refreshToken++ }, enabled = hasPermission && !scanning) {
                    Icon(Icons.Default.Refresh, contentDescription = "Aktualisieren", tint = DivxBlue)
                }
            })
        } else emptyList()
    )

    if (selectedVideo != null) {
        BackHandler { selectedVideo = null; selectedMovie = null }
        val record = selectedMovie
        val library = movieLibrary
        key(selectedVideo!!.uri) {
            DivxFullscreenPlayer(
                video = selectedVideo!!,
                queue = playerQueue,
                queueIndex = playerQueue.indexOf(selectedVideo).coerceAtLeast(0),
                movieResume = record?.position,
                onMovieProgress = if (record != null && library != null) { pos, duration, force ->
                    if (force && duration > 0L) movieUi.checkpointPending++
                    movieWriter.submit(library, record.media, pos, duration, force) { success ->
                        if (force && duration > 0L) movieUi.checkpointPending = (movieUi.checkpointPending - 1).coerceAtLeast(0)
                        movieUi.checkpointError = !success
                        movieUi.revision++
                    }
                } else null,
                onVideoChange = { index -> selectedVideo = playerQueue.getOrNull(index) },
                onClose = { selectedVideo = null; selectedMovie = null }
            )
        }
    } else if (movieShelfOpen) {
        BackHandler { movieShelfOpen = false }
        val library = movieLibrary
        if (library != null) {
            NebulaMovieShelfScreen(library, movieUi, videos, hasPermission, scanning,
                requestPermission = { permissionLauncher.launch(permission) },
                onBack = { movieShelfOpen = false },
                onPlay = { record, video -> selectedMovie = record; playerQueue = listOf(video); selectedVideo = video })
        } else {
            Column(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
                Button(onClick = { movieShelfOpen = false }) { Text(stringResource(R.string.explorer_action_back)) }
                if (movieLibraryFailed) Text(stringResource(R.string.movie_error), color = Color.White)
                else CircularProgressIndicator(color = DivxBlue)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Button(
                onClick = { movieShelfOpen = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            ) { Text(stringResource(R.string.movie_library_title), fontSize = 17.sp) }
            when {
                !hasPermission -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Movie, null, tint = DivxBlue, modifier = Modifier.size(54.dp))
                    Text(stringResource(R.string.divx_allow_access), color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "Rocky Media Center benötigt die Android-Medienberechtigung, um deine Videoordner automatisch einzulesen.",
                        color = DivxMuted
                    )
                    Button(onClick = { permissionLauncher.launch(permission) }) { Text(stringResource(R.string.divx_grant_permission)) }
                }
                scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DivxBlue)
                }
                error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(error!!, color = DivxMuted)
                }
                else -> {
                    val visibleFolders = currentFolder?.childFolders ?: rootFolders
                    val visibleVideos = currentFolder?.videos.orEmpty()
                    if (visibleFolders.isEmpty() && visibleVideos.isEmpty()) {
                        EmptyDivx(if (currentFolder == null) "Keine Videos gefunden." else "Dieser Ordner enthält keine Videos.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(visibleFolders, key = { "folder:${it.path}" }) { folder ->
                                Row(
                                    Modifier.fillMaxWidth().background(DivxPanel, RoundedCornerShape(10.dp))
                                        .clickable { selectedFolderPath = folder.path }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, null, tint = DivxBlue, modifier = Modifier.size(48.dp))
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                        val count = countDivxVideos(folder)
                                        Text(
                                            "$count Videos · ${formatDivxSize(totalDivxSize(folder))}",
                                            color = DivxMuted,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                            items(visibleVideos, key = { "video:${it.id}" }) { video ->
                                Row(
                                    Modifier.fillMaxWidth().background(DivxPanel, RoundedCornerShape(9.dp))
                                        .clickable { selectedMovie = null; playerQueue = visibleVideos; selectedVideo = video }
                                        .padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Movie, null, tint = DivxBlue, modifier = Modifier.size(38.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(video.name, color = Color.White, maxLines = 2, fontWeight = FontWeight.Medium)
                                        Text(formatDivxSize(video.size), color = DivxMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCodecInfo) {
        CodecInfoDialog(onDismiss = { showCodecInfo = false })
    }
}

@Composable
private fun CodecInfoDialog(onDismiss: () -> Unit) {
    val codecs = remember { NebulaCodecInventory.scan().filterNot { it.isEncoder } }
    val video = remember(codecs) { codecs.filter { it.mimeType.startsWith("video/", true) } }
    val audio = remember(codecs) { codecs.filter { it.mimeType.startsWith("audio/", true) } }
    val hardwareCount = codecs.count { it.isHardwareAccelerated == true }
    val softwareCount = codecs.count { it.isSoftwareOnly == true }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DivxPanel,
        title = { Text(stringResource(R.string.divx_device_codecs), color = DivxBlue, fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("${video.size} ${stringResource(R.string.divx_video_entries)} · ${audio.size} ${stringResource(R.string.divx_audio_entries)}", color = Color.White)
                Text(stringResource(R.string.divx_codec_counts, hardwareCount, softwareCount), color = DivxMuted, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    item { Text(stringResource(R.string.divx_video), color = DivxBlue, fontWeight = FontWeight.Bold) }
                    items(video, key = { "v:${it.codecName}:${it.mimeType}" }) { codec -> CodecInfoRow(codec) }
                    item { Text(stringResource(R.string.divx_audio), color = DivxBlue, fontWeight = FontWeight.Bold) }
                    items(audio, key = { "a:${it.codecName}:${it.mimeType}" }) { codec -> CodecInfoRow(codec) }
                }
                Text(stringResource(R.string.divx_codec_note), color = DivxMuted, fontSize = 11.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.divx_close), color = DivxBlue) } }
    )
}

@Composable
private fun CodecInfoRow(codec: NebulaCodecEntry) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF111722), RoundedCornerShape(7.dp)).padding(8.dp)) {
        Text(codec.mimeType, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(codec.codecName, color = DivxMuted, fontSize = 11.sp)
        val kind = when {
            codec.isHardwareAccelerated == true -> "Hardware"
            codec.isSoftwareOnly == true -> "Software"
            else -> "Nicht klassifiziert"
        }
        Text(kind, color = if (codec.isHardwareAccelerated == true) Color(0xFF65D68A) else DivxMuted, fontSize = 10.sp)
    }
}

private fun buildDivxFolderTree(videos: List<DivxVideo>): List<DivxFolder> {
    class MutableFolder(val path: String, val name: String) {
        val videos = mutableListOf<DivxVideo>()
        val children = linkedMapOf<String, MutableFolder>()
    }
    val roots = linkedMapOf<String, MutableFolder>()
    videos.forEach { video ->
        val segments = video.folderPath.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) {
            roots.getOrPut("Interner Speicher") { MutableFolder("Interner Speicher", "Interner Speicher") }
                .videos += video
        } else {
            var current: MutableFolder? = null
            var accumulated = ""
            segments.forEach { segment ->
                accumulated = if (accumulated.isEmpty()) segment else "$accumulated/$segment"
                current = if (current == null) {
                    roots.getOrPut(accumulated) { MutableFolder(accumulated, segment) }
                } else {
                    current!!.children.getOrPut(accumulated) { MutableFolder(accumulated, segment) }
                }
            }
            current?.videos?.add(video)
        }
    }
    fun freeze(folder: MutableFolder): DivxFolder = DivxFolder(
        path = folder.path,
        name = folder.name,
        videos = folder.videos.sortedBy { it.name.lowercase(Locale.ROOT) },
        childFolders = folder.children.values.sortedBy { it.name.lowercase(Locale.ROOT) }.map(::freeze)
    )
    return roots.values.sortedBy { it.name.lowercase(Locale.ROOT) }.map(::freeze)
}

private fun findDivxFolder(folders: List<DivxFolder>, path: String): DivxFolder? {
    folders.forEach { folder ->
        if (folder.path == path) return folder
        findDivxFolder(folder.childFolders, path)?.let { return it }
    }
    return null
}

private fun countDivxVideos(folder: DivxFolder): Int =
    folder.videos.size + folder.childFolders.sumOf(::countDivxVideos)

private fun totalDivxSize(folder: DivxFolder): Long =
    folder.videos.sumOf { it.size } + folder.childFolders.sumOf(::totalDivxSize)

@Composable
private fun EmptyDivx(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = DivxMuted)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun DivxFullscreenPlayer(
    video: DivxVideo,
    queue: List<DivxVideo>,
    queueIndex: Int,
    movieResume: Long? = null,
    onMovieProgress: ((Long, Long, Boolean) -> Unit)? = null,
    onVideoChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findDivxActivity() }
    val pipActivity = activity as? MainActivity
    val inPipMode = pipActivity?.isInPipMode == true
    DisposableEffect(pipActivity, video.uri) {
        pipActivity?.setVideoPipActive(true)
        onDispose { pipActivity?.setVideoPipActive(false) }
    }
    DisposableEffect(activity) {
        val previousOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (previousOrientation != null) activity?.requestedOrientation = previousOrientation
        }
    }
    val playerWindow = activity?.window
    DisposableEffect(playerWindow) {
        val decorView = playerWindow?.decorView
        val previousVisibility = decorView?.systemUiVisibility ?: 0
        val previousBrightness = playerWindow?.attributes?.screenBrightness ?: -1f
        val immersiveFlags = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        decorView?.systemUiVisibility = immersiveFlags
        onDispose {
            decorView?.systemUiVisibility = previousVisibility
            playerWindow?.let { window ->
                val attrs = window.attributes
                attrs.screenBrightness = previousBrightness
                window.attributes = attrs
            }
        }
    }

    val prefs = remember(context) { context.getSharedPreferences("nebula_divx_resume", Activity.MODE_PRIVATE) }
    val resumeKey = remember(video.uri) { "position_${video.uri}" }
    val player = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.uri))
            prepare()
            val savedPosition = movieResume ?: prefs.getLong(resumeKey, 0L)
            if (savedPosition > 5_000L) seekTo(savedPosition)
            playWhenReady = true
        }
    }
    var playbackEngine by remember(video.uri) { mutableStateOf("Media3") }
    var vlcErrorMessage by remember(video.uri) { mutableStateOf<String?>(null) }
    var vlcSession by remember(video.uri) { mutableStateOf<NebulaLibVlcSession?>(null) }
    var controlsVisible by remember { mutableStateOf(false) }
    var vlcPositionMs by remember(video.uri) { mutableLongStateOf(0L) }
    var vlcDurationMs by remember(video.uri) { mutableLongStateOf(0L) }
    var vlcIsPlaying by remember(video.uri) { mutableStateOf(false) }
    fun media3ScreenState(): Boolean = VideoScreenWakePolicy.playback(
        isPlaying = player.isPlaying,
        playWhenReady = player.playWhenReady,
        buffering = player.playbackState == androidx.media3.common.Player.STATE_BUFFERING,
        failed = player.playerError != null,
        suppressed = player.playbackSuppressionReason != androidx.media3.common.Player.PLAYBACK_SUPPRESSION_REASON_NONE
    )
    var media3KeepsScreen by remember(video.uri) { mutableStateOf(media3ScreenState()) }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                media3KeepsScreen = media3ScreenState()
            }
        }
        player.addListener(listener)
        media3KeepsScreen = media3ScreenState()
        onDispose { runCatching { player.removeListener(listener) } }
    }
    val keepDivxScreenOn = if (playbackEngine == "LibVLC") vlcIsPlaying && vlcErrorMessage == null else media3KeepsScreen
    DisposableEffect(playerWindow, keepDivxScreenOn) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val ownsFlag = playerWindow != null && keepDivxScreenOn && (playerWindow.attributes.flags and flag) == 0
        if (ownsFlag) playerWindow?.addFlags(flag)
        onDispose { if (ownsFlag) playerWindow?.clearFlags(flag) }
    }
    val latestVlcSession by rememberUpdatedState(vlcSession)
    val latestEngine by rememberUpdatedState(playbackEngine)
    val latestVlcPosition by rememberUpdatedState(vlcPositionMs)
    val latestVlcDuration by rememberUpdatedState(vlcDurationMs)
    // The callback is captured for this keyed player, not a later track.
    val movieCheckpoint = remember(video.uri) { onMovieProgress }
    var movieReadyMeasured by remember(video.uri) { mutableStateOf(false) }
    var vlcEnded by remember(video.uri) { mutableStateOf(false) }
    val latestVlcEnded by rememberUpdatedState(vlcEnded)
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED && latestEngine == "Media3" && player.duration > 0L)
                    movieCheckpoint?.invoke(0L, player.duration, true)
            }
        }
        if (movieCheckpoint != null) player.addListener(listener)
        onDispose { if (movieCheckpoint != null) runCatching { player.removeListener(listener) } }
    }
    LaunchedEffect(player, playbackEngine, vlcSession) {
        if (movieCheckpoint == null) return@LaunchedEffect
        while (true) {
            val position = if (playbackEngine == "LibVLC") vlcSession?.currentPositionMs() ?: 0L else player.currentPosition
            val duration = if (playbackEngine == "LibVLC") vlcSession?.durationMs() ?: 0L else player.duration
            val ready = if (playbackEngine == "LibVLC") duration > 0 else
                player.playbackState == androidx.media3.common.Player.STATE_READY ||
                    player.playbackState == androidx.media3.common.Player.STATE_ENDED
            if (ready && duration > 0L) {
                movieReadyMeasured = true
                movieCheckpoint(position, duration, false)
                kotlinx.coroutines.delay(15_000)
            } else kotlinx.coroutines.delay(800)
        }
    }
    LaunchedEffect(playbackEngine, player) {
        if (playbackEngine == "Media3") {
            vlcSession?.currentPositionMs()?.takeIf { it > 0L }?.let { player.seekTo(it) }
            vlcSession?.release()
            vlcSession = null
            player.play()
        } else {
            controlsVisible = true
        }
        // Keep Media3 alive until LibVLC reports Playing; this avoids a dead
        // hand-off if the LibVLC surface has not attached or startup fails.
    }
    DisposableEffect(video.uri) {
        onDispose { latestVlcSession?.release() }
    }
    LaunchedEffect(playbackEngine, vlcSession) {
        while (playbackEngine == "LibVLC" && vlcSession != null) {
            vlcPositionMs = vlcSession?.currentPositionMs() ?: 0L
            vlcDurationMs = vlcSession?.durationMs() ?: 0L
            vlcIsPlaying = vlcSession?.isPlaying() == true
            kotlinx.coroutines.delay(300)
        }
    }
    LaunchedEffect(controlsVisible, playbackEngine, vlcIsPlaying) {
        if (controlsVisible && playbackEngine == "LibVLC" && vlcIsPlaying) {
            kotlinx.coroutines.delay(4_000)
            controlsVisible = false
        }
    }
    DisposableEffect(player, resumeKey) {
        onDispose {
            if (movieCheckpoint != null) {
                val position = if (latestEngine == "LibVLC") (if(latestVlcEnded) 0L else latestVlcPosition) else player.currentPosition
                val duration = if (latestEngine == "LibVLC") latestVlcDuration else player.duration
                val ready = latestEngine == "LibVLC" || movieReadyMeasured ||
                    player.playbackState == androidx.media3.common.Player.STATE_READY || player.playbackState == androidx.media3.common.Player.STATE_ENDED
                if (ready && duration > 0L) movieCheckpoint(position, duration, true)
            } else {
                val position = player.currentPosition
                if (position > 5_000L && player.duration > 0L && position < player.duration - 10_000L) {
                    prefs.edit().putLong(resumeKey, position).apply()
                } else prefs.edit().remove(resumeKey).apply()
            }
            player.release()
        }
    }

    var gestureMessage by remember { mutableStateOf<String?>(null) }
    var aspectModeIndex by remember(video.uri) { mutableIntStateOf(0) }
    val aspectModes = listOf(
        "Anpassen" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
        "Füllen" to AspectRatioFrameLayout.RESIZE_MODE_FILL,
        "Zoom" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    )
    val playbackSpeeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    var playbackSpeedIndex by remember(video.uri) { mutableIntStateOf(1) }
    val audioManager = remember(context) { context.getSystemService(Activity.AUDIO_SERVICE) as AudioManager }
    var gestureOverlay by remember { mutableStateOf<String?>(null) }

    vlcErrorMessage?.let { message ->
        LaunchedEffect(message) {
            // Keep the diagnostic visible long enough for a screenshot.
            kotlinx.coroutines.delay(15_000)
            if (vlcErrorMessage == message) vlcErrorMessage = null
        }
        AlertDialog(
            onDismissRequest = { vlcErrorMessage = null },
            containerColor = DivxPanel,
            title = { Text(stringResource(R.string.divx_libvlc_error_title), color = Color(0xFFFFB74D), fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.divx_libvlc_failed), color = Color.White)
                    Text(message, color = Color(0xFFFFD6A0), fontSize = 12.sp)
                    Text(stringResource(R.string.divx_libvlc_log_hint), color = DivxBlue, fontSize = 11.sp)
                    Text(stringResource(R.string.divx_libvlc_timeout), color = DivxMuted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { vlcErrorMessage = null }) {
                    Text(stringResource(R.string.action_close), color = DivxBlue)
                }
            }
        )
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (playbackEngine == "LibVLC") {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    VLCVideoLayout(viewContext).also { layout ->
                        layout.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(view: View) {
                                if (vlcSession == null) {
                                    vlcSession = runCatching {
                                        NebulaLibVlcSession(
                                            viewContext, layout, video.uri,
                                            initialPositionMs = player.currentPosition,
                                            onPlaying = { vlcEnded = false; player.pause() },
                                            onEnded = { duration ->
                                                vlcEnded = true
                                                if (latestEngine == "LibVLC") movieCheckpoint?.invoke(0L, maxOf(duration, latestVlcDuration), true)
                                            },
                                            onError = { message ->
                                                vlcErrorMessage = "LibVLC meldet einen Wiedergabefehler.\n$message"
                                            }
                                        )
                                    }.getOrElse { failure ->
                                        vlcErrorMessage = "LibVLC konnte nicht gestartet werden.\n${failure.javaClass.simpleName}: ${failure.message ?: "Keine Fehlerbeschreibung"}"
                                        null
                                    }
                                }
                            }
                            override fun onViewDetachedFromWindow(view: View) {
                                vlcSession?.release()
                                vlcSession = null
                            }
                        })
                    }
                },
                update = { }
            )
        } else AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    resizeMode = aspectModes[aspectModeIndex].second
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == View.VISIBLE
                        }
                    )
                    val detector = GestureDetector(viewContext, object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            val delta = if (e.x < width / 2f) -10_000L else 10_000L
                            player.seekTo((player.currentPosition + delta).coerceAtLeast(0L))
                            gestureOverlay = if (delta < 0) "−10 Sekunden" else "+10 Sekunden"
                            return true
                        }

                        override fun onScroll(
                            e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float
                        ): Boolean {
                            val start = e1 ?: return false
                            if (start.x < width * 0.18f) {
                                val attrs = playerWindow?.attributes ?: return false
                                val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                attrs.screenBrightness = (current - distanceY / height.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                                playerWindow.attributes = attrs
                                gestureOverlay = "Helligkeit ${(attrs.screenBrightness * 100).toInt()}%"
                                return true
                            }
                            if (start.x > width * 0.82f) {
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val step = if (distanceY < 0) 1 else -1
                                val next = (current + step).coerceIn(0, max)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                gestureOverlay = "Lautstärke ${(next * 100 / max.coerceAtLeast(1))}%"
                                return true
                            }
                            return false
                        }
                    })
                    setOnTouchListener { _, event ->
                        detector.onTouchEvent(event)
                        false
                    }
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = aspectModes[aspectModeIndex].second
                view.setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener { visibility ->
                        controlsVisible = visibility == View.VISIBLE
                    }
                )
            }
        )

        if (playbackEngine == "LibVLC") {
            Box(Modifier.fillMaxSize().pointerInput(playbackEngine) {
                detectTapGestures { controlsVisible = !controlsVisible }
            })
        }

        gestureOverlay?.let { message ->
            LaunchedEffect(message) {
                kotlinx.coroutines.delay(850)
                if (gestureOverlay == message) gestureOverlay = null
            }
            Surface(
                modifier = Modifier.align(Alignment.Center),
                color = Color(0xCC080B12),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(message, color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }

        if (controlsVisible && !inPipMode) {
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.clickable {
                        playbackEngine = if (playbackEngine == "Media3") "LibVLC" else "Media3"
                    },
                    color = Color(0xCC080B12), shape = RoundedCornerShape(20.dp)
                ) {
                    Text(playbackEngine, color = if (playbackEngine == "LibVLC") DivxBlue else Color.White,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                }
                Surface(
                    modifier = Modifier.clickable {
                        playbackSpeedIndex = (playbackSpeedIndex + 1) % playbackSpeeds.size
                        player.setPlaybackSpeed(playbackSpeeds[playbackSpeedIndex])
                    },
                    color = Color(0xCC080B12), shape = RoundedCornerShape(20.dp)
                ) {
                    Text("${playbackSpeeds[playbackSpeedIndex]}×", color = Color.White,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                }
                Surface(
                    modifier = Modifier.clickable {
                        aspectModeIndex = (aspectModeIndex + 1) % aspectModes.size
                    },
                    color = Color(0xCC080B12), shape = RoundedCornerShape(20.dp)
                ) {
                    Text(aspectModes[aspectModeIndex].first, color = Color.White,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                }
            }
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (queueIndex > 0) {
                    IconButton(onClick = { onVideoChange(queueIndex - 1) },
                        modifier = Modifier.background(Color(0x99080B12), RoundedCornerShape(50))) {
                        Icon(Icons.Default.ArrowBack, "Vorheriges Video", tint = Color.White)
                    }
                }
                if (queueIndex < queue.lastIndex) {
                    IconButton(onClick = { onVideoChange(queueIndex + 1) },
                        modifier = Modifier.background(Color(0x99080B12), RoundedCornerShape(50))) {
                        Icon(Icons.Default.ArrowBack, "Nächstes Video", tint = Color.White,
                            modifier = Modifier.offset(x = 1.dp))
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.background(Color(0x99080B12), RoundedCornerShape(50))
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.divx_close_playback), tint = Color.White)
                }
            }
            if (playbackEngine == "LibVLC") {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color(0xD9080B12)).padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Slider(
                        value = if (vlcDurationMs > 0L) (vlcPositionMs.toFloat() / vlcDurationMs).coerceIn(0f, 1f) else 0f,
                        onValueChange = { fraction ->
                            if (vlcDurationMs > 0L) {
                                vlcPositionMs = (fraction * vlcDurationMs).toLong()
                                vlcSession?.seekTo(vlcPositionMs)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatVlcTime(vlcPositionMs), color = Color.White, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { vlcSession?.seekTo(vlcPositionMs - 10_000L) }) {
                                Text("−10", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = {
                                if (vlcIsPlaying) vlcSession?.pause() else vlcSession?.play()
                                vlcIsPlaying = !vlcIsPlaying
                                controlsVisible = true
                            }) {
                                Text(if (vlcIsPlaying) "Ⅱ" else "▶", color = DivxBlue, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { vlcSession?.seekTo(vlcPositionMs + 10_000L) }) {
                                Text("+10", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(formatVlcTime(vlcDurationMs), color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun formatVlcTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
}

private fun formatDivxSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.GERMANY, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.GERMANY, "%.0f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.GERMANY, "%.0f kB", bytes / 1024.0)
}
