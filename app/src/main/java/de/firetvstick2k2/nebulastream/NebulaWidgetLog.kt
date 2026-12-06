package de.firetvstick2k2.nebulastream

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small, widget-only diagnostic log. On Android 10+ it writes directly to
 * /storage/emulated/0/Download/NEBULA_Widget_Log.txt via MediaStore.
 */
internal object NebulaWidgetLog {
    private const val PREFS = "nebula_widget_diagnostics"
    private const val URI_KEY = "log_uri"
    private const val FILE_NAME = "NEBULA_Widget_Log.txt"
    private val lock = Any()

    fun write(context: Context, area: String, message: String) {
        synchronized(lock) {
            runCatching {
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.GERMANY).format(Date())
                val line = "$timestamp [$area] $message\n"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appendToDownloads(context, line)
                } else {
                    val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: return
                    val file = java.io.File(dir, FILE_NAME)
                    file.appendText(line, Charsets.UTF_8)
                }
            }
        }
    }

    private fun appendToDownloads(context: Context, line: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val resolver = context.contentResolver
        var uri: Uri? = prefs.getString(URI_KEY, null)?.let(Uri::parse)
        var output = uri?.let { runCatching { resolver.openOutputStream(it, "wa") }.getOrNull() }
        if (output == null) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Downloads log")
            prefs.edit().putString(URI_KEY, uri.toString()).apply()
            output = resolver.openOutputStream(uri, "wa")
                ?: throw IllegalStateException("Could not open Downloads log")
        }
        output.bufferedWriter(Charsets.UTF_8).use { it.append(line) }
    }
}
