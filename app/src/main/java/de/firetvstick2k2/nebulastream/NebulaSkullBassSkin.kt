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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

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
            delay(16L)
        }
    }
    val bass by animateFloatAsState(
        targetValue = rawBass.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 22),
        label = "skull-bass-envelope"
    )

    BoxWithConstraints(
        modifier = modifier
            .background(Brush.radialGradient(listOf(Color(0xFF071D3C), Color(0xFF020711), Color.Black)))
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val pulse = bass * bass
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
            contentDescription = stringResource(R.string.player_skull_bass),
            // Fill the complete visualizer viewport; crop only the outer image edges when aspect ratios differ.
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer {
                    val lift = with(density) { (bass * 12f).dp.toPx() }
                    val scale = 1f + pulse * 0.04f
                    scaleX = scale
                    scaleY = scale
                    translationY = -lift
                    rotationX = -bass * 1.5f
                    cameraDistance = 22f * density.density
                }
        )
        // Subtle circular bloom remains; the horizontal/vertical audio-bar effect is intentionally removed.
        Canvas(Modifier.fillMaxSize()) {
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * (0.40f + pulse * 0.10f)
            drawCircle(
                color = Color(0xFF087BFF).copy(alpha = 0.12f + bass * 0.28f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF65E6FF).copy(alpha = bass * 0.24f),
                radius = radius * (0.82f + pulse * 0.16f),
                center = center,
                style = Stroke(width = (1f + bass * 1.8f).dp.toPx())
            )
        }
    }
}
