package de.firetvstick2k2.nebulastream

import android.app.AlarmManager
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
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
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

private const val ALARM_PREFS = "nebula_alarm"
private const val ALARM_NOTIFICATION_ID = 7316
private const val ALARM_CHANNEL_ID = "nebula_radio_alarm"
private const val ACTION_FIRE_ALARM = "de.firetvstick2k2.nebulastream.FIRE_ALARM"
private const val ACTION_STOP_ALARM = "de.firetvstick2k2.nebulastream.STOP_ALARM"
private const val EXTRA_ALARM_ID = "alarm_id"
private const val STREAM_START_TIMEOUT_MS = 20_000L

internal data class AlarmFavoriteStation(
    val id: String,
    val name: String,
    val url: String
)

internal data class NebulaAlarmConfig(
    val id: String,
    val hour: Int,
    val minute: Int,
    val days: Set<Int>,
    val fallbackTone: String?,
    val stationId: String?,
    val stationUrl: String?,
    val stationName: String?,
    val enabled: Boolean
)

private object NebulaAlarmStore {
    private fun prefs(context: Context) =
        context.getSharedPreferences(ALARM_PREFS, Context.MODE_PRIVATE)

    fun alarms(context: Context): List<NebulaAlarmConfig> = runCatching {
        val json = JSONArray(prefs(context).getString("alarms", "[]") ?: "[]")
        (0 until json.length()).map { index ->
            val item = json.getJSONObject(index)
            NebulaAlarmConfig(
                id = item.optString("id"),
                hour = item.optInt("hour", 7),
                minute = item.optInt("minute", 0),
                days = item.optString("days").split(",").mapNotNull { it.toIntOrNull() }.toSet(),
                fallbackTone = item.optString("tone").takeIf { it.isNotBlank() },
                stationId = item.optString("stationId").takeIf { it.isNotBlank() },
                stationUrl = item.optString("stationUrl").takeIf { it.isNotBlank() },
                stationName = item.optString("stationName").takeIf { it.isNotBlank() },
                enabled = item.optBoolean("enabled", false)
            )
        }.filter { it.id.isNotBlank() }
    }.getOrDefault(emptyList())

    fun saveAll(context: Context, alarms: List<NebulaAlarmConfig>) {
        val json = JSONArray()
        alarms.forEach { alarm ->
            json.put(JSONObject().apply {
                put("id", alarm.id)
                put("hour", alarm.hour)
                put("minute", alarm.minute)
                put("days", alarm.days.sorted().joinToString(","))
                put("tone", alarm.fallbackTone ?: "")
                put("stationId", alarm.stationId ?: "")
                put("stationUrl", alarm.stationUrl ?: "")
                put("stationName", alarm.stationName ?: "")
                put("enabled", alarm.enabled)
            })
        }
        prefs(context).edit().putString("alarms", json.toString()).apply()
    }

    fun setAlarm(context: Context, alarm: NebulaAlarmConfig) {
        saveAll(context, alarms(context).filterNot { it.id == alarm.id } + alarm)
    }

    fun delete(context: Context, id: String) {
        saveAll(context, alarms(context).filterNot { it.id == id })
    }

    fun alarm(context: Context, id: String?): NebulaAlarmConfig? =
        if (id == null) null else alarms(context).firstOrNull { it.id == id }

    fun setEnabled(context: Context, id: String, enabled: Boolean) {
        alarm(context, id)?.let { setAlarm(context, it.copy(enabled = enabled)) }
    }

    fun activeAlarmId(context: Context): String? =
        prefs(context).getString("ringing_alarm_id", null)

    fun setActiveAlarmId(context: Context, id: String?) {
        prefs(context).edit().putString("ringing_alarm_id", id).apply()
    }

    fun selectedFavorite(context: Context, alarm: NebulaAlarmConfig): AlarmFavoriteStation? {
        val favorites = loadAlarmFavorites(context)
        return favorites.firstOrNull {
            (!alarm.stationId.isNullOrBlank() && it.id == alarm.stationId) ||
                (!alarm.stationUrl.isNullOrBlank() && it.url == alarm.stationUrl)
        }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun schedule(context: Context, alarm: NebulaAlarmConfig) {
        if (!alarm.enabled) {
            cancel(context, alarm.id)
            return
        }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = nextTrigger(alarm.hour, alarm.minute, alarm.days)
        val fireIntent = Intent(context, NebulaAlarmReceiver::class.java)
            .setAction(ACTION_FIRE_ALARM)
            .setData(Uri.parse("nebula-alarm://" + alarm.id))
            .putExtra(EXTRA_ALARM_ID, alarm.id)
        val firePending = PendingIntent.getBroadcast(
            context, alarm.id.hashCode(), fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context, alarm.id.hashCode(),
            Intent(context, NebulaAlarmActivity::class.java)
                .setData(Uri.parse("nebula-alarm-show://" + alarm.id))
                .putExtra(EXTRA_ALARM_ID, alarm.id)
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

    fun cancel(context: Context, id: String) {
        val intent = Intent(context, NebulaAlarmReceiver::class.java)
            .setAction(ACTION_FIRE_ALARM)
            .setData(Uri.parse("nebula-alarm://" + id))
            .putExtra(EXTRA_ALARM_ID, id)
        val pending = PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
        pending.cancel()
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
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            if (check.get(Calendar.DAY_OF_WEEK) in days && check.after(now)) return check.timeInMillis
        }
        candidate.add(Calendar.DAY_OF_YEAR, 7)
        return candidate.timeInMillis
    }
}

class NebulaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_FIRE_ALARM) return
        val id = intent.getStringExtra(EXTRA_ALARM_ID) ?: return
        val alarm = NebulaAlarmStore.alarm(context, id) ?: return
        if (!alarm.enabled) return

