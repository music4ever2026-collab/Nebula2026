package de.firetvstick2k2.nebulastream

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.widget.RemoteViews
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.json.JSONArray
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val MP3_WIDGET_ACTION = "de.firetvstick2k2.nebulastream.MP3_WIDGET_ACTION"
private const val MP3_WIDGET_PLAY_PAUSE = "play_pause"
private const val MP3_WIDGET_PREVIOUS = "previous"
private const val MP3_WIDGET_NEXT = "next"
private const val MP3_WIDGET_PLAYLISTS = "playlists"
private const val MP3_WIDGET_TIMER = "sleep_timer"

class NebulaMp3WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> updateWidget(context, manager, id) }
    }

    companion object {
        fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_nebula_mp3)
            attachActions(context, views, id)
            setTimerView(context, views)
            manager.updateAppWidget(id, views)
        }

        fun refreshTimer(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NebulaMp3WidgetProvider::class.java))
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_nebula_mp3)
                setTimerView(context, views)
                manager.partiallyUpdateAppWidget(id, views)
            }
        }

        private fun setTimerView(context: Context, views: RemoteViews) {
            val state = NebulaWidgetSleepTimer.state(context, WidgetPlayback.MP3)
            if (state.active) {
                views.setTextViewText(R.id.mp3_widget_timer, context.getString(R.string.player_sleep_timer))
                views.setChronometer(R.id.mp3_widget_timer_countdown,
                    SystemClock.elapsedRealtime() + state.remaining, "%s", true)
                views.setChronometerCountDown(R.id.mp3_widget_timer_countdown, true)
                views.setViewVisibility(R.id.mp3_widget_timer_countdown, android.view.View.VISIBLE)
            } else {
                views.setTextViewText(R.id.mp3_widget_timer, context.getString(R.string.widget_sleep_timer_set))
                views.setViewVisibility(R.id.mp3_widget_timer_countdown, android.view.View.GONE)
            }
            views.setOnClickPendingIntent(R.id.mp3_widget_timer, timerIntent(context))
        }

        private fun timerIntent(context: Context): PendingIntent {
            val intent = Intent(context, NebulaWidgetSleepTimerActivity::class.java)
                .putExtra("playback_type", "mp3")
            return PendingIntent.getActivity(context, 9911, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun refreshAll(context: Context, player: Player) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NebulaMp3WidgetProvider::class.java))
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_nebula_mp3)
                val metadata = player.mediaMetadata
                views.setTextViewText(R.id.mp3_widget_title, metadata.title?.toString() ?: context.getString(R.string.player_mp3))
                views.setTextViewText(R.id.mp3_widget_artist, metadata.artist?.toString() ?: context.getString(R.string.widget_mp3_ready))
                views.setImageViewResource(
                    R.id.mp3_widget_play_pause,
                    if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                )
                val artworkUri = metadata.artworkUri?.toString()
                // Reuse cached artwork in the full RemoteViews update. This prevents
                // the launcher icon flashing on every playback/progress refresh.
                val cachedArtwork = NebulaWidgetArtwork.cached(artworkUri)
                if (cachedArtwork != null) {
                    views.setImageViewBitmap(R.id.mp3_widget_cover, cachedArtwork)
                } else if (artworkUri.isNullOrBlank()) {
                    views.setImageViewResource(R.id.mp3_widget_cover, R.mipmap.ic_launcher)
                }
                val duration = player.duration.takeIf { it > 0L } ?: 0L
                val position = player.currentPosition.coerceAtLeast(0L)
                views.setTextViewText(R.id.mp3_widget_elapsed, formatTime(position))
                views.setTextViewText(R.id.mp3_widget_duration, formatTime(duration))
                views.setProgressBar(
                    R.id.mp3_widget_progress,
                    1000,
                    if (duration > 0L) ((position * 1000L) / duration).toInt().coerceIn(0, 1000) else 0,
                    false
                )
                attachActions(context, views, id)
                setTimerView(context, views)
                manager.updateAppWidget(id, views)
                if (!artworkUri.isNullOrBlank()) {
                    NebulaWidgetArtwork.load(context, artworkUri) { bitmap ->
                        if (bitmap != null) {
                            val artworkUpdate = RemoteViews(context.packageName, R.layout.widget_nebula_mp3)
                            artworkUpdate.setImageViewBitmap(R.id.mp3_widget_cover, bitmap)
                            manager.partiallyUpdateAppWidget(id, artworkUpdate)
                        }
                    }
                }
            }
        }

        private fun formatTime(milliseconds: Long): String {
            val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(milliseconds)
            return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60)
        }

        private fun attachActions(context: Context, views: RemoteViews, id: Int) {
            views.setOnClickPendingIntent(R.id.mp3_widget_previous, actionIntent(context, MP3_WIDGET_PREVIOUS, 10 + id))
            views.setOnClickPendingIntent(R.id.mp3_widget_play_pause, actionIntent(context, MP3_WIDGET_PLAY_PAUSE, 20 + id))
            views.setOnClickPendingIntent(R.id.mp3_widget_next, actionIntent(context, MP3_WIDGET_NEXT, 30 + id))
            views.setOnClickPendingIntent(R.id.mp3_widget_playlist, actionIntent(context, MP3_WIDGET_PLAYLISTS, 40 + id))
        }

        private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, NebulaMp3WidgetActionReceiver::class.java).setAction(MP3_WIDGET_ACTION)
                .putExtra("command", action)
            return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

