package de.firetvstick2k2.nebulastream

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class RadioVisualizerSkin(val label: String) {
    NEON_BARS("NEON BARS"),
    NEBULA_MUSIC("NEBULA MUSIC"),
    DJANE("NEBULA DJANE")
}

private val VisualizerBlue = Color(0xFF00A8FF)

@Composable
fun NebulaRadioVisualization(
    channelName: String,
    spectrum: FloatArray,
    skin: RadioVisualizerSkin,
    landscape: Boolean,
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
            channelName, spectrum, landscape, modifier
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
 * First Android-native NEBULA DJane stage prototype.
 * All light, deck and movement accents are driven by the same live player FFT
 * used by the other skins. The character is intentionally a graphic prototype;
 * a photorealistic animated character asset/model is a separate next phase.
 */
@Composable
private fun NebulaDjaneSkin(
    channelName: String,
    spectrum: FloatArray,
    landscape: Boolean,
    modifier: Modifier
) {
    val bass = (spectrum.take(6).average().toFloat() / 255f).coerceIn(0f, 1f)
    val mids = (spectrum.drop(6).take(10).average().toFloat() / 255f).coerceIn(0f, 1f)
    val highs = (spectrum.drop(16).average().toFloat() / 255f).coerceIn(0f, 1f)
    val bodyMotion by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (mids - 0.5f) * 2.4f,
        animationSpec = tween(260),
        label = "djane-body-motion"
    )
    val bassLight by androidx.compose.animation.core.animateFloatAsState(
        targetValue = bass,
        animationSpec = tween(90),
        label = "djane-bass-light"
    )
    val highLight by androidx.compose.animation.core.animateFloatAsState(
        targetValue = highs,
        animationSpec = tween(130),
        label = "djane-high-light"
    )

    BoxWithConstraints(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(Color(0xFF102746), Color(0xFF050B17), Color.Black),
                radius = 1100f
            )
        )
    ) {
        val compact = !landscape
        val titleSize = if (compact) 18.sp else 22.sp
        Box(Modifier.fillMaxSize()) {
            // Moving club beams and the performer/deck are drawn in one GPU canvas.
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
                val performerScale = if (landscape) 1f else 0.78f
                val headY = h * if (landscape) 0.30f else 0.34f
                val headRadius = (h * 0.105f * performerScale).coerceAtLeast(22f)
                val bodyShift = bodyMotion * h * 0.012f

                // FFT-reactive moving light beams behind the DJ.
                val beamAlpha = 0.08f + bassLight * 0.22f
                drawLine(
                    Color(0xFF087BFF).copy(alpha = beamAlpha),
                    androidx.compose.ui.geometry.Offset(w * 0.12f, 0f),
                    androidx.compose.ui.geometry.Offset(centerX - headRadius, h * 0.78f),
                    strokeWidth = (w * 0.035f).coerceAtLeast(8f)
                )
                drawLine(
                    Color(0xFF36C8FF).copy(alpha = 0.06f + highLight * 0.24f),
                    androidx.compose.ui.geometry.Offset(w * 0.88f, 0f),
                    androidx.compose.ui.geometry.Offset(centerX + headRadius, h * 0.78f),
                    strokeWidth = (w * 0.028f).coerceAtLeast(6f)
                )

                // Long, loose black hair framing the face; no headphones.
                val hair = androidx.compose.ui.graphics.Path().apply {
                    moveTo(centerX - headRadius * 0.72f, headY - headRadius * 0.52f)
                    cubicTo(centerX - headRadius * 1.65f, headY - headRadius * 1.1f,
                        centerX - headRadius * 1.55f, headY + headRadius * 1.45f,
                        centerX - headRadius * 1.15f, headY + headRadius * 2.9f)
                    lineTo(centerX + headRadius * 1.18f, headY + headRadius * 2.9f)
                    cubicTo(centerX + headRadius * 1.65f, headY + headRadius * 1.2f,
                        centerX + headRadius * 1.45f, headY - headRadius * 1.0f,
                        centerX + headRadius * 0.65f, headY - headRadius * 0.55f)
                    close()
                }
                drawPath(hair, Color(0xFF05060B))
                drawCircle(Color(0xFFB87968), headRadius, androidx.compose.ui.geometry.Offset(centerX, headY))
                drawCircle(
                    Color(0xFF171018),
                    headRadius * 1.08f,
                    androidx.compose.ui.geometry.Offset(centerX - headRadius * 0.08f, headY - headRadius * 0.20f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = headRadius * 0.18f)
                )
                // Hair falls over both shoulders.
                drawLine(Color(0xFF05060B), androidx.compose.ui.geometry.Offset(centerX - headRadius * 0.78f, headY + headRadius * 0.55f),
                    androidx.compose.ui.geometry.Offset(centerX - headRadius * 1.05f, headY + headRadius * 3.1f),
                    strokeWidth = headRadius * 0.62f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color(0xFF05060B), androidx.compose.ui.geometry.Offset(centerX + headRadius * 0.78f, headY + headRadius * 0.55f),
                    androidx.compose.ui.geometry.Offset(centerX + headRadius * 1.05f, headY + headRadius * 3.1f),
                    strokeWidth = headRadius * 0.62f, cap = androidx.compose.ui.graphics.StrokeCap.Round)

                // Tailored dark outfit and shoulders, edged by NEBULA rim light.
                val shoulders = androidx.compose.ui.graphics.Path().apply {
                    moveTo(centerX - headRadius * 0.72f, headY + headRadius * 1.0f + bodyShift)
                    cubicTo(centerX - headRadius * 1.7f, headY + headRadius * 1.2f,
                        centerX - headRadius * 2.15f, headY + headRadius * 2.4f,
                        centerX - headRadius * 2.65f, headY + headRadius * 4.0f)
                    lineTo(centerX + headRadius * 2.65f, headY + headRadius * 4.0f)
                    cubicTo(centerX + headRadius * 2.15f, headY + headRadius * 2.4f,
                        centerX + headRadius * 1.7f, headY + headRadius * 1.2f,
                        centerX + headRadius * 0.72f, headY + headRadius * 1.0f + bodyShift)
                    close()
                }
                drawPath(shoulders, Color(0xFF111827))
                drawPath(shoulders, Color(0xFF087BFF).copy(alpha = 0.30f + bassLight * 0.45f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f))

                // DJ deck in the foreground with FFT-reactive channel LEDs.
                val deckTop = h * if (landscape) 0.72f else 0.76f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF1A2638), Color(0xFF05080F))),
                    topLeft = androidx.compose.ui.geometry.Offset(w * 0.08f, deckTop),
                    size = androidx.compose.ui.geometry.Size(w * 0.84f, h * 0.23f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f)
                )
                drawRoundRect(
                    Color(0xFF087BFF).copy(alpha = 0.45f + bassLight * 0.5f),
                    topLeft = androidx.compose.ui.geometry.Offset(w * 0.08f, deckTop),
                    size = androidx.compose.ui.geometry.Size(w * 0.84f, 3f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f)
                )
                for (i in 0 until 18) {
                    val x = w * (0.13f + i * 0.043f)
                    val value = spectrum.getOrElse((i * 24 / 18).coerceIn(0, 23)) { 0f } / 255f
                    val ledHeight = h * (0.018f + value * 0.075f)
                    drawRoundRect(
                        Color(0xFF087BFF).copy(alpha = 0.25f + value * 0.75f),
                        topLeft = androidx.compose.ui.geometry.Offset(x, deckTop + h * 0.16f - ledHeight),
                        size = androidx.compose.ui.geometry.Size(w * 0.018f, ledHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f)
                    )
                }
                // Two illuminated jog wheels and central fader strip.
                for (wheel in 0..1) {
                    val cx = w * if (wheel == 0) 0.25f else 0.75f
                    val cy = deckTop + h * 0.105f
                    val radius = h * 0.065f
                    drawCircle(Color(0xFF080D16), radius, androidx.compose.ui.geometry.Offset(cx, cy))
                    drawCircle(Color(0xFF087BFF).copy(alpha = 0.30f + bassLight * 0.65f),
                        radius, androidx.compose.ui.geometry.Offset(cx, cy),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f + bassLight * 3f))
                    drawCircle(Color(0xFF26384D), radius * 0.38f, androidx.compose.ui.geometry.Offset(cx, cy))
                }
                drawRoundRect(Color(0xFF087BFF).copy(alpha = 0.75f),
                    topLeft = androidx.compose.ui.geometry.Offset(centerX - w * 0.012f, deckTop + h * 0.035f),
                    size = androidx.compose.ui.geometry.Size(w * 0.024f, h * 0.13f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
            }

            Text(
                "NEBULA DJANE",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = if (compact) 18.dp else 22.dp),
                color = Color(0xFF48B8FF),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = titleSize),
                letterSpacing = 4.sp
            )
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth(0.82f)
                    .padding(bottom = if (compact) 14.dp else 18.dp),
                color = Color(0xCC080B12),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF087BFF).copy(alpha = 0.45f))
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
