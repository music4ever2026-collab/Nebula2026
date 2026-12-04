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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class RadioVisualizerSkin(val label: String) {
    NEON_BARS("NEON BARS"),
    NEBULA_MUSIC("NEBULA MUSIC"),
    DJANE("NEBULA DJANE"),
    NEBULA_PULSE("NEBULA PULSE")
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
    modifier: Modifier = Modifier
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
        RadioVisualizerSkin.NEBULA_PULSE -> NebulaPulseSkin(
            spectrum = spectrum,
            landscape = landscape,
            modifier = modifier
        )
    }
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
            RadioVisualizerSkin.values().forEach { option ->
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
 * NEBULA PULSE: one continuous, center-outward frequency waveform.
 * Treble creates sharp upward peaks in the center; bass drives mirrored
 * high-energy impulses through the outer wings.
 */
@Composable
fun NebulaPulseSkin(
    spectrum: FloatArray,
    landscape: Boolean,
    modifier: Modifier,
    showTitle: Boolean = true,
    transparentBackground: Boolean = false
) {
    val safeSpectrum = if (spectrum.isNotEmpty()) spectrum else FloatArray(24)
    val subBass = (safeSpectrum.take(2).average().toFloat() / 255f).coerceIn(0f, 1f)
    val punchBass = (safeSpectrum.drop(2).take(6).average().toFloat() / 255f).coerceIn(0f, 1f)
    val mids = (safeSpectrum.drop(8).take(8).average().toFloat() / 255f).coerceIn(0f, 1f)
    val highs = (safeSpectrum.drop(16).take(8).average().toFloat() / 255f).coerceIn(0f, 1f)
    val bassEnergy = (punchBass * 0.82f + subBass * 0.18f).coerceIn(0f, 1f)
    val toneEnergy = (mids * 0.42f + highs * 0.58f).coerceIn(0f, 1f)

    val bass by animateFloatAsState(
        targetValue = bassEnergy,
        animationSpec = tween(durationMillis = 65),
        label = "nebula-pulse-bass"
    )
    val tones by animateFloatAsState(
        targetValue = toneEnergy,
        animationSpec = tween(durationMillis = 85),
        label = "nebula-pulse-tones"
    )
    val motion = rememberInfiniteTransition(label = "nebula-pulse-outward-motion")
    val travel by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 880, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nebula-pulse-outward-travel"
    )

    Box(modifier.background(if (transparentBackground) Color.Transparent else Color(0xFF01040A))) {
        Canvas(Modifier.fillMaxSize()) {
            val centerY = size.height * if (landscape) 0.54f else 0.53f
            val maxAmplitude = size.height * if (landscape) 0.46f else 0.38f
            val points = 240
            val centerZone = 0.40f
            val bassLevel = bass.coerceIn(0f, 1f)
            val toneLevel = tones.coerceIn(0f, 1f)
            val waveform = androidx.compose.ui.graphics.Path()

            for (point in 0..points) {
                val position = point / points.toFloat()
                val distance = (kotlin.math.abs(position - 0.5f) * 2f).coerceIn(0f, 1f)
                val isCenter = distance <= centerZone
                val bandValue: Float
                val spikeShape: Float
                val amplitude: Float
                val y: Float

                if (isCenter) {
                    // Center: upper musical tones. Higher FFT bands create
                    // narrower and sharper peaks; the peaks point upward.
                    val local = (distance / centerZone).coerceIn(0f, 0.9999f)
                    val bandPosition = (1f - local) * 15.999f
                    val bandIndex = (8 + bandPosition.toInt()).coerceIn(8, 23)
                    val withinBand = bandPosition - bandPosition.toInt()
                    bandValue = (safeSpectrum.getOrElse(bandIndex) { 0f } / 255f).coerceIn(0f, 1f)
                    val peakDistance = kotlin.math.abs(withinBand - 0.5f) * 2f
                    val sharpness = 3.2f + (bandIndex - 8) * 0.30f
                    spikeShape = Math.pow((1f - peakDistance).coerceIn(0f, 1f).toDouble(), sharpness.toDouble()).toFloat()
                    amplitude = maxAmplitude * bandValue * (0.18f + toneLevel * 1.12f) * spikeShape
                    // A tiny live tremble keeps the center connected between tone peaks.
                    val baseline = kotlin.math.sin(position * 29f + travel * 0.8f) * size.height * 0.006f
                    y = (centerY - amplitude - baseline).coerceIn(1f, size.height - 1f)
                } else {
                    // Outer wings: bass only. The mirrored pulse starts at the
                    // center boundary and travels outward on both sides together.
                    val local = ((distance - centerZone) / (1f - centerZone)).coerceIn(0f, 0.9999f)
                    val bandPosition = local * 7.999f
                    val bandIndex = bandPosition.toInt().coerceIn(0, 7)
                    val withinBand = bandPosition - bandIndex
                    bandValue = (safeSpectrum.getOrElse(bandIndex) { 0f } / 255f).coerceIn(0f, 1f)
                    val peakDistance = kotlin.math.abs(withinBand - 0.5f) * 2f
                    spikeShape = Math.pow((1f - peakDistance).coerceIn(0f, 1f).toDouble(), 4.2).toFloat()
                    val travelDistance = kotlin.math.abs(local - travel)
                    val travelingFront = (1f - travelDistance / 0.22f).coerceIn(0f, 1f)
                    val pulse = 0.20f + travelingFront * 0.80f
                    amplitude = maxAmplitude * bandValue * (0.10f + bassLevel * 1.42f) *
                        spikeShape * pulse
                    val alternating = if (bandIndex % 2 == 0) 1f else 0.82f
                    y = (centerY - amplitude * alternating).coerceIn(1f, size.height - 1f)
                }

                val x = size.width * 0.025f + position * size.width * 0.95f
                if (point == 0) waveform.moveTo(x, y) else waveform.lineTo(x, y)
            }

            val glowAlpha = (0.20f + bassLevel * 0.40f + toneLevel * 0.18f).coerceIn(0f, 0.78f)
            drawPath(
                path = waveform,
                color = Color(0xFF087BFF).copy(alpha = glowAlpha),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 17.dp.toPx() + bassLevel * 9.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
            )
            drawPath(
                path = waveform,
                color = Color(0xFF087BFF).copy(alpha = 0.90f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 5.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
            )
            drawPath(
                path = waveform,
                color = Color(0xFFF4FBFF).copy(alpha = 0.92f + bassLevel * 0.08f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.9.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
            )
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
