package de.firetvstick2k2.nebulastream

import androidx.compose.ui.res.stringResource

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.max

private const val SLEEP_PREFS = "nebula_sleep_timer"
private const val ACTION_SLEEP_FINISHED = "de.firetvstick2k2.nebulastream.SLEEP_TIMER_FINISHED"
internal const val ACTION_SLEEP_STOP_PLAYBACK = "de.firetvstick2k2.nebulastream.STOP_ACTIVE_PLAYBACK"
private const val SLEEP_REQUEST_CODE = 7317

internal data class NebulaSleepTimerState(
    val running: Boolean,
    val paused: Boolean,
    val deadlineMillis: Long,
    val remainingMillis: Long
)

internal object NebulaSleepTimer {
    private fun prefs(context: Context) =
        context.getSharedPreferences(SLEEP_PREFS, Context.MODE_PRIVATE)

    fun closeAppAfterFinish(context: Context): Boolean =
        prefs(context).getBoolean("close_app_after_finish", false)

    fun setCloseAppAfterFinish(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("close_app_after_finish", enabled).apply()
    }

    fun state(context: Context): NebulaSleepTimerState {
        val p = prefs(context)
        val running = p.getBoolean("running", false)
        val paused = p.getBoolean("paused", false)
        val deadline = p.getLong("deadline", 0L)
        val stored = p.getLong("remaining", 0L)
        val remaining = if (running) max(0L, deadline - System.currentTimeMillis()) else stored
        return NebulaSleepTimerState(running, paused, deadline, remaining)
    }

    fun start(context: Context, durationMillis: Long) {
        val duration = durationMillis.coerceAtLeast(1_000L)
        val deadline = System.currentTimeMillis() + duration
        prefs(context).edit().putBoolean("running", true).putBoolean("paused", false)
            .putLong("deadline", deadline).putLong("remaining", duration).apply()
        schedule(context, deadline)
    }

    fun pause(context: Context) {
        val remaining = state(context).remainingMillis
        cancelAlarm(context)
        prefs(context).edit().putBoolean("running", false).putBoolean("paused", true)
            .putLong("deadline", 0L).putLong("remaining", remaining).apply()
    }

    fun resume(context: Context) {
        val remaining = state(context).remainingMillis
        if (remaining > 0L) start(context, remaining) else cancel(context)
    }

    fun cancel(context: Context) {
        cancelAlarm(context)
        prefs(context).edit().putBoolean("running", false).putBoolean("paused", false)
            .putLong("deadline", 0L).putLong("remaining", 0L).apply()
    }

    fun rescheduleAfterBoot(context: Context) {
        val current = state(context)
        if (current.running && current.deadlineMillis > System.currentTimeMillis()) {
            schedule(context, current.deadlineMillis)
        } else if (current.running) finish(context)
    }

    private fun schedule(context: Context, deadline: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(context)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pending)
            } else manager.setExact(AlarmManager.RTC_WAKEUP, deadline, pending)
        }.onFailure { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pending) }
    }

    private fun cancelAlarm(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(context)
        manager.cancel(pending)
        pending.cancel()
    }

    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context, SLEEP_REQUEST_CODE,
        Intent(context, NebulaSleepTimerReceiver::class.java)
            .setAction(ACTION_SLEEP_FINISHED)
            .setData(Uri.parse("nebula-sleep://finish")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    internal fun finish(context: Context) {
        cancelAlarm(context)
        prefs(context).edit().putBoolean("running", false).putBoolean("paused", false)
            .putLong("deadline", 0L).putLong("remaining", 0L).apply()
        context.sendBroadcast(Intent(ACTION_SLEEP_STOP_PLAYBACK).setPackage(context.packageName))
        if (closeAppAfterFinish(context)) {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.appTasks.forEach { task ->
                runCatching { task.finishAndRemoveTask() }
            }
        }
    }
}

class NebulaSleepTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_SLEEP_FINISHED) return
        val current = NebulaSleepTimer.state(context)
        if (!current.running) return
        if (current.deadlineMillis > System.currentTimeMillis()) {
            NebulaSleepTimer.start(context, current.remainingMillis)
        } else NebulaSleepTimer.finish(context)
    }
}