        if (alarm.days.isEmpty()) {
            NebulaAlarmStore.setEnabled(context, id, false)
        } else {
            NebulaAlarmScheduler.schedule(context, alarm)
        }
        NebulaAlarmStore.setActiveAlarmId(context, id)
        val service = Intent(context, NebulaAlarmService::class.java).putExtra(EXTRA_ALARM_ID, id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service)
        else context.startService(service)
    }
}

class NebulaAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        NebulaAlarmStore.alarms(context).filter { it.enabled }.forEach {
            NebulaAlarmScheduler.schedule(context, it)
        }
        NebulaSleepTimer.rescheduleAfterBoot(context)
        NebulaWidgetSleepTimer.rescheduleAfterBoot(context)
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
    private var alarmId: String? = null

    private val streamTimeout = Runnable {
        if (!streamReady && !fallbackStarted) startFallback("Der Sender hat nicht rechtzeitig gestartet.")
    }

    override fun onCreate() {
        super.onCreate()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NebulaStream:RadioAlarm")
            .apply { acquire(12 * 60 * 60 * 1000L) }
        createNotificationChannel()
        startForeground(ALARM_NOTIFICATION_ID, buildNotification("Wecker startet …"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            stopSelf()
            return START_NOT_STICKY
        }
        alarmId = intent?.getStringExtra(EXTRA_ALARM_ID) ?: NebulaAlarmStore.activeAlarmId(this)
        if (player == null && fallbackRingtone == null) startRadioPlayback()
        return START_NOT_STICKY
    }

    private fun startRadioPlayback() {
        val alarm = NebulaAlarmStore.alarm(this, alarmId)
        if (alarm == null) {
            stopSelf()
            return
        }
        val station = NebulaAlarmStore.selectedFavorite(this, alarm)
        if (station == null) {
            startFallback(
                if (alarm.stationName.isNullOrBlank()) "Kein Hauptsender ausgewählt."
                else "Der gespeicherte Favorit „" + alarm.stationName + "“ ist nicht mehr vorhanden."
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
                if (!streamReady && !fallbackStarted) startFallback("Der Stream konnte nicht gestartet werden.")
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
        val alarm = NebulaAlarmStore.alarm(this, alarmId)
        val uri = alarm?.fallbackTone?.let(Uri::parse)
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
                NotificationChannel(ALARM_CHANNEL_ID, "Rocky Media Center – Radio-Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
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
                .putExtra(EXTRA_ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.alarm_notification_title))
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
        NebulaAlarmStore.setActiveAlarmId(this, null)
        super.onDestroy()
    }
}

@Composable
fun NebulaAlarmSettingsPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var alarms by remember { mutableStateOf(NebulaAlarmStore.alarms(context)) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(0) }
    var days by remember { mutableStateOf(emptySet<Int>()) }
    var fallbackTone by remember { mutableStateOf<String?>(null) }
    var enabled by remember { mutableStateOf(true) }
    var favorites by remember { mutableStateOf(loadAlarmFavorites(context)) }
    var selectedStationId by remember { mutableStateOf<String?>(null) }
    var selectedStationUrl by remember { mutableStateOf<String?>(null) }
    var showStationPicker by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Noch keine Wecker gespeichert") }
    var exactAllowed by remember { mutableStateOf(NebulaAlarmScheduler.exactAllowed(context)) }
    var notificationsAllowed by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED)
    }

    fun refreshAlarms() { alarms = NebulaAlarmStore.alarms(context) }
    fun beginNewAlarm() {
        editingId = UUID.randomUUID().toString()
        hour = 7
        minute = 0
        days = emptySet()
        fallbackTone = null
        enabled = true
        selectedStationId = null
        selectedStationUrl = null
    }
    fun beginEditAlarm(alarm: NebulaAlarmConfig) {
        editingId = alarm.id
        hour = alarm.hour
        minute = alarm.minute
        days = alarm.days
        fallbackTone = alarm.fallbackTone
        enabled = alarm.enabled
        selectedStationId = alarm.stationId
        selectedStationUrl = alarm.stationUrl
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        status = if (granted) "Mitteilungen freigegeben. Jetzt Wecker speichern."
        else "Mitteilungen wurden nicht freigegeben."
    }
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val pickedTone: Uri? = if (Build.VERSION.SDK_INT >= 33)
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            fallbackTone = pickedTone?.toString()
        }
    }

    LaunchedEffect(Unit) {
        refreshAlarms()
        favorites = loadAlarmFavorites(context)
        exactAllowed = NebulaAlarmScheduler.exactAllowed(context)
    }

    val selectedStation = favorites.firstOrNull {
        (!selectedStationId.isNullOrBlank() && it.id == selectedStationId) ||
            (!selectedStationUrl.isNullOrBlank() && it.url == selectedStationUrl)
    }
    val weekdays = listOf(
        Calendar.MONDAY to "Mo", Calendar.TUESDAY to "Di", Calendar.WEDNESDAY to "Mi",
        Calendar.THURSDAY to "Do", Calendar.FRIDAY to "Fr", Calendar.SATURDAY to "Sa",
        Calendar.SUNDAY to "So"
    )

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.alarm_title), color = Color(0xFF00A8FF), fontWeight = FontWeight.Black,
                    letterSpacing = 1.8.sp, fontSize = 18.sp)
                Text(stringResource(R.string.alarm_subtitle),
                    color = Color(0xFF9AA9B8), fontSize = 12.sp)
            }
            Text(stringResource(R.string.alarm_enabled_count, alarms.count { it.enabled }),
                color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
        }

        if (alarms.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF080F1A)),
                shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.alarm_empty),
                    modifier = Modifier.padding(16.dp), color = Color(0xFF9AA9B8))
            }
        }

        alarms.sortedWith(compareBy<NebulaAlarmConfig> { it.hour }.thenBy { it.minute }).forEach { alarm ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF080F1A)),
                shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(String.format(java.util.Locale.GERMANY, "%02d:%02d Uhr", alarm.hour, alarm.minute),
                                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Text(alarm.stationName ?: stringResource(R.string.alarm_no_station_saved),
                                color = Color(0xFF69C9FF), fontSize = 13.sp)
                        }
                        Switch(checked = alarm.enabled, onCheckedChange = { checked ->
                            val changed = alarm.copy(enabled = checked)
                            if (checked && changed.stationUrl.isNullOrBlank()) {
                                status = "Bitte den Wecker bearbeiten und einen Hauptsender auswählen."
                            } else if (checked && !NebulaAlarmScheduler.exactAllowed(context)) {
                                NebulaAlarmScheduler.requestExactAccess(context)
                                status = "Bitte Android-Zugriff „Alarme & Erinnerungen“ erlauben."
                            } else {
                                NebulaAlarmStore.setAlarm(context, changed)
                                if (checked) NebulaAlarmScheduler.schedule(context, changed)
                                else NebulaAlarmScheduler.cancel(context, alarm.id)
                                refreshAlarms()
                                status = if (checked) "Wecker aktiviert." else "Wecker ausgeschaltet."
                            }
                        })
                    }
                    val repeatText = if (alarm.days.isEmpty()) "Einmalig" else
                        weekdays.filter { it.first in alarm.days }.joinToString(" · ") { it.second }
                    Text(repeatText, color = Color(0xFF9AA9B8), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { beginEditAlarm(alarm) }) {
                            Text(stringResource(R.string.alarm_edit), color = Color(0xFF69C9FF))
                        }
                        TextButton(onClick = {
                            NebulaAlarmScheduler.cancel(context, alarm.id)
                            NebulaAlarmStore.delete(context, alarm.id)
                            if (NebulaAlarmStore.activeAlarmId(context) == alarm.id) {
                                context.stopService(Intent(context, NebulaAlarmService::class.java))
                            }
                            if (editingId == alarm.id) editingId = null
                            refreshAlarms()
                            status = "Wecker gelöscht."
                        }) {
                            Text(stringResource(R.string.menu_delete), color = Color(0xFFFF8A80))
                        }
                    }
                }
            }
        }

        if (editingId == null) {
            Button(onClick = { beginNewAlarm() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))) {
                Text(stringResource(R.string.alarm_add_button), color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF080F1A)),
                shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (alarms.any { it.id == editingId }) "WECKER BEARBEITEN" else stringResource(R.string.alarm_new),
                        color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.alarm_active), color = Color.White, modifier = Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    Text(stringResource(R.string.alarm_time), color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = {
                        TimePickerDialog(context, { _, h, m -> hour = h; minute = m },
                            hour, minute, true).show()
                    }) {
                        Text(String.format(java.util.Locale.GERMANY, "%02d:%02d Uhr", hour, minute),
                            color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(stringResource(R.string.alarm_repeat), color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdays.forEach { (day, label) ->
                            val selected = day in days
                            Box(
                                Modifier.weight(1f).height(42.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) Color(0xFF087BFF) else Color(0xFF353346))
                                    .clickable {
                                        days = if (selected) days - day else days + day
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = Color.White, fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    Text(if (days.isEmpty()) stringResource(R.string.alarm_once)
                        else "Wiederholt an den ausgewählten Tagen.",
                        color = Color(0xFF9AA9B8), fontSize = 12.sp)
                    Text(stringResource(R.string.alarm_main_station), color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = {
                        favorites = loadAlarmFavorites(context)
                        showStationPicker = true
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedStation?.name ?: stringResource(R.string.alarm_choose_station),
                            color = if (selectedStation == null) Color(0xFFFFCC80) else Color.White)
                    }
                    Text(stringResource(R.string.alarm_fallback),
                        color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = {
                        val pick = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Ersatzton für Rocky Media Center auswählen")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, fallbackTone?.let(Uri::parse)
                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                        }
                        tonePicker.launch(pick)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.alarm_android_tone), color = Color(0xFF69C9FF))
                    }
                    Text(fallbackTone?.let {
                        runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }
                            .getOrNull()
                    } ?: "Android-Standard-Weckton", color = Color.White, fontSize = 12.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (selectedStation == null) {
                                status = "Bitte einen Hauptsender aus deinen Rocky Media Center-Favoriten auswählen."
                            } else if (enabled && !NebulaAlarmScheduler.exactAllowed(context)) {
                                NebulaAlarmScheduler.requestExactAccess(context)
                                status = "Bitte die exakte Wecker-Berechtigung erteilen und erneut speichern."
                            } else if (enabled && Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) {
                                notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val config = NebulaAlarmConfig(
                                    id = editingId!!,
                                    hour = hour,
                                    minute = minute,
                                    days = days,
                                    fallbackTone = fallbackTone,
                                    stationId = selectedStation.id,
                                    stationUrl = selectedStation.url,
                                    stationName = selectedStation.name,
                                    enabled = enabled
                                )
                                NebulaAlarmStore.setAlarm(context, config)
                                if (enabled) NebulaAlarmScheduler.schedule(context, config)
                                else NebulaAlarmScheduler.cancel(context, config.id)
                                refreshAlarms()
                                editingId = null
                                status = if (enabled) "Wecker gespeichert und aktiviert."
                                    else "Wecker gespeichert – ausgeschaltet."
                            }
                        }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))) {
                            Text(stringResource(R.string.action_save), color = Color.White)
                        }
                        OutlinedButton(onClick = { editingId = null }) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            }
        }

        if (!exactAllowed) {
            Text(stringResource(R.string.alarm_exact_permission),
                color = Color(0xFFFFCC80), fontSize = 12.sp)
            OutlinedButton(onClick = { NebulaAlarmScheduler.requestExactAccess(context) },
                modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.alarm_open_permission))
            }
        }
        if (!notificationsAllowed) {
            Text(stringResource(R.string.alarm_notification_permission),
                color = Color(0xFFFFCC80), fontSize = 12.sp)
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33)
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.alarm_allow_notifications)) }
        }
        Text(status, color = Color(0xFF69C9FF), style = MaterialTheme.typography.bodySmall)
    }

    if (showStationPicker) {
        AlertDialog(
            onDismissRequest = { showStationPicker = false },
            title = { Text(stringResource(R.string.alarm_choose_main_station), color = Color(0xFF00A8FF)) },
            text = {
                if (favorites.isEmpty()) {
                    Text(stringResource(R.string.alarm_no_favorites))
                } else {
                    Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        favorites.forEach { station ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                TextButton(onClick = { showStationPicker = false }) {
                    Text(stringResource(R.string.player_done), color = Color(0xFF00A8FF))
                }
            }
        )
    }
}

@Composable
fun NebulaAlarmRingingScreen(onStop: () -> Unit) {
    val context = LocalContext.current
    val alarm = remember { NebulaAlarmStore.alarm(context, NebulaAlarmStore.activeAlarmId(context)) }
    val fallback = alarm?.fallbackTone
    val station = alarm?.stationName ?: "Rocky Radio"
    Column(
        Modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Spacer(Modifier.size(28.dp))
        Text(stringResource(R.string.app_name), color = Color(0xFF00A8FF), fontSize = 18.sp,
            fontWeight = FontWeight.Black, letterSpacing = 5.sp)
        Text(stringResource(R.string.alarm_good_morning), color = Color.White, fontSize = 30.sp,
            fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text(station, color = Color(0xFF69C9FF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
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
            Text(stringResource(R.string.alarm_stop), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
    }
}
