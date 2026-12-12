package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

private val MusicBlue = Color(0xFF087BFF)
private val MusicPanel = Color(0xFF080B12)
private val MusicMuted = Color(0xFF9AA9B8)

private data class EqBand(
    val name: String,
    val frequency: Float,
    val gain: Float = 0f,
    val q: Float = 1f,
    val enabled: Boolean = true
)

private fun frequencyFromPosition(position: Float): Float =
    10f * (4000f.pow(position.coerceIn(0f, 1f)))

private fun positionFromFrequency(frequency: Float): Float =
    (ln((frequency.coerceIn(10f, 40_000f) / 10f).toDouble()) / ln(4000.0)).toFloat()

@Composable
fun NebulaMusicEqualizerScreen(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("nebula_music_eq", android.content.Context.MODE_PRIVATE) }
    val defaults = remember {
        listOf(
            EqBand("SUB", 25f), EqBand("BASS", 80f), EqBand("LOW MID", 250f),
            EqBand("MID", 1_000f), EqBand("PRESENCE", 4_000f), EqBand("TREBLE", 10_000f)
        )
    }
    var bands by remember {
        mutableStateOf(defaults.mapIndexed { index, band ->
            band.copy(
                frequency = prefs.getFloat("f$index", band.frequency),
                gain = prefs.getFloat("g$index", 0f),
                q = prefs.getFloat("q$index", 1f),
                enabled = prefs.getBoolean("e$index", true)
            )
        })
    }
    var selectedBand by remember { mutableIntStateOf(0) }
    var advanced by remember { mutableStateOf(false) }
    var eqEnabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
    var preampMode by remember { mutableStateOf(prefs.getString("preamp_mode", "auto") ?: "auto") }
    var manualPreampDb by remember { mutableFloatStateOf(prefs.getFloat("manual_preamp_db", 0f)) }
    var limiterMode by remember { mutableStateOf(prefs.getString("limiter_mode", "auto") ?: "auto") }
    val bassPrefs = remember { context.getSharedPreferences("nebula_music_bass", android.content.Context.MODE_PRIVATE) }
    var bassEnabled by remember { mutableStateOf(bassPrefs.getBoolean("enabled", true)) }
    var subGain by remember { mutableFloatStateOf(bassPrefs.getFloat("sub_gain", 0f)) }
    var bodyGain by remember { mutableFloatStateOf(bassPrefs.getFloat("body_gain", 0f)) }
    var punchGain by remember { mutableFloatStateOf(bassPrefs.getFloat("punch_gain", 0f)) }
    val band = bands[selectedBand]

    fun updateBass(key: String, value: Float) {
        when (key) {
            "sub_gain" -> subGain = value
            "body_gain" -> bodyGain = value
            "punch_gain" -> punchGain = value
        }
        bassPrefs.edit().putFloat(key, value).apply()
    }

    fun applyBassPreset(sub: Float, body: Float, punch: Float) {
        updateBass("sub_gain", sub)
        updateBass("body_gain", body)
        updateBass("punch_gain", punch)
        bassEnabled = true
        bassPrefs.edit().putBoolean("enabled", true).apply()
    }

    fun updateBand(index: Int, updated: EqBand) {
        bands = bands.toMutableList().also { it[index] = updated }
        prefs.edit()
            .putFloat("f$index", updated.frequency)
            .putFloat("g$index", updated.gain)
            .putFloat("q$index", updated.q)
            .putBoolean("e$index", updated.enabled)
            .apply()
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NEBULA AUDIO", color = MusicBlue, fontSize = 12.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text(stringResource(R.string.eq_title), color = Color.White, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close), color = MusicBlue) }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MusicPanel),
            border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.45f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.eq_title), color = Color.White, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.eq_frequency_range), color = MusicMuted,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = eqEnabled, onCheckedChange = {
                        eqEnabled = it
                        prefs.edit().putBoolean("enabled", it).apply()
                    })
                }
                EqCurve(
                    bands = bands,
                    enabled = eqEnabled,
                    onBandChange = { index, updated -> selectedBand = index; updateBand(index, updated) },
                    modifier = Modifier.fillMaxWidth().height(220.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("10 Hz", color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                    Text("20 Hz", color = MusicBlue, style = MaterialTheme.typography.labelSmall)
                    Text("1 kHz", color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                    Text("20 kHz+", color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MusicPanel),
            border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.65f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.eq_preamp), color = MusicBlue, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.eq_input_headroom_hint),
                    color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "AUTO", "manual" to "MANUELL", "off" to "AUS").forEach { (mode, label) ->
                        FilterChip(
                            selected = preampMode == mode,
                            onClick = {
                                preampMode = mode
                                prefs.edit().putString("preamp_mode", mode).apply()
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MusicBlue.copy(alpha = 0.22f),
                                selectedLabelColor = MusicBlue
                            )
                        )
                    }
                }
                if (preampMode == "manual") {
                    Text(stringResource(R.string.eq_manual_level, "%.1f".format(java.util.Locale.US, manualPreampDb)),
                        color = Color.White)
                    Slider(value = manualPreampDb, onValueChange = {
                        manualPreampDb = it
                        prefs.edit().putFloat("manual_preamp_db", it).apply()
                    }, valueRange = -12f..12f,
                        colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue))
                } else {
                    Text(
                        if (preampMode == "auto") "AUTO berechnet den nötigen Headroom aus Bass Lab und EQ."
                        else "Preamp deaktiviert · kein zusätzlicher Eingangspegelabzug.",
                        color = MusicMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MusicPanel),
            border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.65f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.eq_limiter), color = MusicBlue, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.eq_limiter_hint),
                    color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "AUTO", "on" to "AN", "off" to "AUS").forEach { (mode, label) ->
                        FilterChip(
                            selected = limiterMode == mode,
                            onClick = {
                                limiterMode = mode
                                prefs.edit().putString("limiter_mode", mode).apply()
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MusicBlue.copy(alpha = 0.22f),
                                selectedLabelColor = MusicBlue
                            )
                        )
                    }
                }
                Text(
                    when (limiterMode) {
                        "on" -> "AN: Fester Peak-Limiter mit schneller Attack-Zeit und kontrollierter Release-Zeit."
                        "off" -> "AUS: Keine dynamische Begrenzung. Die PCM16-Ausgabe muss Werte weiterhin technisch begrenzen."
                        else -> "AUTO: Transparente, automatische Peak-Kontrolle bei ungefähr −1 dBFS."
                    },
                    color = MusicMuted, style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MusicPanel),
            border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.65f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.eq_bass_lab_title), color = MusicBlue, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.eq_bass_lab_hint),
                            color = MusicMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = bassEnabled, onCheckedChange = {
                        bassEnabled = it
                        bassPrefs.edit().putBoolean("enabled", it).apply()
                    })
                }
                Text(stringResource(R.string.eq_sub_bass, "%.1f".format(java.util.Locale.US, subGain)), color = Color.White)
                Slider(value = subGain, onValueChange = { updateBass("sub_gain", it) },
                    valueRange = -6f..9f, enabled = bassEnabled,
                    colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue))
                Text(stringResource(R.string.eq_bass_body, "%.1f".format(java.util.Locale.US, bodyGain)), color = Color.White)
                Slider(value = bodyGain, onValueChange = { updateBass("body_gain", it) },
                    valueRange = -6f..9f, enabled = bassEnabled,
                    colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue))
                Text(stringResource(R.string.eq_kick_punch, "%.1f".format(java.util.Locale.US, punchGain)), color = Color.White)
                Slider(value = punchGain, onValueChange = { updateBass("punch_gain", it) },
                    valueRange = -6f..9f, enabled = bassEnabled,
                    colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue))
                Text(stringResource(R.string.eq_profiles), color = MusicBlue, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { applyBassPreset(4f, 2f, 4f) }) {
                        Text("SCHRANZ", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(3f, 2f, 3f) }) {
                        Text("HARD TECHNO", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(3f, 1.5f, 2.5f) }) {
                        Text("EDM", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(2.5f, 1.5f, 2f) }) {
                        Text("HIP-HOP", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(1f, 1.5f, 1.5f) }) {
                        Text("POP", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(1f, 1f, 2f) }) {
                        Text("ROCK", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(1f, 0.5f, 2f) }) {
                        Text("METAL", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(0f, 1f, 0.5f) }) {
                        Text("JAZZ", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(0.5f, 1f, 0.5f) }) {
                        Text("CLASSICAL", color = MusicBlue, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { applyBassPreset(0f, 0f, 0f) }) {
                        Text(stringResource(R.string.eq_neutral), color = MusicBlue, fontSize = 10.sp)
                    }
                }
                Text(stringResource(R.string.eq_bass_lab_explainer),
                    color = MusicMuted, style = MaterialTheme.typography.bodySmall)
            }
        }

        Text(stringResource(R.string.eq_profiles), color = MusicBlue, fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bands.forEachIndexed { index, item ->
                Column(
                    Modifier.weight(1f).border(
                        1.dp, if (selectedBand == index) MusicBlue else MusicBlue.copy(alpha = 0.25f),
                        RoundedCornerShape(9.dp)
                    ).background(if (selectedBand == index) MusicBlue.copy(alpha = 0.16f) else MusicPanel,
                        RoundedCornerShape(9.dp))
                        .clickable { selectedBand = index }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(item.name, color = if (selectedBand == index) MusicBlue else MusicMuted,
                        fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(if (item.enabled) "${item.gain.toInt()} dB" else "AUS",
                        color = Color.White, fontSize = 10.sp)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MusicPanel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(band.name, color = MusicBlue, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.eq_band_count, selectedBand + 1, bands.size), color = MusicMuted,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = band.enabled, onCheckedChange = {
                        updateBand(selectedBand, band.copy(enabled = it))
                    })
                }
                Text(stringResource(R.string.eq_frequency) + " · ${band.frequency.toInt()} Hz", color = Color.White)
                Slider(
                    value = positionFromFrequency(band.frequency),
                    onValueChange = { updateBand(selectedBand, band.copy(frequency = frequencyFromPosition(it))) },
                    valueRange = 0f..1f,
                    enabled = band.enabled,
                    colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue)
                )
                Text(stringResource(R.string.eq_gain) + " · ${"%.1f".format(java.util.Locale.US, band.gain)} dB",
                    color = Color.White)
                Slider(
                    value = band.gain, onValueChange = {
                        updateBand(selectedBand, band.copy(gain = it))
                    }, valueRange = -12f..12f, enabled = band.enabled,
                    colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue)
                )
                if (advanced) {
                    Text(stringResource(R.string.eq_q) + " · ${"%.2f".format(java.util.Locale.US, band.q)}",
                        color = Color.White)
                    Slider(
                        value = band.q, onValueChange = {
                            updateBand(selectedBand, band.copy(q = it))
                        }, valueRange = 0.3f..10f, enabled = band.enabled,
                        colors = SliderDefaults.colors(thumbColor = MusicBlue, activeTrackColor = MusicBlue)
                    )
                }
                TextButton(onClick = { advanced = !advanced }) {
                    Text(if (advanced) stringResource(R.string.eq_less_details) else stringResource(R.string.eq_more_details),
                        color = MusicBlue)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = {
                    bands = defaults
                    defaults.forEachIndexed { index, item -> updateBand(index, item) }
                },
                border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.6f))
            ) { Text(stringResource(R.string.eq_flat_reset), color = MusicBlue) }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = {
                    bands.forEachIndexed { index, item ->
                        updateBand(index, item.copy(gain = 0f, q = 1f, enabled = true))
                    }
                    eqEnabled = true
                    prefs.edit().putBoolean("enabled", true).apply()
                },
                border = androidx.compose.foundation.BorderStroke(1.dp, MusicBlue.copy(alpha = 0.6f))
            ) { Text(stringResource(R.string.eq_neutral), color = MusicBlue) }
        }

        Text(
            "Der parametrische 6-Band-EQ ist in die PCM-Wiedergabekette eingebunden. Die Wirkung hängt vom verwendeten Decoder und Audioausgabepfad ab; bitte nach Installation mit Musik testen.",
            color = MusicMuted, style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun EqCurve(
    bands: List<EqBand>,
    enabled: Boolean,
    onBandChange: (Int, EqBand) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentBands by rememberUpdatedState(bands)
    val currentOnBandChange by rememberUpdatedState(onBandChange)
    val touchModifier = Modifier.pointerInput(enabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            val left = 12.dp.toPx()
            val right = size.width - 12.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = size.height - 12.dp.toPx()
            val mid = (top + bottom) / 2f
            val amplitude = (bottom - top) / 2.4f
            val startBands = currentBands
            val index = startBands.indices.minByOrNull { bandIndex ->
                val markerX = left + (right - left) * positionFromFrequency(startBands[bandIndex].frequency)
                abs(markerX - down.position.x)
            } ?: return@awaitEachGesture
            var change = down
            while (change.pressed) {
                val normalizedX = ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
                val frequency = frequencyFromPosition(normalizedX)
                val gain = (((mid - change.position.y) / amplitude) * 12f).coerceIn(-12f, 12f)
                val latestBand = currentBands[index]
                currentOnBandChange(index, latestBand.copy(frequency = frequency, gain = gain))
                change.consume()
                val event = awaitPointerEvent(PointerEventPass.Initial)
                change = event.changes.firstOrNull { it.id == down.id } ?: break
            }
        }
    }
    Canvas(modifier.then(touchModifier).background(Color(0xFF05080E), RoundedCornerShape(10.dp))) {
        val left = 12.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val top = 12.dp.toPx()
        val bottom = size.height - 12.dp.toPx()
        val mid = (top + bottom) / 2f
        val amplitude = (bottom - top) / 2.4f
        val grid = Color(0xFF233244)
        for (i in 0..4) {
            val y = top + (bottom - top) * i / 4f
            drawLine(grid, Offset(left, y), Offset(right, y), 1.dp.toPx())
        }
        for (i in 0..6) {
            val x = left + (right - left) * i / 6f
            drawLine(grid.copy(alpha = 0.65f), Offset(x, top), Offset(x, bottom), 1.dp.toPx())
        }
        drawLine(MusicMuted.copy(alpha = 0.7f), Offset(left, mid), Offset(right, mid), 1.dp.toPx())
        val path = Path()
        val points = 180
        for (i in 0..points) {
            val x = left + (right - left) * i / points
            val normalized = i / points.toFloat()
            val frequency = frequencyFromPosition(normalized)
            var gain = 0f
            if (enabled) bands.filter { it.enabled }.forEach { item ->
                val distance = ln((frequency / item.frequency).toDouble()).toFloat()
                val width = (0.32f / item.q.coerceAtLeast(0.3f)).coerceIn(0.035f, 1.1f)
                gain += item.gain * kotlin.math.exp(-0.5f * (distance / width).pow(2))
            }
            val y = (mid - (gain.coerceIn(-18f, 18f) / 18f) * amplitude)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, MusicBlue, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
        bands.forEach { item ->
            val x = left + (right - left) * positionFromFrequency(item.frequency)
            val y = mid - (if (enabled && item.enabled) item.gain / 12f else 0f) * amplitude
            drawCircle(if (enabled && item.enabled) MusicBlue else MusicMuted,
                radius = 4.dp.toPx(), center = Offset(x, y))
        }
    }
}
