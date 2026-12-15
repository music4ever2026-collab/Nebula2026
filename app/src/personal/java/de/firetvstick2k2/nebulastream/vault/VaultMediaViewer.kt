package de.firetvstick2k2.nebulastream.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
internal fun VaultImageViewer(
    files: List<VaultSafContainerStore.ExtractedFile>,
    initialIndex: Int,
    onClose: () -> Unit
) {
    if (files.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            TextButton(onClick = onClose) { Text("Schließen") }
        }
        return
    }

    val start = initialIndex.coerceIn(0, files.lastIndex)
    val pagerState = rememberPagerState(initialPage = start, pageCount = { files.size })
    val pagerScope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { page -> files[page].name }
        ) { page ->
            var scale by remember(files[page].file.absolutePath) { mutableFloatStateOf(1f) }
            var offset by remember(files[page].file.absolutePath) { mutableStateOf(Offset.Zero) }
            AsyncImage(
                model = files[page].file,
                contentDescription = files[page].name,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .pointerInput(files[page].file.absolutePath) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (nextScale <= 1f) Offset.Zero else offset + pan
                            scale = nextScale
                        }
                    }
                    .pointerInput(files[page].file.absolutePath) {
                        detectTapGestures(onDoubleTap = {
                            scale = 1f
                            offset = Offset.Zero
                        })
                    },
                contentScale = ContentScale.Fit
            )
        }

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Zurück", tint = Color.White)
            }
            Text(
                text = files[pagerState.currentPage].name,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${pagerState.currentPage + 1} / ${files.size}",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium
            )
        }

        if (files.size > 1) {
            Row(
                Modifier.fillMaxWidth().align(Alignment.Center)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { pagerScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                    enabled = pagerState.currentPage > 0
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Vorheriges Bild", tint = Color.White)
                }
                IconButton(
                    onClick = { pagerScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                    enabled = pagerState.currentPage < files.lastIndex
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Nächstes Bild", tint = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun VaultVideoViewer(
    file: VaultSafContainerStore.ExtractedFile,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val exoPlayer = remember(file.file.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file.file)))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        exoPlayer.volume = 0f
        onDispose {
            exoPlayer.playWhenReady = false
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    var soundConfirmation by remember(file.file.absolutePath) { mutableIntStateOf(0) }
    var soundEnabled by remember(file.file.absolutePath) { androidx.compose.runtime.mutableStateOf(false) }
    var videoScale by remember(file.file.absolutePath) { mutableFloatStateOf(1f) }
    var videoOffset by remember(file.file.absolutePath) { mutableStateOf(Offset.Zero) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = videoScale
                    scaleY = videoScale
                    translationX = videoOffset.x
                    translationY = videoOffset.y
                }
                .pointerInput(file.file.absolutePath) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (videoScale * zoom).coerceIn(1f, 4f)
                        videoOffset = if (nextScale <= 1f) Offset.Zero else videoOffset + pan
                        videoScale = nextScale
                    }
                }
                .pointerInput(file.file.absolutePath) {
                    detectTapGestures(onDoubleTap = {
                        videoScale = 1f
                        videoOffset = Offset.Zero
                    })
                },
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = exoPlayer
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            update = { it.player = exoPlayer }
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.55f))
        ) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Zurück", tint = Color.White)
        }

        if (!soundEnabled) {
            Button(
                onClick = { soundConfirmation = 1 },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp)
            ) {
                Text("Ton einschalten …")
            }
        }
    }

    if (soundConfirmation in 1..3) {
        AlertDialog(
            onDismissRequest = { soundConfirmation = 0 },
            title = { Text("Ton wirklich einschalten?") },
            text = {
                Text(
                    "Der Tresor-Videoplayer startet grundsätzlich lautlos. " +
                        "Bestätigung ${soundConfirmation} von 3: Möchtest du den Ton dieses Videos wirklich freigeben?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (soundConfirmation == 3) {
                        exoPlayer.volume = 1f
                        soundEnabled = true
                        soundConfirmation = 0
                    } else {
                        soundConfirmation += 1
                    }
                }) {
                    Text(if (soundConfirmation == 3) "Ja, Ton freigeben" else "Ja, weiter")
                }
            },
            dismissButton = {
                TextButton(onClick = { soundConfirmation = 0 }) {
                    Text("Nein, stumm bleiben")
                }
            }
        )
    }
}
