package de.firetvstick2k2.nebulastream

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.media.AudioManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.os.Build
import android.view.View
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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val DivxBlue = Color(0xFF00A8FF)
private val DivxPanel = Color(0xFF080B12)
private val DivxMuted = Color(0xFF9AA9B8)

private data class DivxVideo(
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
fun NebulaDivxScreen() {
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

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) error = "Ohne Medienberechtigung kann NEBULA keine Videoordner anzeigen."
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

    if (selectedVideo != null) {
        Dialog(
            onDismissRequest = { selectedVideo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            DivxFullscreenPlayer(
                video = selectedVideo!!,
                queue = playerQueue,
                queueIndex = playerQueue.indexOf(selectedVideo).coerceAtLeast(0),
                onVideoChange = { index -> selectedVideo = playerQueue.getOrNull(index) },
                onClose = { selectedVideo = null }
            )
        }
        BackHandler { selectedVideo = null }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.fillMaxWidth().background(DivxPanel).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedFolderPath != null) {
                    IconButton(onClick = { selectedFolderPath = parentPath }) {
                        Icon(Icons.Default.ArrowBack, "Zurück", tint = DivxBlue)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("NEBULA DIVX", color = DivxBlue, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text(currentFolder?.name ?: "VIDEOORDNER", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { refreshToken++ }, enabled = hasPermission && !scanning) {
                    Icon(Icons.Default.Refresh, "Aktualisieren", tint = DivxBlue)
                }
            }

            when {
                !hasPermission -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Movie, null, tint = DivxBlue, modifier = Modifier.size(54.dp))
                    Text("Zugriff auf Videos erlauben", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "NEBULA benötigt die Android-Medienberechtigung, um deine Videoordner automatisch einzulesen.",
                        color = DivxMuted
                    )
                    Button(onClick = { permissionLauncher.launch(permission) }) { Text("Berechtigung erteilen") }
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
                                        .clickable { playerQueue = visibleVideos; selectedVideo = video }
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
    onVideoChange: (Int) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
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
    val composeView = LocalView.current
    val dialogWindow = (composeView.parent as? DialogWindowProvider)?.window
    DisposableEffect(dialogWindow) {
        val decorView = dialogWindow?.decorView
        val previousVisibility = decorView?.systemUiVisibility ?: 0
        val previousBrightness = dialogWindow?.attributes?.screenBrightness ?: -1f
        val immersiveFlags = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        decorView?.systemUiVisibility = immersiveFlags
        onDispose {
            decorView?.systemUiVisibility = previousVisibility
            dialogWindow?.let { window ->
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
            val savedPosition = prefs.getLong(resumeKey, 0L)
            if (savedPosition > 5_000L) seekTo(savedPosition)
            playWhenReady = true
        }
    }
    DisposableEffect(player, resumeKey) {
        onDispose {
            val position = player.currentPosition
            if (position > 5_000L && player.duration > 0L && position < player.duration - 10_000L) {
                prefs.edit().putLong(resumeKey, position).apply()
            } else {
                prefs.edit().remove(resumeKey).apply()
            }
            player.release()
        }
    }

    var controlsVisible by remember { mutableStateOf(false) }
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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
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
                                val attrs = dialogWindow?.attributes ?: return false
                                val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                attrs.screenBrightness = (current - distanceY / height.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                                dialogWindow.attributes = attrs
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
                    Icon(Icons.Default.Close, contentDescription = "Wiedergabe schließen", tint = Color.White)
                }
            }
        }
    }
}

private fun formatDivxSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.GERMANY, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.GERMANY, "%.0f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.GERMANY, "%.0f kB", bytes / 1024.0)
}
