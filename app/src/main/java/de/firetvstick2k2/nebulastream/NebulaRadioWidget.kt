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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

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
            item.optString("name", context.getString(R.string.radio_unknown_station)), url,
            item.optString("country"), item.optString("tags"), item.optString("favicon")
        )
    }
}.getOrDefault(emptyList())

class NebulaRadioWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        NebulaWidgetLog.write(context, "RADIO_WIDGET", "provider onUpdate widgetCount=${ids.size}")
        ids.forEach { id -> updateWidget(context, manager, id) }
    }

    companion object {
        fun refreshAll(context: Context, title: String? = null, subtitle: String? = null, isPlaying: Boolean = false, artworkUri: String? = null) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NebulaRadioWidgetProvider::class.java))
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
                val favorites = readRadioWidgetFavorites(context)
                views.setTextViewText(R.id.radio_widget_title, title?.takeIf { it.isNotBlank() }
                    ?: favorites.firstOrNull()?.name ?: context.getString(R.string.radio_choose_station))
                views.setTextViewText(R.id.radio_widget_subtitle, subtitle?.takeIf { it.isNotBlank() }
                    ?: if (favorites.isEmpty()) context.getString(R.string.radio_favorites_empty) else context.getString(R.string.radio_favorites_count, favorites.size))
                val logoUri = artworkUri?.takeIf { it.isNotBlank() } ?: favorites.firstOrNull()?.favicon
                // Keep cached station artwork in the full update to avoid flashing
                // the app icon during frequent playback-state refreshes.
                val cachedLogo = NebulaWidgetArtwork.cached(logoUri)
                if (cachedLogo != null) {
                    views.setImageViewBitmap(R.id.radio_widget_logo, cachedLogo)
                } else if (logoUri.isNullOrBlank()) {
                    views.setImageViewResource(R.id.radio_widget_logo, R.mipmap.ic_launcher)
                }
                views.setImageViewResource(
                    R.id.radio_widget_play_pause,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                )
                attachActions(context, views, id)
                setTimerView(context, views)
                manager.updateAppWidget(id, views)
                if (!logoUri.isNullOrBlank()) {
                    NebulaWidgetArtwork.load(context, logoUri) { bitmap ->
                        if (bitmap != null) {
                            val artworkUpdate = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
                            artworkUpdate.setImageViewBitmap(R.id.radio_widget_logo, bitmap)
                            manager.partiallyUpdateAppWidget(id, artworkUpdate)
                        }
                    }
                }
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
            val favorite = readRadioWidgetFavorites(context).firstOrNull()
            views.setTextViewText(R.id.radio_widget_title, favorite?.name ?: context.getString(R.string.radio_choose_station))
            views.setTextViewText(R.id.radio_widget_subtitle,
                if (favorite == null) context.getString(R.string.radio_favorites_empty) else "${favorite.country} · ${favorite.tags}".trim(' ', '·'))
            val cachedLogo = NebulaWidgetArtwork.cached(favorite?.favicon)
            if (cachedLogo != null) {
                views.setImageViewBitmap(R.id.radio_widget_logo, cachedLogo)
            } else if (favorite?.favicon.isNullOrBlank()) {
                views.setImageViewResource(R.id.radio_widget_logo, R.mipmap.ic_launcher)
            }
            attachActions(context, views, id)
            setTimerView(context, views)
            manager.updateAppWidget(id, views)
            if (!favorite?.favicon.isNullOrBlank()) {
                NebulaWidgetArtwork.load(context, favorite?.favicon) { bitmap ->
                    if (bitmap != null) {
                        val artworkUpdate = RemoteViews(context.packageName, R.layout.widget_nebula_radio)
                        artworkUpdate.setImageViewBitmap(R.id.radio_widget_logo, bitmap)
                        manager.partiallyUpdateAppWidget(id, artworkUpdate)
                    }
                }
            }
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
                views.setTextViewText(R.id.radio_widget_timer, context.getString(R.string.radio_sleep_timer))
                views.setChronometer(R.id.radio_widget_timer_countdown,
                    SystemClock.elapsedRealtime() + state.remaining, "%s", true)
                views.setChronometerCountDown(R.id.radio_widget_timer_countdown, true)
                views.setViewVisibility(R.id.radio_widget_timer_countdown, android.view.View.VISIBLE)
            } else {
                views.setTextViewText(R.id.radio_widget_timer, context.getString(R.string.radio_sleep_timer_set))
                views.setViewVisibility(R.id.radio_widget_timer_countdown, android.view.View.GONE)
            }
            val intent = Intent(context, NebulaWidgetSleepTimerActivity::class.java)
                .putExtra("playback_type", "radio")
            val pending = PendingIntent.getActivity(context, 9912, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.radio_widget_timer, pending)
        }

        private fun attachActions(context: Context, views: RemoteViews, id: Int) {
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
        val command = intent.getStringExtra("command") ?: "unknown"
        val appContext = context.applicationContext
        NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "tap command=$command")
        when (command) {
            RADIO_WIDGET_PICK -> {
                NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "opening favorite picker")
                appContext.startActivity(Intent(appContext, NebulaRadioFavoritePickerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            RADIO_WIDGET_STOP, RADIO_WIDGET_TOGGLE -> {
                val pending = goAsync()
                val completed = AtomicBoolean(false)
                val startedAt = SystemClock.elapsedRealtime()
                val timeoutHandler = Handler(Looper.getMainLooper())
                NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                    "connecting MediaController; context=application; timeoutMs=10000")
                val future = MediaController.Builder(
                    appContext,
                    SessionToken(appContext, ComponentName(appContext, NebulaRadioService::class.java))
                ).buildAsync()
                val timeout = Runnable {
                    if (completed.compareAndSet(false, true)) {
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                            "CONTROLLER CONNECTION TIMEOUT afterMs=${SystemClock.elapsedRealtime() - startedAt}; futureDone=${future.isDone}; futureCancelled=${future.isCancelled}; command=$command")
                        future.cancel(false)
                        MediaController.releaseFuture(future)
                        NebulaRadioWidgetProvider.refreshAll(appContext)
                        pending.finish()
                    }
                }
                timeoutHandler.postDelayed(timeout, 10_000L)
                future.addListener({
                    if (!completed.compareAndSet(false, true)) {
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                            "controller callback arrived after receiver timeout; futureDone=${future.isDone}")
                        MediaController.releaseFuture(future)
                        return@addListener
                    }
                    timeoutHandler.removeCallbacks(timeout)
                    try {
                        val controller = future.get()
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                            "controller connected afterMs=${SystemClock.elapsedRealtime() - startedAt}; isPlaying=${controller.isPlaying}; state=${controller.playbackState}; hasItem=${controller.currentMediaItem != null}; title=${controller.mediaMetadata.title}")
                        when (command) {
                            RADIO_WIDGET_STOP -> {
                                NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "stop requested")
                                controller.stop()
                            }
                            RADIO_WIDGET_TOGGLE -> {
                                if (controller.currentMediaItem == null) {
                                    NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "no current media item; opening favorite picker")
                                    appContext.startActivity(Intent(appContext, NebulaRadioFavoritePickerActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } else if (controller.playWhenReady) {
                                    // Use the user's playback intent, not isPlaying (which is also false while buffering).
                                    NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                                        "pause requested; playWhenReady=true; state=${controller.playbackState}")
                                    controller.pause()
                                } else {
                                    // A paused live stream normally remains READY. Recover explicitly if the
                                    // service has returned to IDLE/ENDED before asking it to play again.
                                    val stateBeforePlay = controller.playbackState
                                    NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                                        "play requested; playWhenReady=false; state=$stateBeforePlay")
                                    if (stateBeforePlay == androidx.media3.common.Player.STATE_IDLE ||
                                        stateBeforePlay == androidx.media3.common.Player.STATE_ENDED) {
                                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                                            "player needs prepare before resume; state=$stateBeforePlay")
                                        controller.prepare()
                                    }
                                    controller.play()
                                }
                            }
                        }
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                            "command dispatched; isPlaying=${controller.isPlaying}; state=${controller.playbackState}; hasItem=${controller.currentMediaItem != null}")
                        NebulaRadioWidgetProvider.refreshAll(
                            appContext,
                            controller.mediaMetadata.title?.toString(),
                            controller.mediaMetadata.artist?.toString(),
                            controller.isPlaying,
                            controller.mediaMetadata.artworkUri?.toString()
                        )
                    } catch (error: Exception) {
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET",
                            "controller/action FAILED: ${error.javaClass.name}: ${error.message}\n${android.util.Log.getStackTraceString(error)}")
                        NebulaRadioWidgetProvider.refreshAll(appContext)
                    } finally {
                        MediaController.releaseFuture(future)
                        NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "controller future released; receiver finished")
                        pending.finish()
                    }
                }, java.util.concurrent.Executor { runnable -> runnable.run() })
            }
            else -> NebulaWidgetLog.write(appContext, "RADIO_WIDGET", "unknown command=$command")
        }
    }
}

