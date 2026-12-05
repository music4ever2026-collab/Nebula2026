package de.firetvstick2k2.nebulastream

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import java.util.Calendar

private const val ALARM_PREFS = "nebula_alarm"
private const val ALARM_ID = 7315
private const val ALARM_NOTIFICATION_ID = 7316
private const val ALARM_CHANNEL_ID = "nebula_radio_alarm"
private const val ACTION_FIRE_ALARM = "de.firetvstick2k2.nebulastream.FIRE_ALARM"
private const val ACTION_STOP_ALARM = "de.firetvstick2k2.nebulastream.STOP_ALARM"
private const val STREAM_START_TIMEOUT_MS = 20_000L

internal data class AlarmFavoriteStation(
    val id: String,
    val name: String,
    val url: String
)

private object NebulaAlarmStore {
    fun prefs(context: Context) = context.getSharedPreferences(ALARM_PREFS, Context.MODE_PRIVATE)
    fun hour(context: Context) = prefs(context).getInt("hour", 7)
    fun minute(context: Context) = prefs(context).getInt("minute", 0)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)
    fun days(context: Context): Set<Int> = prefs(context).getString("days", "")!!
        .split(",").mapNotNull { it.toIntOrNull() }.toSet()
    fun fallbackTone(context: Context): String? = prefs(context).getString("tone_uri", null)
    fun stationId(context: Context): String? = prefs(context).getString("station_id", null)
    fun stationUrl(context: Context): String? = prefs(context).getString("station_url", null)
    fun stationName(context: Context): String? = prefs(context).getString("station_name", null)

    fun save(
        context: Context,
        hour: Int,
        minute: Int,
        days: Set<Int>,
        fallbackTone: String?,
        station: AlarmFavoriteStation?,
        enabled: Boolean
    ) {
        prefs(context).edit()
            .putInt("hour", hour)
            .putInt("minute", minute)
            .putString("days", days.sorted().joinToString(","))
            .putString("tone_uri", fallbackTone)
            .putString("station_id", station?.id)
            .putString("station_url", station?.url)
            .putString("station_name", station?.name)
            .putBoolean("enabled", enabled)
            .apply()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled", enabled).apply()
    }

    fun selectedFavorite(context: Context): AlarmFavoriteStation? {
        val favorites = loadAlarmFavorites(context)
        val id = stationId(context)
        val url = stationUrl(context)
        return favorites.firstOrNull { (id != null && it.id == id) || (url != null && it.url == url) }
    }
}

private fun loadAlarmFavorites(context: Context): List<AlarmFavoriteStation> = runCatching {
    val raw = context.getSharedPreferences("nebula_radio", Context.MODE_PRIVATE)
        .getString("favorites", "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item = array.getJSONObject(index)
        val url = item.optString("url")
        if (url.isBlank()) null else AlarmFavoriteStation(
            id = item.optString("id", url),
            name = item.optString("name", "Unbekannter Sender"),
            url = url
        )
    }
}.getOrDefault(emptyList())

private object NebulaAlarmScheduler {
    fun exactAllowed(context: Context): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    }

    fun requestExactAccess(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun schedule(context: Context, hour: Int, minute: Int, days: Set<Int>) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = nextTrigger(hour, minute, days)
        val fireIntent = Intent(context, NebulaAlarmReceiver::class.java).setAction(ACTION_FIRE_ALARM)
        val firePending = PendingIntent.getBroadcast(
            context, ALARM_ID, fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context, ALARM_ID,
            Intent(context, NebulaAlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.cancel(firePending)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), firePending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, firePending)
        }
    }

    fun cancel(context: Context) {
        val intent = Intent(context, NebulaAlarmReceiver::class.java).setAction(ACTION_FIRE_ALARM)
        val pending = PendingIntent.getBroadcast(
            context, ALARM_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
    }

    private fun nextTrigger(hour: Int, minute: Int, days: Set<Int>): Long {
        val now = Calendar.getInstance()
        val candidate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (days.isEmpty()) {
            if (!candidate.after(now)) candidate.add(Calendar.DAY_OF_YEAR, 1)
            return candidate.timeInMillis
        }
        for (offset in 0..7) {
            val check = (candidate.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            if (check.get(Calendar.DAY_OF_WEEK) in days && check.after(now)) return check.timeInMillis
        }
        candidate.add(Calendar.DAY_OF_YEAR, 7)
        return candidate.timeInMillis
    }
}

class NebulaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_FIRE_ALARM || !NebulaAlarmStore.enabled(context)) return

        val days = NebulaAlarmStore.days(context)
        if (days.isEmpty()) {
            NebulaAlarmStore.setEnabled(context, false)
        } else {
            NebulaAlarmScheduler.schedule(
                context, NebulaAlarmStore.hour(context), NebulaAlarmStore.minute(context), days
            )
        }

        val service = Intent(context, NebulaAlarmService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service)
        else context.startService(service)
    }
}

class NebulaAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (NebulaAlarmStore.enabled(context)) {
            NebulaAlarmScheduler.schedule(
                context, NebulaAlarmStore.hour(context),
                NebulaAlarmStore.minute(context), NebulaAlarmStore.days(context)
            )
        }
    }
}

class NebulaAlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        context.stopService(Intent(context, NebulaAlarmService::class.java))
    }
}

class NebulaAlarmService : Service() {
    private var player: ExoPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var streamReady = false
    private var fallbackStarted = false
    private var stationName = "Internetradio"

    private val streamTimeout = Runnable {
        if (!streamReady && !fallbackStarted) startFallback("Der Sender hat nicht rechtzeitig gestartet.")
    }

    override fun onCreate() {
        super.onCreate()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NebulaStream:RadioAlarm")
            .apply { acquire(12 * 60 * 60 * 1000L) }
        createNotificationChannel()
        startForeground(ALARM_NOTIFICATION_ID, buildNotification("Verbinde mit deinem Radiosender …"))
        startRadioPlayback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun startRadioPlayback() {
        val station = NebulaAlarmStore.selectedFavorite(this)
        if (station == null) {
            val missingName = NebulaAlarmStore.stationName(this)
            startFallback(
                if (missingName.isNullOrBlank()) "Kein Hauptsender ausgewählt."
                else "Der gespeicherte Favorit „" + missingName + "“ ist nicht mehr vorhanden."
            )
            return
        }

        stationName = station.name
        updateNotification("Starte " + station.name + " …")
        val mediaPlayer = ExoPlayer.Builder(this).build()
        player = mediaPlayer
        mediaPlayer.setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_ALARM)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        mediaPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !streamReady && !fallbackStarted) {
                    streamReady = true
                    handler.removeCallbacks(streamTimeout)
                    updateNotification("Radio-Wecker läuft: " + stationName)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && mediaPlayer.isPlaying &&
                    !streamReady && !fallbackStarted
                ) {
                    streamReady = true
                    handler.removeCallbacks(streamTimeout)
                    updateNotification("Radio-Wecker läuft: " + stationName)
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (!streamReady && !fallbackStarted) {
                    startFallback("Der Stream konnte nicht gestartet werden.")
                }
            }
        })
        handler.postDelayed(streamTimeout, STREAM_START_TIMEOUT_MS)
        mediaPlayer.setMediaItem(MediaItem.fromUri(station.url))
        mediaPlayer.prepare()
        mediaPlayer.playWhenReady = true
    }

    private fun startFallback(reason: String) {
        if (fallbackStarted || streamReady) return
        fallbackStarted = true
        handler.removeCallbacks(streamTimeout)
        player?.release()
        player = null

        val uri = NebulaAlarmStore.fallbackTone(this)?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        fallbackRingtone = RingtoneManager.getRingtone(this, uri)
            ?: RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        fallbackRingtone?.apply {
            setStreamType(android.media.AudioManager.STREAM_ALARM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            play()
        }
        updateNotification("Ersatzton aktiv · " + reason)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(ALARM_CHANNEL_ID, "NEBULA Radio-Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Aktiver Internetradio-Wecker"
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
    }

    private fun buildNotification(message: String): Notification {
        val stopPending = PendingIntent.getBroadcast(
            this, ALARM_NOTIFICATION_ID,
            Intent(this, NebulaAlarmStopReceiver::class.java).setAction(ACTION_STOP_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPending = PendingIntent.getActivity(
            this, ALARM_NOTIFICATION_ID,
            Intent(this, NebulaAlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("NEBULA – Radio-Wecker")
            .setContentText(message)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .addAction(android.R.drawable.ic_media_pause, "STOPP", stopPending)
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ALARM_NOTIFICATION_ID, buildNotification(message))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        fallbackRingtone?.stop()
        fallbackRingtone = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ALARM_NOTIFICATION_ID)
        super.onDestroy()
    }
}

@Composable
fun NebulaAlarmSettingsPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var hour by remember(context) { mutableIntStateOf(NebulaAlarmStore.hour(context)) }
    var minute by remember(context) { mutableIntStateOf(NebulaAlarmStore.minute(context)) }
    var days by remember(context) { mutableStateOf(NebulaAlarmStore.days(context)) }
    var fallbackTone by remember(context) { mutableStateOf(NebulaAlarmStore.fallbackTone(context)) }
    var enabled by remember(context) { mutableStateOf(NebulaAlarmStore.enabled(context)) }
    var favorites by remember(context) { mutableStateOf(loadAlarmFavorites(context)) }
    var selectedStationId by remember(context) { mutableStateOf(NebulaAlarmStore.stationId(context)) }
    var selectedStationUrl by remember(context) { mutableStateOf(NebulaAlarmStore.stationUrl(context)) }
    var showStationPicker by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Noch kein aktiver Wecker") }
    var exactAllowed by remember { mutableStateOf(NebulaAlarmScheduler.exactAllowed(context)) }
    var notificationsAllowed by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED)
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        status = if (granted) "Mitteilungen freigegeben. Jetzt Wecker aktivieren."
        else "Mitteilungen wurden nicht freigegeben."
    }
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val pickedTone: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            fallbackTone = pickedTone?.toString()
        }
    }

    LaunchedEffect(Unit) {
        exactAllowed = NebulaAlarmScheduler.exactAllowed(context)
        notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        favorites = loadAlarmFavorites(context)
    }

    val selectedStation = favorites.firstOrNull {
        (selectedStationId != null && it.id == selectedStationId) ||
            (selectedStationUrl != null && it.url == selectedStationUrl)
    }

    Column(modifier = modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("RADIO-WECKER", color = Color(0xFF00A8FF), fontWeight = FontWeight.Black,
                    letterSpacing = 1.8.sp, fontSize = 18.sp)
                Text("Ein zentraler Wecker für alle NEBULA-Skins", color = Color(0xFF9AA9B8), fontSize = 12.sp)
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF080F1A)),
            shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("WECKZEIT", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = {
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                }) {
                    Text(String.format(java.util.Locale.GERMANY, "%02d:%02d Uhr", hour, minute),
                        color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }

                Text("WIEDERHOLUNG", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                val weekdayOptions = listOf(
                    Calendar.MONDAY to "Mo", Calendar.TUESDAY to "Di", Calendar.WEDNESDAY to "Mi",
                    Calendar.THURSDAY to "Do", Calendar.FRIDAY to "Fr", Calendar.SATURDAY to "Sa",
                    Calendar.SUNDAY to "So"
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    weekdayOptions.forEach { (day, label) ->
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = { Text(label) }
                        )
                    }
                }
                Text(
                    if (days.isEmpty()) "Einmalig – beim nächsten Erreichen der Uhrzeit."
                    else "Wiederholt an den ausgewählten Tagen.",
                    color = Color(0xFF9AA9B8), fontSize = 12.sp
                )

                Text("HAUPTSENDER", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = {
                    favorites = loadAlarmFavorites(context)
                    showStationPicker = true
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(selectedStation?.name ?: "Radiosender aus Favoriten auswählen",
                        color = if (selectedStation == null) Color(0xFFFFCC80) else Color.White)
                }
                if (selectedStation == null && (!selectedStationId.isNullOrBlank() || !selectedStationUrl.isNullOrBlank())) {
                    Text("Der gespeicherte Favorit wurde nicht gefunden. Bitte einen neuen Hauptsender auswählen.",
                        color = Color(0xFFFFCC80), fontSize = 12.sp)
                } else if (selectedStation == null) {
                    Text("Bitte einen Sender aus deinen NEBULA-Radiofavoriten festlegen.",
                        color = Color(0xFF9AA9B8), fontSize = 12.sp)
                }

                Text("ERSATZTON BEI STREAM-AUSFALL", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = {
                    val pick = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Ersatzton für NEBULA auswählen")
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, fallbackTone?.let(Uri::parse)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                    }
                    tonePicker.launch(pick)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("♫  Android-Ersatzton auswählen", color = Color(0xFF69C9FF))
                }
                Text(
                    fallbackTone?.let {
                        runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }
                            .getOrNull()
                    } ?: "Android-Standard-Weckton (automatischer Ersatz)",
                    color = Color.White, fontSize = 12.sp
                )
                Text("Der Ersatzton startet nur, wenn der Radiosender nicht verbunden werden kann oder nicht rechtzeitig startet.",
                    color = Color(0xFF9AA9B8), fontSize = 11.sp)
            }
        }

        if (!exactAllowed) {
            Text("Für minutengenaue Weckzeiten braucht NEBULA den Android-Zugriff „Alarme & Erinnerungen“. Ohne ihn kann Android den Wecker verzögern.",
                color = Color(0xFFFFCC80), fontSize = 12.sp)
            OutlinedButton(onClick = { NebulaAlarmScheduler.requestExactAccess(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Exakte Wecker-Berechtigung öffnen")
            }
        }
        if (!notificationsAllowed) {
            Text("Mitteilungen erlauben, damit Android den aktiven Wecker sichtbar anzeigen kann.",
                color = Color(0xFFFFCC80), fontSize = 12.sp)
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }, modifier = Modifier.fillMaxWidth()) { Text("Mitteilungen erlauben") }
        }

        Button(
            onClick = {
                val stationToSave = selectedStation
                NebulaAlarmStore.save(context, hour, minute, days, fallbackTone, stationToSave, enabled)
                if (enabled) {
                    if (stationToSave == null) {
                        status = "Bitte zuerst einen gültigen Hauptsender aus deinen Favoriten auswählen."
                    } else if (Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) {
                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!NebulaAlarmScheduler.exactAllowed(context)) {
                        NebulaAlarmScheduler.requestExactAccess(context)
                        status = "Bitte den Zugriff erlauben und anschließend erneut aktivieren."
                    } else {
                        NebulaAlarmScheduler.schedule(context, hour, minute, days)
                        status = "Radio-Wecker aktiv für %02d:%02d Uhr · %s".format(hour, minute, stationToSave.name)
                    }
                } else {
                    NebulaAlarmScheduler.cancel(context)
                    context.stopService(Intent(context, NebulaAlarmService::class.java))
                    status = "Wecker ausgeschaltet"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))
        ) { Text(if (enabled) "Wecker speichern & aktivieren" else "Wecker ausschalten", color = Color.White) }
        Text(status, color = Color(0xFF69C9FF), style = MaterialTheme.typography.bodySmall)
    }

    if (showStationPicker) {
        AlertDialog(
            onDismissRequest = { showStationPicker = false },
            title = { Text("Hauptsender auswählen", color = Color(0xFF00A8FF)) },
            text = {
                if (favorites.isEmpty()) {
                    Text("Du hast noch keine Radiofavoriten gespeichert. Suche im Bereich Radio einen Sender und füge ihn mit dem Herz zu deinen Favoriten hinzu.")
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        favorites.forEach { station ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = station.id == selectedStationId || station.url == selectedStationUrl,
                                    onClick = {
                                        selectedStationId = station.id
                                        selectedStationUrl = station.url
                                        showStationPicker = false
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(station.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(station.url, color = Color(0xFF9AA9B8), fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStationPicker = false }) { Text("Fertig", color = Color(0xFF00A8FF)) }
            }
        )
    }
}

@Composable
fun NebulaAlarmRingingScreen(onStop: () -> Unit) {
    val context = LocalContext.current
    val fallback = remember { NebulaAlarmStore.fallbackTone(context) }
    val station = remember { NebulaAlarmStore.stationName(context) ?: "NEBULA Radio" }
    Column(
        Modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Spacer(Modifier.size(28.dp))
        Text("NEBULA", color = Color(0xFF00A8FF), fontSize = 18.sp,
            fontWeight = FontWeight.Black, letterSpacing = 5.sp)
        Text("GUTEN MORGEN", color = Color.White, fontSize = 30.sp,
            fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text(station, color = Color(0xFF69C9FF), fontSize = 22.sp,
            fontWeight = FontWeight.Bold)
        Text(
            if (fallback == null) "Dein Internetradio-Wecker ist aktiv."
            else "Dein Internetradio-Wecker ist aktiv. Bei Stream-Ausfall übernimmt der Ersatzton.",
            color = Color(0xFF9AA9B8), fontSize = 14.sp
        )
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))
        ) {
            Text("STOPP", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
    }
}
