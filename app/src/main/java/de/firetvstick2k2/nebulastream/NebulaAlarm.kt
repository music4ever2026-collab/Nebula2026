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
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import java.util.Calendar

private const val ALARM_PREFS = "nebula_alarm"
private const val ALARM_ID = 7315
private const val ALARM_NOTIFICATION_ID = 7316
private const val ALARM_CHANNEL_ID = "nebula_radio_alarm"

private object NebulaAlarmStore {
    fun prefs(context: Context) = context.getSharedPreferences(ALARM_PREFS, Context.MODE_PRIVATE)
    fun hour(context: Context) = prefs(context).getInt("hour", 15)
    fun minute(context: Context) = prefs(context).getInt("minute", 0)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)
    fun days(context: Context): Set<Int> = prefs(context).getString("days", "")!!
        .split(",").mapNotNull { it.toIntOrNull() }.toSet()
    fun tone(context: Context): String? = prefs(context).getString("tone_uri", null)
    fun save(context: Context, hour: Int, minute: Int, days: Set<Int>, tone: String?, enabled: Boolean) {
        prefs(context).edit()
            .putInt("hour", hour).putInt("minute", minute)
            .putString("days", days.sorted().joinToString(","))
            .putString("tone_uri", tone).putBoolean("enabled", enabled).apply()
    }
}

private object NebulaAlarmScheduler {
    fun exactAllowed(context: Context): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    }

    fun requestExactAccess(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun schedule(context: Context, hour: Int, minute: Int, days: Set<Int>) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = nextTrigger(hour, minute, days)
        val fireIntent = Intent(context, NebulaAlarmReceiver::class.java).setAction("de.firetvstick2k2.nebulastream.FIRE_ALARM")
        val firePending = PendingIntent.getBroadcast(
            context, ALARM_ID, fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context, ALARM_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.cancel(firePending)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), firePending)
        } else {
            // Keep a fallback so the alarm is not silently lost; Android may defer it.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, firePending)
        }
    }

    fun cancel(context: Context) {
        val intent = PendingIntent.getBroadcast(
            context, ALARM_ID,
            Intent(context, NebulaAlarmReceiver::class.java).setAction("de.firetvstick2k2.nebulastream.FIRE_ALARM"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intent)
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
        if (intent?.action != "de.firetvstick2k2.nebulastream.FIRE_ALARM") return
        val days = NebulaAlarmStore.days(context)
        if (days.isEmpty()) {
            NebulaAlarmStore.save(context, NebulaAlarmStore.hour(context), NebulaAlarmStore.minute(context),
                emptySet(), NebulaAlarmStore.tone(context), false)
        } else {
            NebulaAlarmScheduler.schedule(context, NebulaAlarmStore.hour(context), NebulaAlarmStore.minute(context), days)
        }
        val service = Intent(context, NebulaAlarmService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service) else context.startService(service)
    }
}

class NebulaAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (NebulaAlarmStore.enabled(context)) {
            NebulaAlarmScheduler.schedule(context, NebulaAlarmStore.hour(context),
                NebulaAlarmStore.minute(context), NebulaAlarmStore.days(context))
        }
    }
}

class NebulaAlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        context.stopService(Intent(context, NebulaAlarmService::class.java))
    }
}

class NebulaAlarmService : Service() {
    private var ringtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NebulaStream:RadioAlarm").apply { acquire() }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(ALARM_CHANNEL_ID, "NEBULA Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Aktiver Radio-Wecker"
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        val stopPending = PendingIntent.getBroadcast(
            this, ALARM_NOTIFICATION_ID,
            Intent(this, NebulaAlarmStopReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPending = PendingIntent.getActivity(
            this, ALARM_NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("NEBULA – Wecker")
            .setContentText("Es ist Zeit aufzustehen.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Wecker stoppen", stopPending)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ALARM_NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else startForeground(ALARM_NOTIFICATION_ID, notification)

        val toneUri = NebulaAlarmStore.tone(this)?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ringtone = RingtoneManager.getRingtone(this, toneUri)?.apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            streamType = AudioManager.STREAM_ALARM
            play()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        ringtone?.stop()
        ringtone = null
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
    var tone by remember(context) { mutableStateOf(NebulaAlarmStore.tone(context)) }
    var enabled by remember(context) { mutableStateOf(NebulaAlarmStore.enabled(context)) }
    var status by remember { mutableStateOf("Noch kein aktiver Wecker") }
    var exactAllowed by remember { mutableStateOf(NebulaAlarmScheduler.exactAllowed(context)) }
    var notificationsAllowed by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        status = if (granted) "Mitteilungen freigegeben. Jetzt Wecker aktivieren." else "Mitteilungen wurden nicht freigegeben."
    }
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val pickedTone: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            tone = pickedTone?.toString()
        }
    }

    LaunchedEffect(Unit) {
        exactAllowed = NebulaAlarmScheduler.exactAllowed(context)
        notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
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
                Text(if (days.isEmpty()) "Einmalig – beim nächsten Erreichen der Uhrzeit." else "Wiederholt an den ausgewählten Tagen.",
                    color = Color(0xFF9AA9B8), fontSize = 12.sp)
                OutlinedButton(onClick = {
                    val pick = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "NEBULA-Weckton auswählen")
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, tone?.let(Uri::parse)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                    }
                    tonePicker.launch(pick)
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("♫  Weckton auswählen", color = Color(0xFF69C9FF))
                }
                Text(
                    tone?.let { runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull() }
                        ?: "Android-Standard-Weckton",
                    color = Color.White, fontSize = 12.sp
                )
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
                NebulaAlarmStore.save(context, hour, minute, days, tone, enabled)
                if (enabled) {
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) {
                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!NebulaAlarmScheduler.exactAllowed(context)) {
                        NebulaAlarmScheduler.requestExactAccess(context)
                        status = "Bitte den Zugriff erlauben und anschließend erneut aktivieren."
                    } else {
                        NebulaAlarmScheduler.schedule(context, hour, minute, days)
                        status = "Wecker aktiv für %02d:%02d Uhr".format(hour, minute)
                    }
                } else {
                    NebulaAlarmScheduler.cancel(context)
                    status = "Wecker ausgeschaltet"
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))
        ) { Text(if (enabled) "Wecker speichern & aktivieren" else "Wecker ausschalten", color = Color.White) }
        Text(status, color = Color(0xFF69C9FF), style = MaterialTheme.typography.bodySmall)
    }
}
