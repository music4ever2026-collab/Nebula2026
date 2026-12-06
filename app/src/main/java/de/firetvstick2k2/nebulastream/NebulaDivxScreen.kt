package de.firetvstick2k2.nebulastream

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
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
    val folder: String,
    val uri: Uri,
    val size: Long,
    val modified: Long
)

private data class DivxFolder(val name: String, val videos: List<DivxVideo>)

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
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedVideo by remember { mutableStateOf<DivxVideo?>(null) }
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
                        val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.RELATIVE_PATH)
                        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val mediaPath = cursor.getString(pathCol).orEmpty().trimEnd('/')
                            val folder = if (Build.VERSION.SDK_INT >= 29) {
                                mediaPath.substringAfterLast('/').ifBlank { "Interner Speicher" }
                            } else {
                                mediaPath.substringAfterLast('/').ifBlank { "Interner Speicher" }
                            }
                            val uri = Uri.withAppendedPath(collection, id.toString())
                            found += DivxVideo(id, cursor.getString(nameCol).orEmpty(), folder, uri,
                                cursor.getLong(sizeCol), cursor.getLong(dateCol))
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

    val folders = remember(videos) {
        videos.groupBy { it.folder }.map { (name, entries) -> DivxFolder(name, entries) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }
    val currentFolder = folders.firstOrNull { it.name == selectedFolder }

    if (selectedVideo != null) {
        Dialog(
            onDismissRequest = { selectedVideo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            DivxFullscreenPlayer(video = selectedVideo!!, onClose = { selectedVideo = null })
        }
        BackHandler { selectedVideo = null }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.fillMaxWidth().background(DivxPanel).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedFolder != null) {
                    IconButton(onClick = { selectedFolder = null }) {
                        Icon(Icons.Default.ArrowBack, "Zurück", tint = DivxBlue)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("NEBULA DIVX", color = DivxBlue, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text(selectedFolder ?: "VIDEOORDNER", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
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
                    Text("NEBULA benötigt die Android-Medienberechtigung, um deine Videoordner automatisch einzulesen.",
                        color = DivxMuted)
                    Button(onClick = { permissionLauncher.launch(permission) }) { Text("Berechtigung erteilen") }
                }
                scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DivxBlue)
                }
                error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(error!!, color = DivxMuted)
                }
                selectedFolder == null -> {
                    if (folders.isEmpty()) EmptyDivx("Keine Videos gefunden.")
                    else LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(folders, key = { it.name }) { folder ->
                            Row(
                                Modifier.fillMaxWidth().background(DivxPanel, RoundedCornerShape(10.dp))
                                    .clickable { selectedFolder = folder.name }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Folder, null, tint = DivxBlue, modifier = Modifier.size(48.dp))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(folder.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${folder.videos.size} Videos · ${formatDivxSize(folder.videos.sumOf { it.size })}",
                                        color = DivxMuted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                currentFolder != null -> LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(currentFolder.videos, key = { it.id }) { video ->
                        Row(
                            Modifier.fillMaxWidth().background(DivxPanel, RoundedCornerShape(9.dp))
                                .clickable { selectedVideo = video }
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

@Composable
private fun EmptyDivx(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = DivxMuted)
    }
}

@Composable
private fun DivxFullscreenPlayer(video: DivxVideo, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            update = { it.player = player }
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                .background(Color(0x99080B12), RoundedCornerShape(50))
        ) {
            Icon(Icons.Default.Close, contentDescription = "Wiedergabe schließen", tint = Color.White)
        }
    }
}

private fun formatDivxSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.GERMANY, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.GERMANY, "%.0f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.GERMANY, "%.0f kB", bytes / 1024.0)
}
