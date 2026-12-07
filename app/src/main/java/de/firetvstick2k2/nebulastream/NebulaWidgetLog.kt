package de.firetvstick2k2.nebulastream

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Widget diagnostics shared by MP3 and Internet Radio.
 * Preferred destination: Downloads/NEBULA_Widget_Log.txt.
 * If the MediaStore entry becomes stale or unavailable, use the app-specific
 * external Downloads directory and report the failure to Logcat.
 */
internal object NebulaWidgetLog {
    private const val TAG = "NebulaWidgetLog"
    private const val PREFS = "nebula_widget_diagnostics"
    private const val URI_KEY = "log_uri"
    private const val FILE_NAME = "NEBULA_Widget_Log.txt"
    private val lock = Any()
    private val ioQueue = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Nebula-Diagnostics").apply { isDaemon = true }
    }
    private val crashHandlerInstalled = AtomicBoolean(false)

    /** Queue diagnostic writes off the UI and playback callback threads. */
    fun writeAsync(context: Context, area: String, message: String) {
        val appContext = context.applicationContext
        runCatching {
            ioQueue.execute { write(appContext, area, message) }
        }.onFailure { Log.e(TAG, "Could not queue diagnostic entry", it) }
    }

    /** Persist the fatal exception before handing it to Android's previous crash handler. */
    fun installCrashHandler(context: Context) {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                write(appContext, "APP_CRASH",
                    "uncaughtException thread=${thread.name}; ${Log.getStackTraceString(error)}")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun write(context: Context, area: String, message: String) {
        synchronized(lock) {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.GERMANY).format(Date())
            val line = "$timestamp [$area] $message\n"
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appendToDownloads(context, line)
                } else {
                    appendToAppDownloads(context, line)
                }
            } catch (error: Exception) {
                Log.e(TAG, "Could not write Downloads log; using app-specific fallback", error)
                try {
                    appendToAppDownloads(context, line)
                } catch (fallbackError: Exception) {
                    Log.e(TAG, "Fallback log write also failed", fallbackError)
                }
            }
        }
    }

    private fun appendToDownloads(context: Context, line: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val resolver = context.contentResolver
        val cachedUri = prefs.getString(URI_KEY, null)?.let(Uri::parse)

        if (cachedUri != null) {
            val cachedOutput = runCatching { resolver.openOutputStream(cachedUri, "wa") }.getOrNull()
            if (cachedOutput != null) {
                cachedOutput.bufferedWriter(Charsets.UTF_8).use { it.append(line) }
                return
            }
            // The user may have deleted/moved the file. Do not keep a dead URI.
            prefs.edit().remove(URI_KEY).apply()
            Log.w(TAG, "Cached Downloads log URI is no longer writable; recreating log")
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore could not create Downloads log")
        val output = resolver.openOutputStream(uri, "wa")
            ?: throw IllegalStateException("MediaStore could not open new Downloads log")
        output.bufferedWriter(Charsets.UTF_8).use { it.append(line) }
        prefs.edit().putString(URI_KEY, uri.toString()).apply()
    }

    private fun appendToAppDownloads(context: Context, line: String) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: throw IllegalStateException("App-specific Downloads directory unavailable")
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Could not create app-specific Downloads directory")
        }
        File(dir, FILE_NAME).appendText(line, Charsets.UTF_8)
    }
}
