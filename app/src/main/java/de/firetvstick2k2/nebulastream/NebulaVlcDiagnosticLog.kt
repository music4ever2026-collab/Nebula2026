package de.firetvstick2k2.nebulastream

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Detailed, shareable LibVLC trace in Downloads/NEBULA. */
internal class NebulaVlcDiagnosticLog(context: Context, sourceUri: Uri) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val outputUri: Uri?
    private val outputStream: OutputStream?
    val displayName: String

    init {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        displayName = "NEBULA_LibVLC_$stamp.txt"
        var createdUri: Uri? = null
        var stream: OutputStream? = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NEBULA")
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                createdUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("MediaStore konnte Logdatei nicht anlegen")
                stream = resolver.openOutputStream(createdUri!!, "w")
                    ?: throw IllegalStateException("Logdatei konnte nicht geöffnet werden")
            } else {
                val folder = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NEBULA").apply { mkdirs() }
                stream = File(folder, displayName).outputStream()
            }
        }.onFailure { android.util.Log.e("NebulaVLCLog", "Could not create Downloads log", it) }
        outputUri = createdUri
        outputStream = stream
        write("LOG_START", "file=$displayName; sourceUri=$sourceUri; android=${Build.VERSION.RELEASE}; sdk=${Build.VERSION.SDK_INT}")
        if (outputStream == null) write("LOG_ERROR", "Logfile creation failed. Check Android Downloads access.")
    }

    @Synchronized
    fun write(tag: String, message: String) {
        val safeMessage = NebulaDiagnosticLogger.sanitize(message)
        val line = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())} [$tag] $safeMessage\n"
        runCatching {
            outputStream?.write(line.toByteArray(Charsets.UTF_8))
            outputStream?.flush()
        }.onFailure { android.util.Log.e("NebulaVLCLog", "Log write failed: $tag", it) }
        android.util.Log.i("NebulaVLC", "$tag: $safeMessage")
        NebulaDiagnosticLogger.writeAsync(
            appContext,
            "VLC_" + tag,
            safeMessage,
            if (tag.contains("ERROR", true) || tag.contains("EXCEPTION", true)) "ERROR" else "INFO"
        )
    }

    @Synchronized
    fun close() {
        write("LOG_END", "LibVLC session closed")
        runCatching { outputStream?.close() }
        outputUri?.let { uri ->
            runCatching {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, values, null, null)
            }
        }
    }
}
