package de.firetvstick2k2.nebulastream

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Bass-reactive artwork skin shared by local MP3 and Internet Radio.
 * Audio analysis is provided by NebulaBassMeter; this composable only renders it.
 */
@Composable
fun NebulaSkullBassSkin(modifier: Modifier = Modifier) {
    var rawBass by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            rawBass = NebulaBassMeter.current()
            delay(32L)
        }
    }
    val bass by animateFloatAsState(
        targetValue = rawBass.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 48),
        label = "skull-bass-envelope"
    )

    BoxWithConstraints(
        modifier = modifier
            .background(Brush.radialGradient(listOf(Color(0xFF071D3C), Color(0xFF020711), Color.Black)))
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val shortest = minOf(maxWidth, maxHeight)
        val pulse = bass * bass
        // Layered bloom expands with the low-frequency envelope.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = 1f + pulse * 0.30f
                    scaleY = 1f + pulse * 0.30f
                    alpha = 0.10f + bass * 0.30f
                }
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF00A8FF).copy(alpha = 0.36f + bass * 0.34f), Color.Transparent)
                    )
                )
                .blur(18.dp)
        )
        Image(
            painter = painterResource(id = R.drawable.nebula_skull_bass),
            contentDescription = "NEBULA Skull Bass – bassgesteuerte Totenkopf-Visualisierung",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    val depth = with(density) { (bass * 34f).dp.toPx() }
                    val lift = with(density) { (bass * 22f).dp.toPx() }
                    val scale = 1f + pulse * 0.34f
                    scaleX = scale
                    scaleY = scale
                    translationY = -lift
                    // Compose graphicsLayer has no translationZ; scale and lift provide the depth cue.
                    rotationX = -bass * 2.4f
                    cameraDistance = 22f * density.density
                }
        )
        Canvas(Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val radius = minOf(size.width, size.height) * (0.40f + pulse * 0.10f)
            drawCircle(
                color = Color(0xFF087BFF).copy(alpha = 0.14f + bass * 0.40f),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(centerX, centerY),
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF65E6FF).copy(alpha = bass * 0.32f),
                radius = radius * (0.82f + pulse * 0.16f),
                center = androidx.compose.ui.geometry.Offset(centerX, centerY),
                style = Stroke(width = (1f + bass * 2.5f).dp.toPx())
            )
            val count = 42
            val gap = size.width / count
            for (i in 0 until count) {
                val wave = (sin(i * 0.78 + PI / 2.0).toFloat().let { kotlin.math.abs(it) })
                val height = size.height * (0.025f + wave * (0.035f + bass * 0.20f))
                val x = i * gap + gap / 2f
                drawLine(
                    color = Color(0xFF087BFF).copy(alpha = 0.22f + bass * 0.68f),
                    start = androidx.compose.ui.geometry.Offset(x, centerY - height),
                    end = androidx.compose.ui.geometry.Offset(x, centerY + height),
                    strokeWidth = (1.1f + bass * 1.4f).dp.toPx()
                )
            }
        }
    }
}
