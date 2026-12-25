package de.firetvstick2k2.nebulastream

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class RadioVisualizerSkin(val label: String) {
    NEON_BARS("NEON BARS"),
    NEBULA_MUSIC("NEBULA MUSIC"),
    DJANE("NEBULA DJANE"),
    NEBULA_VIKING("NEBULA VIKING"),
    NEBULA_PULSE("NEBULA PULSE"),
    SKULL_BASS("NEBULA SKULL BASS"),
    RETRO_LCD("RETRO LCD"),
    ANALOG_RMS("ANALOG RMS"),
    CRT_SCOPE("CRT SCOPE")
}

private val VisualizerBlue = Color(0xFF00A8FF)

@Composable
fun NebulaRadioVisualization(
    channelName: String,
    spectrum: FloatArray,
    skin: RadioVisualizerSkin,
    landscape: Boolean,
    frameRatio: Float = 16f / 9f,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    onSkinSelected: (RadioVisualizerSkin) -> Unit = {},
    modifier: Modifier = Modifier,
    retroFrame: RetroFrame? = null
) {
    when (skin) {
        RadioVisualizerSkin.NEON_BARS -> NeonBarsSkin(
            channelName, spectrum, landscape, skin, onSkinSelected, modifier
        )
        RadioVisualizerSkin.NEBULA_MUSIC -> NebulaMusicSkin(
            channelName, spectrum, landscape, skin, onSkinSelected, modifier
        )
        RadioVisualizerSkin.DJANE -> NebulaDjaneSkin(
            channelName, spectrum, landscape, frameRatio, resizeMode, modifier
        )
        RadioVisualizerSkin.NEBULA_VIKING -> NebulaVikingSkin(resizeMode = resizeMode, modifier = modifier)
        RadioVisualizerSkin.NEBULA_PULSE -> NebulaPulseSkin(
            spectrum = spectrum,
            landscape = landscape,
            modifier = modifier
        )
        RadioVisualizerSkin.SKULL_BASS -> NebulaSkullBassSkin(modifier = modifier)
        RadioVisualizerSkin.RETRO_LCD -> NebulaRetroVisualizer(RetroMode.RETRO_LCD, retroFrame, modifier)
        RadioVisualizerSkin.ANALOG_RMS -> NebulaRetroVisualizer(RetroMode.ANALOG_RMS, retroFrame, modifier)
        RadioVisualizerSkin.CRT_SCOPE -> NebulaRetroVisualizer(RetroMode.CRT_SCOPE, retroFrame, modifier)
    }
}

@Composable
private fun NebulaVikingSkin(
    resizeMode: Int,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(context) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri("asset:///skins/NEBULA_VIKING_SKIN_LOOP_43s.mp4"))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = false
                this.resizeMode = resizeMode
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                this.player = player
            }
        },
        update = { playerView ->
            if (playerView.player !== player) playerView.player = player
        }
    )
}

