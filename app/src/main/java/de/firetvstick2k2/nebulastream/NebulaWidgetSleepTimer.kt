package de.firetvstick2k2.nebulastream

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

internal enum class WidgetPlayback(val key: String, val label: String, val service: Class<*>) {
    MP3("mp3", "MP3", NebulaMusicService::class.java),
    RADIO("radio", "Radio", NebulaRadioService::class.java)
}

internal data class WidgetTimerState(val deadline: Long) {
    val active: Boolean get() = deadline > System.currentTimeMillis()
    val remaining: Long get() = (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
}

internal object NebulaWidgetSleepTimer {
    private const val PREFS = "nebula_widget_sleep_timers"
    private const val ACTION_PREFIX = "de.firetvstick2k2.nebulastream.WIDGET_TIMER_"

    fun state(context: Context, type: WidgetPlayback) = WidgetTimerState(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(type.key, 0L))

    fun start(context: Context, type: WidgetPlayback, durationMs: Long) {
        val deadline = System.currentTimeMillis() + durationMs.coerceAtLeast(60_000L)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(type.key, deadline).apply()
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadline, pending(context, type))
        refresh(context, type)
    }

    fun cancel(context: Context, type: WidgetPlayback) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pending(context, type))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(type.key).apply()
        refresh(context, type)
    }

    fun rescheduleAfterBoot(context: Context) {
        WidgetPlayback.values().forEach { type ->
            val current = state(context, type)
            if (current.active) {
                val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, current.deadline, pending(context, type))
            } else if (current.deadline != 0L) cancel(context, type)
        }
    }

    private fun pending(context: Context, type: WidgetPlayback): PendingIntent {
        val intent = Intent(context, NebulaWidgetSleepTimerReceiver::class.java)
            .setAction(ACTION_PREFIX + type.key.uppercase())
            .setData(Uri.parse("nebula-widget-timer://" + type.key))
        return PendingIntent.getBroadcast(context, if (type == WidgetPlayback.MP3) 8121 else 8122, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun refresh(context: Context, type: WidgetPlayback) {
        when (type) {
            WidgetPlayback.MP3 -> NebulaMp3WidgetProvider.refreshTimer(context)
            WidgetPlayback.RADIO -> NebulaRadioWidgetProvider.refreshTimer(context)
        }
    }

    fun formatRemaining(ms: Long): String {
        val seconds = (ms / 1000L).coerceAtLeast(0L)
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
    }
}

class NebulaWidgetSleepTimerActivity : Activity() {
    private lateinit var type: WidgetPlayback
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = WidgetPlayback.values().firstOrNull { it.key == intent.getStringExtra("playback_type") } ?: WidgetPlayback.MP3
        showTimerDialog()
    }

    private fun showTimerDialog() {
        val state = NebulaWidgetSleepTimer.state(this, type)
        val title = getString(R.string.widget_timer_title, if (type == WidgetPlayback.MP3) getString(R.string.player_mp3) else getString(R.string.radio_title))
        if (state.active) {
            AlertDialog.Builder(this).setTitle(title)
                .setMessage(getString(R.string.widget_timer_remaining, NebulaWidgetSleepTimer.formatRemaining(state.remaining)))
                .setPositiveButton(R.string.widget_timer_extend_15) { _, _ -> extend(15) }
                .setNeutralButton(R.string.widget_timer_extend_30) { _, _ -> extend(30) }
                .setNegativeButton(R.string.widget_timer_cancel) { _, _ -> NebulaWidgetSleepTimer.cancel(this, type); finish() }
                .setOnCancelListener { finish() }.show()
        } else {
            val input = EditText(this).apply { hint = getString(R.string.widget_timer_custom_duration); inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText("60") }
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(48, 12, 48, 0)
                addView(TextView(this@NebulaWidgetSleepTimerActivity).apply { text = getString(R.string.widget_timer_playback_only, if (type == WidgetPlayback.MP3) getString(R.string.player_mp3) else getString(R.string.radio_title)); textSize = 14f })
                addView(input)
            }
            val dialog = AlertDialog.Builder(this).setTitle(title).setView(content)
                .setNegativeButton(R.string.widget_timer_close) { _, _ -> finish() }
                .setNeutralButton(R.string.widget_timer_start_30, null).setPositiveButton(R.string.widget_timer_start, null).create()
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { NebulaWidgetSleepTimer.start(this, type, 30L * 60_000L); finish() }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val minutes = input.text.toString().toLongOrNull() ?: 0L
                    if (minutes in 1L..720L) { NebulaWidgetSleepTimer.start(this, type, minutes * 60_000L); finish() }
                    else input.error = getString(R.string.widget_timer_invalid_duration)
                }
            }
            dialog.setOnCancelListener { finish() }; dialog.show()
        }
    }
    private fun extend(minutes: Int) {
        val remaining = NebulaWidgetSleepTimer.state(this, type).remaining
        NebulaWidgetSleepTimer.start(this, type, remaining + minutes * 60_000L); finish()
    }
}

class NebulaWidgetSleepTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val type = WidgetPlayback.values().firstOrNull {
            intent?.action == "de.firetvstick2k2.nebulastream.WIDGET_TIMER_" + it.key.uppercase()
        } ?: return
        val state = NebulaWidgetSleepTimer.state(context, type)
        if (!state.active) {
            context.getSharedPreferences("nebula_widget_sleep_timers", Context.MODE_PRIVATE).edit().remove(type.key).apply()
            val pending = goAsync()
            val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, type.service))).buildAsync()
            future.addListener({
                try { future.get().stop() } catch (_: Exception) { }
                finally { MediaController.releaseFuture(future); NebulaWidgetSleepTimer.refresh(context, type); pending.finish() }
            }, context.mainExecutor)
        } else NebulaWidgetSleepTimer.start(context, type, state.remaining)
    }
}