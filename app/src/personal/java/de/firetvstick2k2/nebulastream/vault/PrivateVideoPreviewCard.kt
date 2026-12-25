package de.firetvstick2k2.nebulastream.vault

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.firetvstick2k2.nebulastream.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

internal object PrivateVideoPreviewPolicy {
    const val MAX_EDGE = 360
    // Reject malformed dimensions and giant decoder sources. Native scaled
    // retrieval is used only on API 27+; API 26 stays a neutral placeholder.
    fun scaledSize(width: Int, height: Int): Pair<Int, Int>? {
        if(width !in 1..8192 || height !in 1..8192 || width.toLong() * height > 36_000_000L) return null
        val scale = minOf(1.0, MAX_EDGE.toDouble() / maxOf(width, height))
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }
}

private val PrivateFrameDecoder = Semaphore(1)

private fun loadPrivateVideoFrame(file: File, folder: File, length: Long, modified: Long): Bitmap? {
    if (Build.VERSION.SDK_INT < 27 || length <= 0L) return null
    return runCatching {
        require(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
        require(file.canonicalFile.parentFile == folder.canonicalFile && file.length() == length && file.lastModified() == modified)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return@runCatching null
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return@runCatching null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (w, h) = PrivateVideoPreviewPolicy.scaledSize(
                if(rotation == 90 || rotation == 270) height else width,
                if(rotation == 90 || rotation == 270) width else height
            ) ?: return@runCatching null
            val frame = retriever.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
                ?: retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
            // Never hand the UI an unexpectedly large or changed-file bitmap.
            if (frame != null && (frame.width > PrivateVideoPreviewPolicy.MAX_EDGE ||
                    frame.height > PrivateVideoPreviewPolicy.MAX_EDGE ||
                    file.length() != length || file.lastModified() != modified)) {
                frame.recycle(); null
            } else frame
        } finally { retriever.release() }
    }.getOrNull()
}

@Composable
internal fun PrivateVideoPreviewCard(file: File, folder: File, selected: Boolean, busy: Boolean,
                                    sizeLabel: String, onSelect: (Boolean) -> Unit, onOpen: () -> Unit,
                                    onExport: () -> Unit, onDelete: () -> Unit) {
    val length = file.length()
    val modified = file.lastModified()
    val thumbnail by produceState<Bitmap?>(null, file.absolutePath, length, modified) {
        value = null
        value = withContext(Dispatchers.IO) {
            PrivateFrameDecoder.withPermit { loadPrivateVideoFrame(file, folder, length, modified) }
        }
        // State leaves composition with the lazy card. No app cache, no
        // directory thumbnails, no external gallery and no eager preloading.
        awaitDispose { value = null }
    }
    val blue = Color(0xFF00A8FF)
    val markTitle = stringResource(R.string.private_video_mark)
    Surface(color = Color(0xFF101A27), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Color.Black, RoundedCornerShape(8.dp))) {
                Box(Modifier.fillMaxSize().clickable(enabled = !busy, onClick = onOpen), contentAlignment = Alignment.Center) {
                    val bitmap = thumbnail
                    if (bitmap != null) Image(bitmap = bitmap.asImageBitmap(), contentDescription = file.name,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("▶", color = blue, fontSize = 38.sp)
                        Text(stringResource(R.string.private_video_open), color = Color(0xFF9EADBC), fontSize = 13.sp)
                    }
                }
                Surface(color = Color(0xDC101A27), shape = RoundedCornerShape(bottomEnd = 8.dp),
                    modifier = Modifier.align(Alignment.TopStart)) {
                    Checkbox(checked = selected, onCheckedChange = onSelect, enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = markTitle })
                }
                Surface(color = Color(0xDC101A27), shape = RoundedCornerShape(topStart = 8.dp),
                    modifier = Modifier.align(Alignment.BottomEnd)) {
                    Text("▶", color = blue, fontSize = 19.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            Text(file.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(sizeLabel, color = Color(0xFF9EADBC), fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onExport, enabled = !busy, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(stringResource(R.string.private_video_export), color = blue)
                }
                TextButton(onClick = onDelete, enabled = !busy, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(stringResource(R.string.menu_delete), color = Color(0xFFFF8A80))
                }
            }
        }
    }
}