class NebulaRadioFavoritePickerActivity : Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val favorites = readRadioWidgetFavorites(this)
        NebulaWidgetLog.write(this, "RADIO_PICKER", "opened favoritesCount=${favorites.size}")
        if (favorites.isEmpty()) {
            AlertDialog.Builder(this).setTitle(R.string.radio_title)
                .setMessage(R.string.radio_no_favorites_saved)
                .setPositiveButton(R.string.action_ok) { _, _ -> finish() }
                .setOnCancelListener { finish() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle(R.string.radio_pick_favorite)
            .setItems(favorites.map { it.name }.toTypedArray()) { _, which ->
                val station = favorites[which]
                NebulaWidgetLog.write(this, "RADIO_PICKER",
                    "station selected name=${station.name}; url=${station.url}")
                NebulaRadioService.play(this, station.url, station.name,
                    listOf(station.tags, station.country).filter { it.isNotBlank() }.joinToString(" · "),
                    station.favicon)
                NebulaRadioWidgetProvider.refreshAll(this, station.name,
                    listOf(station.country, station.tags).filter { it.isNotBlank() }.joinToString(" · "), true, station.favicon)
                finish()
            }
            .setNegativeButton(R.string.radio_cancel) { _, _ ->
                NebulaWidgetLog.write(this, "RADIO_PICKER", "selection cancelled")
                finish()
            }
            .setOnCancelListener {
                NebulaWidgetLog.write(this, "RADIO_PICKER", "picker dismissed")
                finish()
            }
            .show()
    }
}
