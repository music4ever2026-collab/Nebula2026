package de.firetvstick2k2.nebulastream

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.os.SystemClock
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.json.JSONArray
import org.json.JSONObject

private const val RADIO_WIDGET_ACTION = "de.firetvstick2k2.nebulastream.RADIO_WIDGET_ACTION"
private const val RADIO_WIDGET_PICK = "pick"
private const val RADIO_WIDGET_TOGGLE = "toggle"
private const val RADIO_WIDGET_STOP = "stop"
private const val RADIO_WIDGET_TIMER = "sleep_timer"

private data class RadioWidgetFavorite(
    val name: String,
    val url: String,
    val country: String,
    val tags: String,
    val favicon: String
)

private fun readRadioWidgetFavorites(context: Context): List<RadioWidgetFavorite> = runCatching {
    val raw = context.getSharedPreferences("nebula_radio", Context.MODE_PRIVATE)
        .getString("favorites", "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item: JSONObject = array.getJSONObject(index)
        val url = item.optString("url")
        if (!url.startsWith("http://") && !url.startsWith("https://")) null
        else RadioWidgetFavorite(
            item.optString("name", "Unbekannter Sender"), url,
            item.optString("country"), item.optString("tags"), item.optString("favicon")
        )
    }
}.getOrDefault(emptyList())

class NebulaRadioWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> updateWidget(context, manager, id) }
    }

    companion object {
        fun refreshAll(context: Context, title: String? = null, subtitle: String? = null, isPlaying: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NebulaRadioWidgetProvider::class.java))
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
                val favorites = readRadioWidgetFavorites(context)
                views.setTextViewText(R.id.radio_widget_title, title?.takeIf { it.isNotBlank() }
                    ?: favorites.firstOrNull()?.name ?: "Sender auswählen")
                views.setTextViewText(R.id.radio_widget_subtitle, subtitle?.takeIf { it.isNotBlank() }
                    ?: if (favorites.isEmpty()) "Zuerst Sender in NEBULA Radio favorisieren" else "${favorites.size} Favoriten verfügbar")
                views.setImageViewResource(
                    R.id.radio_widget_play_pause,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                )
                attachActions(context, views, id)
                setTimerView(context, views)
                manager.updateAppWidget(id, views)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
            val favorite = readRadioWidgetFavorites(context).firstOrNull()
            views.setTextViewText(R.id.radio_widget_title, favorite?.name ?: "Sender auswählen")
            views.setTextViewText(R.id.radio_widget_subtitle,
                if (favorite == null) "Zuerst Sender in NEBULA Radio favorisieren" else "${favorite.country} · ${favorite.tags}".trim(' ', '·'))
            attachActions(context, views, id)
            setTimerView(context, views)
            manager.updateAppWidget(id, views)
        }

        fun refreshTimer(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NebulaRadioWidgetProvider::class.java))
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
                setTimerView(context, views)
                manager.partiallyUpdateAppWidget(id, views)
            }
        }

        private fun setTimerView(context: Context, views: RemoteViews) {
            val state = NebulaWidgetSleepTimer.state(context, WidgetPlayback.RADIO)
            if (state.active) {
                views.setTextViewText(R.id.radio_widget_timer, "SLEEP TIMER")
                views.setChronometer(R.id.radio_widget_timer_countdown,
                    SystemClock.elapsedRealtime() + state.remaining, "%s", true)
                views.setChronometerCountDown(R.id.radio_widget_timer_countdown, true)
                views.setViewVisibility(R.id.radio_widget_timer_countdown, android.view.View.VISIBLE)
            } else {
                views.setTextViewText(R.id.radio_widget_timer, "SLEEP TIMER · SETZEN")
                views.setViewVisibility(R.id.radio_widget_timer_countdown, android.view.View.GONE)
            }
            val intent = Intent(context, NebulaWidgetSleepTimerActivity::class.java)
                .putExtra("playback_type", "radio")
            val pending = PendingIntent.getActivity(context, 9912, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.radio_widget_timer, pending)
        }

        private fun attachActions(context: Context, views: RemoteViews, id: Int) {
            // Make the complete station-selection area open the in-widget favorites dialog.
            // Tapping the title/subtitle/logo must behave exactly like tapping the search icon.
            val chooseFavorite = pending(context, RADIO_WIDGET_PICK, id * 10 + 1)
            views.setOnClickPendingIntent(R.id.radio_widget_choose, chooseFavorite)
            views.setOnClickPendingIntent(R.id.radio_widget_title, chooseFavorite)
            views.setOnClickPendingIntent(R.id.radio_widget_subtitle, chooseFavorite)
            views.setOnClickPendingIntent(R.id.radio_widget_logo, chooseFavorite)
            views.setOnClickPendingIntent(R.id.radio_widget_play_pause, pending(context, RADIO_WIDGET_TOGGLE, id * 10 + 2))
            views.setOnClickPendingIntent(R.id.radio_widget_stop, pending(context, RADIO_WIDGET_STOP, id * 10 + 3))
        }

        private fun pending(context: Context, command: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, NebulaRadioWidgetActionReceiver::class.java)
                .setAction(RADIO_WIDGET_ACTION).putExtra("command", command)
            return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

class NebulaRadioWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getStringExtra("command")) {
            RADIO_WIDGET_PICK -> context.startActivity(
                Intent(context, NebulaRadioFavoritePickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            RADIO_WIDGET_STOP, RADIO_WIDGET_TOGGLE -> {
                val pending = goAsync()
                val future = MediaController.Builder(
                    context, SessionToken(context, ComponentName(context, NebulaRadioService::class.java))
                ).buildAsync()
                future.addListener({
                    try {
                        val controller = future.get()
                        when (intent.getStringExtra("command")) {
                            RADIO_WIDGET_STOP -> controller.stop()
                            RADIO_WIDGET_TOGGLE -> {
                                if (controller.currentMediaItem == null) {
                                    context.startActivity(
                                        Intent(context, NebulaRadioFavoritePickerActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } else if (controller.isPlaying) controller.pause() else controller.play()
                            }
                        }
                        NebulaRadioWidgetProvider.refreshAll(
                            context,
                            controller.mediaMetadata.title?.toString(),
                            controller.mediaMetadata.artist?.toString(),
                            controller.isPlaying
                        )
                    } catch (_: Exception) {
                        NebulaRadioWidgetProvider.refreshAll(context)
                    } finally {
                        MediaController.releaseFuture(future)
                        pending.finish()
                    }
                }, context.mainExecutor)
            }
        }
    }
}

class NebulaRadioFavoritePickerActivity : Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val favorites = readRadioWidgetFavorites(this)
        if (favorites.isEmpty()) {
            AlertDialog.Builder(this).setTitle("NEBULA RADIO")
                .setMessage("Es sind noch keine Radio-Favoriten gespeichert. Öffne NEBULA Radio und markiere Sender mit dem Herz.")
                .setPositiveButton("OK") { _, _ -> finish() }
                .setOnCancelListener { finish() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle("RADIO-FAVORIT AUSWÄHLEN")
            .setItems(favorites.map { it.name }.toTypedArray()) { _, which ->
                val station = favorites[which]
                NebulaRadioService.play(this, station.url, station.name,
                    listOf(station.tags, station.country).filter { it.isNotBlank() }.joinToString(" · "),
                    station.favicon)
                NebulaRadioWidgetProvider.refreshAll(this, station.name,
                    listOf(station.country, station.tags).filter { it.isNotBlank() }.joinToString(" · "), true)
                finish()
            }
            .setNegativeButton("Abbrechen") { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }
}