@Composable
fun NebulaSleepTimerPanel(modifier: Modifier = Modifier, onClose: () -> Unit = {}) {
    val context = LocalContext.current
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(30) }
    var timerState by remember { mutableStateOf(NebulaSleepTimer.state(context)) }
    var closeAppAfterFinish by remember { mutableStateOf(NebulaSleepTimer.closeAppAfterFinish(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            timerState = NebulaSleepTimer.state(context)
            delay(1_000L)
        }
    }
    val blue = Color(0xFF087BFF)
    val remaining = timerState.remainingMillis
    val seconds = (remaining / 1_000L).coerceAtLeast(0L)
    val display = "%02d:%02d:%02d".format(seconds / 3600L, (seconds % 3600L) / 60L, seconds % 60L)
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF080B12)),
        shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sleep_timer_title), color = blue, fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.sleep_timer_close), color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                }
            }
            Text(stringResource(R.string.sleep_timer_description), color = Color(0xFF9AA9B8))
            Surface(color = Color(0xFF050A14), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when {
                        timerState.running -> stringResource(R.string.sleep_timer_remaining)
                        timerState.paused -> stringResource(R.string.sleep_timer_paused_status)
                        else -> stringResource(R.string.sleep_timer_ready)
                    }, color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(if (timerState.running || timerState.paused) display else "%02d:%02d:00".format(hours, minutes),
                        color = Color.White, fontWeight = FontWeight.Black, fontSize = 38.sp)
                }
            }
            if (!timerState.running && !timerState.paused) {
                Text("${stringResource(R.string.sleep_timer_hours)}  ·  $hours", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                Slider(value = hours.toFloat(), onValueChange = { hours = it.toInt() }, valueRange = 0f..12f, steps = 11)
                Text("${stringResource(R.string.sleep_timer_minutes)}  ·  $minutes", color = Color(0xFF69C9FF), fontWeight = FontWeight.Bold)
                Slider(value = minutes.toFloat(), onValueChange = { minutes = (it.toInt() / 5) * 5 },
                    valueRange = 0f..55f, steps = 10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { preset ->
                        TextButton(onClick = { hours = preset / 60; minutes = preset % 60 }) {
                            Text("${preset}m", color = blue)
                        }
                    }
                }
            }
            Surface(color = Color(0xFF101A29), shape = RoundedCornerShape(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sleep_timer_exit_app), color = Color.White, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.sleep_timer_exit_app_hint),
                            color = Color(0xFF9AA9B8), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = closeAppAfterFinish,
                        onCheckedChange = {
                            closeAppAfterFinish = it
                            NebulaSleepTimer.setCloseAppAfterFinish(context, it)
                        }
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (timerState.running) {
                    Button(onClick = { NebulaSleepTimer.pause(context); timerState = NebulaSleepTimer.state(context) },
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = blue)) {
                        Text(stringResource(R.string.sleep_timer_pause), color = Color.White)
                    }
                } else if (timerState.paused) {
                    Button(onClick = { NebulaSleepTimer.resume(context); timerState = NebulaSleepTimer.state(context) },
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = blue)) {
                        Text(stringResource(R.string.sleep_timer_resume), color = Color.White)
                    }
                } else {
                    Button(onClick = {
                        val duration = (hours * 60L + minutes) * 60_000L
                        if (duration > 0L) {
                            NebulaSleepTimer.start(context, duration)
                            timerState = NebulaSleepTimer.state(context)
                            onClose()
                        }
                    }, enabled = hours > 0 || minutes > 0, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = blue)) {
                        Text(stringResource(R.string.sleep_timer_start), color = Color.White)
                    }
                }
                OutlinedButton(onClick = { NebulaSleepTimer.cancel(context); timerState = NebulaSleepTimer.state(context) },
                    enabled = timerState.running || timerState.paused, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.sleep_timer_cancel), color = Color(0xFF69C9FF))
                }
            }
            Text(if (timerState.running) stringResource(R.string.sleep_timer_running_hint)
                else if (timerState.paused) stringResource(R.string.sleep_timer_paused_hint)
                else stringResource(R.string.sleep_timer_shared_hint),
                color = Color(0xFF9AA9B8), style = MaterialTheme.typography.bodySmall)
        }
    }
}
