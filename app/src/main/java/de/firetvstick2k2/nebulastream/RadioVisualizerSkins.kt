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
    NEBULA_MUSIC("NEBULA MUSIC")
}

private val VisualizerBlue = Color(0xFF00A8FF)

@Composable
fun NebulaRadioVisualization(
    channelName: String,
    spectrum: FloatArray,
    skin: RadioVisualizerSkin,
    landscape: Boolean,
    onSkinSelected: (RadioVisualizerSkin) -> Unit,
    modifier: Modifier = Modifier
) {
    when (skin) {
        RadioVisualizerSkin.NEON_BARS -> NeonBarsSkin(
            channelName, spectrum, landscape, skin, onSkinSelected, modifier
        )
        RadioVisualizerSkin.NEBULA_MUSIC -> NebulaMusicSkin(
            channelName, spectrum, landscape, skin, onSkinSelected, modifier
        )
    }
}

@Composable
private fun SkinSelector(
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
            SkinSelector(selected, onSelected, Modifier.align(Alignment.TopEnd).padding(10.dp))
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
                    SkinSelector(selected, onSelected)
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
            SkinSelector(selected, onSelected, Modifier.align(Alignment.TopEnd).padding(10.dp))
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