class NebulaMp3WidgetActionReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra("command") ?: "unknown"
        NebulaWidgetLog.write(context, "MP3_WIDGET", "tap command=$command")
        when (command) {
            MP3_WIDGET_PLAYLISTS -> {
                NebulaWidgetLog.write(context, "MP3_WIDGET", "opening playlist picker")
                context.startActivity(Intent(context, NebulaMp3PlaylistPickerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> {
                val pending = goAsync()
                val appContext = context.applicationContext
                val completed = AtomicBoolean(false)
                val startedAt = SystemClock.elapsedRealtime()
                val timeoutHandler = Handler(Looper.getMainLooper())
                NebulaWidgetLog.write(appContext, "MP3_WIDGET", "connecting MediaController; context=application; timeoutMs=10000")
                val future = MediaController.Builder(appContext,
                    SessionToken(appContext, ComponentName(appContext, NebulaMusicService::class.java))).buildAsync()
                val timeout = Runnable {
                    if (completed.compareAndSet(false, true)) {
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET",
                            "CONTROLLER CONNECTION TIMEOUT afterMs=${SystemClock.elapsedRealtime() - startedAt}; futureDone=${future.isDone}; futureCancelled=${future.isCancelled}")
                        future.cancel(false)
                        MediaController.releaseFuture(future)
                        pending.finish()
                    }
                }
                timeoutHandler.postDelayed(timeout, 10_000L)
                future.addListener({
                    if (!completed.compareAndSet(false, true)) {
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET",
                            "controller callback arrived after receiver timeout; futureDone=${future.isDone}")
                        MediaController.releaseFuture(future)
                        return@addListener
                    }
                    timeoutHandler.removeCallbacks(timeout)
                    try {
                        val controller = future.get()
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET",
                            "controller connected afterMs=${SystemClock.elapsedRealtime() - startedAt}; isPlaying=${controller.isPlaying}; state=${controller.playbackState}; items=${controller.mediaItemCount}; currentIndex=${controller.currentMediaItemIndex}")
                        when (command) {
                            MP3_WIDGET_PLAY_PAUSE -> {
                                val wasPlaying = controller.isPlaying
                                NebulaWidgetLog.write(appContext, "MP3_WIDGET", "toggle requested; wasPlaying=$wasPlaying")
                                if (wasPlaying) controller.pause() else controller.play()
                            }
                            MP3_WIDGET_PREVIOUS -> { NebulaWidgetLog.write(appContext, "MP3_WIDGET", "previous requested"); controller.seekToPreviousMediaItem() }
                            MP3_WIDGET_NEXT -> { NebulaWidgetLog.write(appContext, "MP3_WIDGET", "next requested"); controller.seekToNextMediaItem() }
                            else -> NebulaWidgetLog.write(appContext, "MP3_WIDGET", "unknown command=$command")
                        }
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET",
                            "command dispatched; isPlaying=${controller.isPlaying}; state=${controller.playbackState}; currentIndex=${controller.currentMediaItemIndex}")
                        NebulaMp3WidgetProvider.refreshAll(appContext, controller)
                    } catch (error: Exception) {
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET",
                            "controller/action FAILED: ${error.javaClass.name}: ${error.message}\n${android.util.Log.getStackTraceString(error)}")
                    } finally {
                        MediaController.releaseFuture(future)
                        NebulaWidgetLog.write(appContext, "MP3_WIDGET", "controller future released; receiver finished")
                        pending.finish()
                    }
                }, java.util.concurrent.Executor { runnable -> runnable.run() })
            }
        }
    }
}