@Composable
fun RadioVisualizerSkinSelector(
    selected: RadioVisualizerSkin,
    onSelected: (RadioVisualizerSkin) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            color = Color(0xD9080B12),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, VisualizerBlue.copy(alpha = 0.55f))
        ) {
            TextButton(
                onClick = { expanded = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text("SKIN · " + selected.label + " ▾", color = VisualizerBlue, style = MaterialTheme.typography.labelSmall)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RadioVisualizerSkin.values()
                .filter { BuildConfig.PERSONAL_EDITION || it !in setOf(RadioVisualizerSkin.DJANE, RadioVisualizerSkin.NEBULA_VIKING) }
                .forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option == selected) option.label + " · Aktiv" else option.label) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun NeonBarsSkin(
    channelName: String,
    spectrum: FloatArray,
    landscape: Boolean,
    selected: RadioVisualizerSkin,
    onSelected: (RadioVisualizerSkin) -> Unit,
    modifier: Modifier
) {
    val levels = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }
    val peaks = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }

    LaunchedEffect(spectrum) {
        for (index in 0 until 24) {
            val target = spectrum.getOrElse(index) { 0f }
            val current = levels[index]
            val next = current + (target - current) * if (target > current) 0.78f else 0.20f
            levels[index] = next
            peaks[index] = if (next > peaks[index]) next else (peaks[index] - 3.2f).coerceAtLeast(0f)
        }
    }

    Box(modifier.background(Color.Black)) {
        if (landscape) {
            Canvas(Modifier.fillMaxSize()) {
                val count = 24
                val side = 18.dp.toPx()
                val gap = 5.dp.toPx()
                val barWidth = ((size.width - side * 2 - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
                val step = 9.dp.toPx()
                val segmentGap = 3.dp.toPx()
                val segmentHeight = step - segmentGap
                val maxHeight = size.height * 0.66f
                val maxSegments = (maxHeight / step).toInt().coerceAtLeast(1)
                val baseline = size.height - 16.dp.toPx()

                for (index in 0 until count) {
                    val x = side + index * (barWidth + gap)
                    val segmentCount = ((levels[index] / 255f) * maxSegments).toInt().coerceIn(0, maxSegments)
                    for (segment in 0 until segmentCount) {
                        val y = baseline - (segment + 1) * step
                        drawRect(
                            color = VisualizerBlue.copy(alpha = 0.72f + 0.28f * segment.toFloat() / maxSegments),
                            topLeft = androidx.compose.ui.geometry.Offset(x, y),
                            size = androidx.compose.ui.geometry.Size(barWidth, segmentHeight)
                        )
                    }
                    val peakY = baseline - (peaks[index] / 255f) * maxHeight
                    if (peaks[index] > 4f) {
                        drawRect(
                            color = if (peaks[index] > 190f) Color(0xFFFF4B36) else Color(0xFFFFA52E),
                            topLeft = androidx.compose.ui.geometry.Offset(x, peakY.coerceIn(0f, baseline)),
                            size = androidx.compose.ui.geometry.Size(barWidth, 3.dp.toPx())
                        )
                    }
                }
            }
            Text(
                channelName,
                modifier = Modifier.align(Alignment.TopStart).padding(18.dp),
                color = Color.White.copy(alpha = 0.82f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("NEON BARS", color = VisualizerBlue, style = MaterialTheme.typography.titleLarge, letterSpacing = 3.sp)
                }
                Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 22.dp)) {
                    val count = 24
                    val gap = 4.dp.toPx()
                    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
                    val step = 8.dp.toPx()
                    val segmentGap = 2.5.dp.toPx()
                    val segmentHeight = step - segmentGap
                    val maxHeight = size.height * 0.72f
                    val maxSegments = (maxHeight / step).toInt().coerceAtLeast(1)
                    val baseline = size.height - 2.dp.toPx()

                    for (index in 0 until count) {
                        val x = index * (barWidth + gap)
                        val segmentCount = ((levels[index] / 255f) * maxSegments).toInt().coerceIn(0, maxSegments)
                        for (segment in 0 until segmentCount) {
                            val y = baseline - (segment + 1) * step
                            drawRect(
                                color = VisualizerBlue.copy(alpha = 0.72f + 0.28f * segment.toFloat() / maxSegments),
                                topLeft = androidx.compose.ui.geometry.Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(barWidth, segmentHeight)
                            )
                        }
                        val peakY = baseline - (peaks[index] / 255f) * maxHeight
                        if (peaks[index] > 4f) {
                            drawRect(
                                color = if (peaks[index] > 190f) Color(0xFFFF4B36) else Color(0xFFFFA52E),
                                topLeft = androidx.compose.ui.geometry.Offset(x, peakY.coerceIn(0f, baseline)),
                                size = androidx.compose.ui.geometry.Size(barWidth, 3.dp.toPx())
                            )
                        }
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(0.90f),
                    color = Color(0xB0080B12),
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, VisualizerBlue.copy(alpha = 0.35f))
                ) {
                    Text(
                        channelName,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun NebulaMusicSkin(
    channelName: String,
    spectrum: FloatArray,
    landscape: Boolean,
    selected: RadioVisualizerSkin,
    onSelected: (RadioVisualizerSkin) -> Unit,
    modifier: Modifier
) {
    val bass = (spectrum.take(6).average().toFloat() / 255f).coerceIn(0f, 1f)
    val mids = (spectrum.drop(6).take(10).average().toFloat() / 255f).coerceIn(0f, 1f)
    val highs = (spectrum.drop(16).average().toFloat() / 255f).coerceIn(0f, 1f)
    val bassPulse by animateFloatAsState(1f + bass * 0.24f, animationSpec = tween(110), label = "bass-ring")
    val midPulse by animateFloatAsState(1f + mids * 0.16f, animationSpec = tween(140), label = "mid-ring")
    val highPulse by animateFloatAsState(1f + highs * 0.10f, animationSpec = tween(170), label = "high-ring")

    BoxWithConstraints(
        modifier.background(
            Brush.radialGradient(listOf(Color(0xFF071D35), Color(0xFF020711), Color.Black))
        )
    ) {
        val heightFactor = if (landscape) 0.72f else 0.48f
        val diameter = minOf(maxWidth * 0.72f, maxHeight * heightFactor)
        Box(Modifier.fillMaxSize()) {
            Text(
                "NEBULA MUSIC",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 18.dp else 58.dp),
                color = VisualizerBlue,
                style = MaterialTheme.typography.titleLarge,
                letterSpacing = 4.sp
            )
            Box(
                Modifier.size(diameter).align(Alignment.Center)
                    .graphicsLayer { scaleX = bassPulse; scaleY = bassPulse }
                    .border(1.dp, VisualizerBlue.copy(alpha = 0.30f + bass * 0.42f), CircleShape)
            )
            Box(
                Modifier.size(diameter * 0.78f).align(Alignment.Center)
                    .graphicsLayer { scaleX = midPulse; scaleY = midPulse }
                    .border(2.dp, VisualizerBlue.copy(alpha = 0.40f + mids * 0.45f), CircleShape)
            )
            Box(
                Modifier.size(diameter * 0.56f).align(Alignment.Center)
                    .graphicsLayer { scaleX = highPulse; scaleY = highPulse }
                    .background(Color(0xFF06172A).copy(alpha = 0.45f + highs * 0.35f), CircleShape)
                    .border(2.dp, VisualizerBlue.copy(alpha = 0.55f + highs * 0.40f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("♫", color = VisualizerBlue, style = MaterialTheme.typography.displayLarge)
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth(0.88f)
                    .padding(bottom = if (landscape) 18.dp else 28.dp),
                color = Color(0xB0080B12),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, VisualizerBlue.copy(alpha = 0.35f))
            ) {
                Text(
                    channelName,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}



/**
 * NEBULA PULSE: fixed frequency map with symmetric bipolar peaks.
 * Each x-position is permanently assigned to one FFT band. That band's
 * energy creates equal, simultaneous excursions above and below baseline.
 */
@Composable
fun NebulaPulseSkin(
    spectrum: FloatArray,
    landscape: Boolean,
    modifier: Modifier,
    showTitle: Boolean = true,
    transparentBackground: Boolean = false,
    baselineFraction: Float? = null,
    amplitudeFraction: Float? = null
) {
    val safeSpectrum = if (spectrum.isNotEmpty()) spectrum else FloatArray(24)
    // Per-band transient envelope: fast attack on a new beat, fast natural
    // release afterwards. Sustained FFT energy cannot pin the peaks at full height.
    val previousBands = remember { FloatArray(24) }
    val transientPeaks = remember { FloatArray(24) }
    val bandLevels = FloatArray(24) { index ->
        val current = (safeSpectrum.getOrElse(index) { 0f } / 255f).coerceIn(0f, 1f)
        val previous = previousBands[index]
        val rise = (current - previous).coerceAtLeast(0f)
        val trigger = (rise * 5.5f).coerceIn(0f, 1f)
        // Very short decay: a kick creates a crisp hit, then the line snaps back.
        transientPeaks[index] = maxOf(trigger, transientPeaks[index] * 0.38f)
        previousBands[index] = current
        // A little residual response keeps sustained notes visible without holding peaks.
        maxOf(transientPeaks[index], current * 0.04f)
    }
    val bassEnergy = (bandLevels.take(8).average().toFloat()).coerceIn(0f, 1f)
    val toneEnergy = (bandLevels.drop(8).average().toFloat()).coerceIn(0f, 1f)
    val bass by animateFloatAsState(
        targetValue = bassEnergy,
        animationSpec = tween(durationMillis = 28),
        label = "nebula-pulse-bass"
    )
    val tones by animateFloatAsState(
        targetValue = toneEnergy,
        animationSpec = tween(durationMillis = 34),
        label = "nebula-pulse-tones"
    )

    Box(modifier.background(if (transparentBackground) Color.Transparent else Color(0xFF01040A))) {
        Canvas(Modifier.fillMaxSize()) {
            val centerY = size.height * (baselineFraction ?: if (landscape) 0.53f else 0.52f)
            val maxAmplitude = size.height * (amplitudeFraction ?: if (landscape) 0.47f else 0.43f)
            val points = 384
            val centerZone = 0.40f
            val upperPath = androidx.compose.ui.graphics.Path()
            val lowerPath = androidx.compose.ui.graphics.Path()

            for (point in 0..points) {
                val position = point / points.toFloat()
                val distance = (kotlin.math.abs(position - 0.5f) * 2f).coerceIn(0f, 1f)
                val isOuterBass = distance > centerZone
                val bandCount = if (isOuterBass) 4 else 16
                val local = if (isOuterBass) {
                    ((distance - centerZone) / (1f - centerZone)).coerceIn(0f, 0.99999f)
                } else {
                    (1f - distance / centerZone).coerceIn(0f, 0.99999f)
                }
                val bandPosition = local * bandCount
                val bandIndexInZone = bandPosition.toInt().coerceIn(0, bandCount - 1)
                val withinBand = bandPosition - bandIndexInZone
                val bandIndex = if (isOuterBass) bandIndexInZone * 2 else 8 + bandIndexInZone
                val energy = bandLevels.getOrElse(bandIndex) { 0f }

                // Fixed, narrow peak per band. No movement, sweep or phase.
                val distanceFromPeak = kotlin.math.abs(withinBand - 0.5f) * 2f
                val sharpness = if (isOuterBass) 8.5 else 10.5 + bandIndexInZone * 0.55
                val peakShape = Math.pow(
                    (1f - distanceFromPeak).coerceIn(0f, 1f).toDouble(),
                    sharpness
                ).toFloat()
                val bandGain = if (isOuterBass) 3.25f else 0.62f
                val shapedEnergy = if (isOuterBass) {
                    // Bass transients get a steep, high-impact response; quieter
                    // mid/high frequencies remain visible but deliberately restrained.
                    Math.pow(energy.toDouble(), 0.72).toFloat()
                } else {
                    Math.pow(energy.toDouble(), 1.35).toFloat()
                }
                val amplitude = (maxAmplitude * shapedEnergy * bandGain * peakShape)
                    .coerceAtMost(maxAmplitude * if (isOuterBass) 1.0f else 0.55f)
                val x = size.width * 0.025f + position * size.width * 0.95f

                // Same band, same instant, identical amplitude in both directions.
                val upperY = (centerY - amplitude).coerceIn(1f, size.height - 1f)
                val lowerY = (centerY + amplitude).coerceIn(1f, size.height - 1f)
                if (point == 0) {
                    upperPath.moveTo(x, upperY)
                    lowerPath.moveTo(x, lowerY)
                } else {
                    upperPath.lineTo(x, upperY)
                    lowerPath.lineTo(x, lowerY)
                }
            }

            val glowAlpha = (0.18f + bass * 0.38f + tones * 0.20f).coerceIn(0f, 0.76f)
            val glowStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 17.dp.toPx() + bass * 9.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
            val coreStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 5.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
            val whiteStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.9.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )

            for (path in listOf(upperPath, lowerPath)) {
                drawPath(path, Color(0xFF087BFF).copy(alpha = glowAlpha), style = glowStyle)
                drawPath(path, Color(0xFF087BFF).copy(alpha = 0.94f), style = coreStyle)
                drawPath(path, Color(0xFFF4FBFF).copy(alpha = 0.94f), style = whiteStyle)
            }
        }
        if (showTitle) {
            Text(
                "NEBULA PULSE",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 12.dp else 42.dp),
                color = Color(0xFF69C9FF).copy(alpha = 0.78f),
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 4.sp
            )
        }
    }
}

/**
 * Photorealistic NEBULA DJANE artwork with subtle live-FFT reactive lighting.
 * The source artwork is a static image; the overlay reacts to the actual player FFT.
 * Character animation (face, hair, hands) remains a separate future phase.
 */
@Composable
private fun NebulaDjaneSkin(
    channelName: String,
    spectrum: FloatArray,
    landscape: Boolean,
    frameRatio: Float,
    resizeMode: Int,
    modifier: Modifier
) {
    val bass = (spectrum.take(6).average().toFloat() / 255f).coerceIn(0f, 1f)
    val mids = (spectrum.drop(6).take(10).average().toFloat() / 255f).coerceIn(0f, 1f)
    val highs = (spectrum.drop(16).average().toFloat() / 255f).coerceIn(0f, 1f)
    val bassLight by animateFloatAsState(
        targetValue = bass,
        animationSpec = tween(100),
        label = "djane-art-bass"
    )
    val midLight by animateFloatAsState(
        targetValue = mids,
        animationSpec = tween(150),
        label = "djane-art-mids"
    )
    val highLight by animateFloatAsState(
        targetValue = highs,
        animationSpec = tween(110),
        label = "djane-art-highs"
    )
    // First idle character motion: a very restrained breathing/sway loop.
    // The full artwork moves as one layer; facial and hand animation needs a separate
    // animated character/video asset and is intentionally not faked here.
    val idleMotion = rememberInfiniteTransition(label = "djane-idle-motion")
    val idleSway by idleMotion.animateFloat(
        initialValue = -0.35f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "djane-idle-sway"
    )
    val idleBreath by idleMotion.animateFloat(
        initialValue = 1f,
        targetValue = 1.008f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "djane-idle-breath"
    )
    val imageScale = idleBreath + bassLight * 0.006f

    BoxWithConstraints(
        modifier = modifier
            .background(Color.Black)
            .clipToBounds()
    ) {
        // Keep the selected video frame ratio for the artwork too. In fullscreen this
        // creates intentional side/top letterboxing instead of silently cropping the DJ.
        val viewportRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
        val safeRatio = frameRatio.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
        val frameModifier = if (landscape) {
            Modifier.fillMaxSize()
        } else if (safeRatio >= viewportRatio) {
            Modifier.fillMaxWidth().aspectRatio(safeRatio).align(Alignment.Center)
        } else {
            Modifier.fillMaxHeight().aspectRatio(safeRatio).align(Alignment.Center)
        }
        val artworkScale = if (landscape) ContentScale.Crop else when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> ContentScale.FillBounds
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> ContentScale.Crop
            else -> ContentScale.Fit
        }
        Box(frameModifier.background(Color.Black)) {
        if (landscape) {
            // Fill the complete cockpit with a soft atmospheric version of the artwork,
            // while keeping the complete DJ portrait visible in the foreground.
            Image(
                painter = painterResource(id = R.drawable.nebula_djane),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().blur(18.dp),
                contentScale = ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        }
        Image(
            painter = painterResource(id = R.drawable.nebula_djane),
            contentDescription = "NEBULA DJANE",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // In landscape keep the complete portrait artwork inside the viewport.
                    // Avoid even the subtle idle zoom/sway that can clip the top of the head.
                    scaleX = if (landscape) 1f else imageScale
                    scaleY = if (landscape) 1f else imageScale
                    rotationZ = if (landscape) 0f else idleSway
                    translationY = if (landscape) 0f else idleSway * 1.8f
                },
            contentScale = if (landscape) ContentScale.Fit else artworkScale
        )

        // Restrained light overlays preserve the portrait while responding to real FFT.
        Canvas(Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val bottomGlow = 0.035f + bassLight * 0.12f
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.68f to Color(0xFF087BFF).copy(alpha = 0.015f + midLight * 0.035f),
                    1f to Color(0xFF087BFF).copy(alpha = bottomGlow)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF35C8FF).copy(alpha = highLight * 0.16f),
                        Color.Transparent
                    ),
                    center = androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.30f),
                    radius = width * (0.18f + highLight * 0.10f)
                ),
                radius = width * (0.18f + highLight * 0.10f),
                center = androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.30f)
            )
            // Small FFT meter accents sit at the extreme lower edge, away from her face.
            if (landscape) {
                val count = 24
                val gap = width * 0.003f
                val side = width * 0.12f
                val barWidth = ((width - side * 2f - gap * (count - 1)) / count).coerceAtLeast(1f)
                for (i in 0 until count) {
                    val value = spectrum.getOrElse(i) { 0f }.coerceIn(0f, 255f) / 255f
                    val barHeight = height * (0.004f + value * 0.026f)
                    drawRoundRect(
                        color = Color(0xFF35C8FF).copy(alpha = 0.18f + value * 0.48f),
                        topLeft = androidx.compose.ui.geometry.Offset(
                            side + i * (barWidth + gap),
                            height - barHeight
                        ),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (landscape) 12.dp else 18.dp)
                .fillMaxWidth(if (landscape) 0.48f else 0.82f),
            color = Color(0xB8080B12),
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                Color(0xFF087BFF).copy(alpha = 0.30f + bassLight * 0.35f)
            )
        ) {
            Text(
                channelName,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
        }
    }
}