class NebulaMp3PlaylistPickerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val playlists = runCatching {
            val raw = getSharedPreferences("nebula_music_library", MODE_PRIVATE).getString("playlists", "[]") ?: "[]"
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val ids = item.getJSONArray("ids")
                item.getString("name") to (0 until ids.length()).map { ids.getLong(it) }
            }
        }.getOrDefault(emptyList())

        if (playlists.isEmpty()) {
            AlertDialog.Builder(this).setTitle(getString(R.string.player_mp3))
                .setMessage(getString(R.string.player_no_playlists))
                .setPositiveButton(R.string.action_ok) { _, _ -> finish() }.setOnCancelListener { finish() }.show()
            return
        }

        AlertDialog.Builder(this).setTitle(getString(R.string.player_choose_playlist))
            .setItems(playlists.map { it.first }.toTypedArray()) { _, which ->
                playPlaylist(playlists[which].second)
            }
            .setNegativeButton(getString(R.string.action_cancel)) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun playPlaylist(ids: List<Long>) {
        if (ids.isEmpty()) {
            finish()
            return
        }
        val tracks = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection = "${MediaStore.Audio.Media._ID} IN (${ids.joinToString(",") { "?" }})"
        val args = ids.map(Long::toString).toTypedArray()
        val found = mutableMapOf<Long, MediaItem>()
        try {
            contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, args, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val metadata = MediaMetadata.Builder()
                        .setTitle(cursor.getString(titleColumn))
                        .setArtist(cursor.getString(artistColumn))
                        .setAlbumTitle(cursor.getString(albumColumn))
                        .setArtworkUri(Uri.parse("content://media/external/audio/albumart/" + cursor.getLong(albumIdColumn)))
                        .build()
                    found[id] = MediaItem.Builder().setMediaId(id.toString()).setUri(uri).setMediaMetadata(metadata).build()
                }
            }
        } catch (_: SecurityException) {
            finish()
            return
        }
        ids.forEach { id -> found[id]?.let(tracks::add) }
        if (tracks.isEmpty()) {
            AlertDialog.Builder(this).setTitle(getString(R.string.mp3_playlist_unavailable))
                .setMessage(getString(R.string.mp3_playlist_unreadable))
                .setPositiveButton(R.string.action_ok) { _, _ -> finish() }.show()
            return
        }
        val future = MediaController.Builder(this,
            SessionToken(this, ComponentName(this, NebulaMusicService::class.java))).buildAsync()
        future.addListener({
            try {
                val controller = future.get()
                NebulaWidgetLog.write(this, "MP3_PLAYLIST", "selected playlist; requestedIds=${ids.size}; resolvedTracks=${tracks.size}")
                controller.setMediaItems(tracks, 0, 0L)
                controller.prepare()
                controller.play()
                NebulaWidgetLog.write(this, "MP3_PLAYLIST", "playlist submitted to controller")
            } catch (error: Exception) {
                NebulaWidgetLog.write(this, "MP3_PLAYLIST", "playlist start FAILED: ${error.javaClass.name}: ${error.message}\n${android.util.Log.getStackTraceString(error)}")
            } finally {
                MediaController.releaseFuture(future)
                finish()
            }
        }, mainExecutor)
    }
}
