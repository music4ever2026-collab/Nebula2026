package de.firetvstick2k2.nebulastream

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal object NebulaDiagnosticLogger {
    private const val TAG = "NebulaDiagnostics"
    private const val PREFS = "nebula_diagnostic_logger"
    private const val ENABLED = "enabled"
    private const val URI_KEY = "active_uri"
    private const val ROTATED_KEY = "has_rotated"
    private const val FILE_NAME = "NEBULA_Diagnostics.txt"
    private const val MAX_BYTES = 2L * 1024L * 1024L
    private val lock = Any()
    private val queue = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Nebula-Diagnostic-Writer").apply { isDaemon = true }
    }
    private val crashInstalled = AtomicBoolean(false)

    private val registeredModules = mutableListOf(
        "APP" to "App und Navigation",
        "CRASH" to "Abstürze und Exceptions",
        "WIDGETS" to "Widgets",
        "AUDIO_VIDEO" to "Audio- und Videoplayer",
        "LIVE_TV" to "Live-TV und Sender",
        "INTERNET_RADIO" to "Internetradio",
        "BROWSER" to "Browser",
        "SYSTEM" to "System und Performance",
        "EPG" to "EPG",
        "BLUETOOTH" to "Bluetooth",
        "PLAYLIST" to "Playlist-Manager",
        "NETWORK" to "Netzwerk",
        "BACKUP" to "Backup",
        "VAULT" to "Private Vault",
        "VS" to "Video Search"
    )

    fun localizedModuleLabel(context: Context, key: String): String = when (key) {
        "APP" -> context.getString(R.string.diagnostic_module_app)
        "CRASH" -> context.getString(R.string.diagnostic_module_crash)
        "WIDGETS" -> context.getString(R.string.diagnostic_module_widgets)
        "AUDIO_VIDEO" -> context.getString(R.string.diagnostic_module_audio_video)
        "LIVE_TV" -> context.getString(R.string.diagnostic_module_live_tv)
        "RADIO" -> context.getString(R.string.diagnostic_module_radio)
        "INTERNET_RADIO" -> context.getString(R.string.diagnostic_module_radio)
        "BROWSER" -> context.getString(R.string.diagnostic_module_browser)
        "SYSTEM" -> context.getString(R.string.diagnostic_module_system)
        "EPG" -> context.getString(R.string.diagnostic_module_epg)
        "BLUETOOTH" -> context.getString(R.string.diagnostic_module_bluetooth)
        "PLAYLIST" -> context.getString(R.string.diagnostic_module_playlist)
        "NETWORK" -> context.getString(R.string.diagnostic_module_network)
        "BACKUP" -> context.getString(R.string.diagnostic_module_backup)
        "VAULT" -> context.getString(R.string.diagnostic_module_vault)
        else -> modules.firstOrNull { it.first == key }?.second ?: key
    }

    val modules: List<Pair<String, String>>
        get() = synchronized(registeredModules) { registeredModules.toList() }

    fun registerModule(key: String, label: String) {
        val normalized = key.trim().uppercase(Locale.ROOT)
        if (normalized.isBlank() || label.isBlank()) return
        synchronized(registeredModules) {
            if (registeredModules.none { it.first == normalized }) registeredModules.add(normalized to label)
        }
    }

    fun writeModule(context: Context, module: String, message: String, severity: String = "INFO") {
        registerModule(module, module)
        write(context, module, message, severity)
    }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
    }

    fun isModuleEnabled(context: Context, module: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("module_" + module, true)

    fun setModuleEnabled(context: Context, module: String, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("module_" + module, enabled).apply()
    }

    private fun resolveModule(area: String): String {
        val value = area.uppercase(Locale.ROOT)
        return when {
            value.contains("CRASH") || value.contains("EXCEPTION") -> "CRASH"
            value.contains("WIDGET") -> "WIDGETS"
            value.contains("VLC") || value.contains("PLAYER") || value.contains("AUDIO") || value.contains("VIDEO") -> "AUDIO_VIDEO"
            value.contains("EPG") -> "EPG"
            value.contains("LIVE_TV") || value.contains("TV_CHANNEL") -> "LIVE_TV"
            value.contains("RADIO") -> "INTERNET_RADIO"
            value.contains("BROWSER") -> "BROWSER"
            value.contains("BLUETOOTH") -> "BLUETOOTH"
            value.contains("VAULT") -> "VAULT"
            value == "VS" || value.contains("VIDEO_SEARCH") -> "VS"
            value.contains("BACKUP") -> "BACKUP"
            value.contains("PLAYLIST") -> "PLAYLIST"
            value.contains("NETWORK") -> "NETWORK"
            value.contains("SYSTEM") || value.contains("PERFORMANCE") -> "SYSTEM"
            value.contains("APP") || value.contains("MENU") || value.contains("NAV") -> "APP"
            else -> modules.firstOrNull { value.contains(it.first) }?.first ?: "SYSTEM"
        }
    }

    fun writeAsync(context: Context, area: String, message: String, severity: String = "INFO") {
        val app = context.applicationContext
        runCatching { queue.execute { write(app, area, message, severity) } }
            .onFailure { Log.e(TAG, "Could not queue diagnostic entry", it) }
    }

    fun write(context: Context, area: String, message: String, severity: String = "INFO", error: Throwable? = null) {
        if (!isEnabled(context)) return
        val module = resolveModule(area)
        if (!isModuleEnabled(context, module)) return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.GERMANY).format(Date())
        val details = if (error == null) message else message + "\n" + Log.getStackTraceString(error)
        val safe = redact(details)
        val line = timestamp + " [" + module + "] [" + severity.uppercase(Locale.ROOT) + "] [" + area + "] " + safe + "\n"
        synchronized(lock) {
            runCatching { append(context.applicationContext, line) }
                .onFailure { Log.e(TAG, "Could not persist diagnostic entry", it) }
        }
    }

    fun sanitize(value: String): String = redact(value)

    private fun redact(value: String): String {
        var safe = value
        safe = safe.replace(
            Regex("""(?i)(password|passwd|token|authorization|api[_-]?key|license(?:[_-]?(?:key|token|secret))?|secret)(\s*[=:]\s*)(?:bearer\s+)?[^\s,;]+"""),
            "$1$2[REDACTED]"
        )
        safe = safe.replace(
            Regex("""(?i)(https?://[^:/\s]+:)[^@/\s]+@"""),
            "$1[REDACTED]@"
        )
        safe = safe.replace(
            Regex("""(?i)([?&](?:token|password|passwd|api_key|access_token|authorization|auth|license|secret)=)[^&\s]+"""),
            "$1[REDACTED]"
        )
        return safe
    }

    fun installCrashHandler(context: Context) {
        if (!crashInstalled.compareAndSet(false, true)) return
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(app, "APP_CRASH", "Uncaught exception on thread " + thread.name, "FATAL", error)
            previous?.uncaughtException(thread, error)
        }
    }

    private fun append(context: Context, line: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var uri = activeUri(context)
            if (uri != null && sizeOf(context, uri) >= MAX_BYTES) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(ROTATED_KEY, true).remove(URI_KEY).apply()
                uri = null
            }
            if (uri == null) uri = createDownloadsFile(context)
            context.contentResolver.openOutputStream(uri, "wa")?.use { output ->
                output.write(line.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: throw IllegalStateException("Could not open central diagnostic log")
        } else {
            val downloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val directory = File(downloads, "NEBULA")
            if (!directory.exists() && !directory.mkdirs()) throw IllegalStateException("Could not create diagnostics directory")
            val file = File(directory, FILE_NAME)
            if (file.exists() && file.length() >= MAX_BYTES) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                file.renameTo(File(directory, "NEBULA_Diagnostics_" + stamp + ".txt"))
            }
            file.appendText(line, Charsets.UTF_8)
        }
    }

    private fun activeUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(URI_KEY, null) ?: return null
        val uri = Uri.parse(raw)
        return runCatching { sizeOf(context, uri); uri }.getOrNull()
    }

    private fun sizeOf(context: Context, uri: Uri): Long {
        val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?: throw IllegalStateException("Could not query diagnostic file")
        cursor.use {
            if (!it.moveToFirst()) throw IllegalStateException("Diagnostic file no longer exists")
            val index = it.getColumnIndex(OpenableColumns.SIZE)
            return if (index >= 0 && !it.isNull(index)) it.getLong(index) else 0L
        }
    }

    private fun createDownloadsFile(context: Context): Uri {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = if (prefs.getBoolean(ROTATED_KEY, false))
            "NEBULA_Diagnostics_" + stamp + ".txt" else FILE_NAME
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NEBULA")
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore could not create Downloads/NEBULA log")
        prefs.edit().putString(URI_KEY, uri.toString()).apply()
        return uri
    }

    fun readLog(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = activeUri(context) ?: return context.getString(R.string.diagnostic_no_logs)
            return runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: context.getString(R.string.diagnostic_log_open_failed)
            }.getOrDefault(context.getString(R.string.diagnostic_log_read_failed))
        }
        val downloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val file = File(downloads, "NEBULA/" + FILE_NAME)
        return if (file.exists()) runCatching { file.readText() }.getOrDefault(context.getString(R.string.diagnostic_log_read_failed))
        else context.getString(R.string.diagnostic_no_logs)
    }

    fun exportLogs(context: Context): Boolean {
        val contents = readLog(context)
        if (contents == context.getString(R.string.diagnostic_no_logs)) return false
        return runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val name = "NEBULA_Diagnostics_Export_" + stamp + ".txt"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NEBULA")
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create diagnostics export")
                context.contentResolver.openOutputStream(uri, "w")?.use { it.write(contents.toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("Could not write diagnostics export")
            } else {
                val downloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val directory = File(downloads, "NEBULA")
                if (!directory.exists()) directory.mkdirs()
                File(directory, name).writeText(contents, Charsets.UTF_8)
            }
            true
        }.getOrElse {
            Log.e(TAG, "Could not export diagnostics", it)
            false
        }
    }

    fun deleteLogs(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID),
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
                arrayOf(Environment.DIRECTORY_DOWNLOADS + "/NEBULA/", "NEBULA_Diagnostics%"),
                null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    if (index >= 0) {
                        val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cursor.getLong(index))
                        runCatching { resolver.delete(uri, null, null) }
                    }
                }
            }
        } else {
            val downloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            File(downloads, "NEBULA").listFiles()
                ?.filter { it.name.startsWith("NEBULA_Diagnostics") }?.forEach { it.delete() }
        }
        prefs.edit().remove(URI_KEY).putBoolean(ROTATED_KEY, false).apply()
    }

    fun shareLogs(context: Context) {
        val contents = readLog(context)
        if (contents == context.getString(R.string.diagnostic_no_logs)) {
            Log.i(TAG, "No diagnostic log exists to share")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.diagnostic_share_subject))
            putExtra(Intent.EXTRA_TEXT, contents)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.diagnostic_share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.e(TAG, "Could not share diagnostics", it) }
    }
}

@Composable
fun NebulaDiagnosticsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(NebulaDiagnosticLogger.isEnabled(context)) }
    val moduleStates = remember {
        mutableStateMapOf<String, Boolean>().apply {
            NebulaDiagnosticLogger.modules.forEach { (key, _) -> put(key, NebulaDiagnosticLogger.isModuleEnabled(context, key)) }
        }
    }
    var showLog by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.diagnostic_heading), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.diagnostic_logging), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.diagnostic_storage_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = enabled, onCheckedChange = {
                enabled = it
                NebulaDiagnosticLogger.setEnabled(context, it)
            })
        }
        HorizontalDivider()
        Text(stringResource(R.string.diagnostic_modules), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        NebulaDiagnosticLogger.modules.forEach { (key, _) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = moduleStates[key] == true,
                    onCheckedChange = {
                        moduleStates[key] = it
                        NebulaDiagnosticLogger.setModuleEnabled(context, key, it)
                    }
                )
                Text(NebulaDiagnosticLogger.localizedModuleLabel(context, key), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { logText = NebulaDiagnosticLogger.readLog(context); showLog = true }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF00A8FF), contentColor = androidx.compose.ui.graphics.Color(0xFF001018))) { Text(stringResource(R.string.diagnostic_show)) }
            Button(onClick = { status = if (NebulaDiagnosticLogger.exportLogs(context)) context.getString(R.string.diagnostic_export_done) else context.getString(R.string.diagnostic_export_empty) }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF00A8FF), contentColor = androidx.compose.ui.graphics.Color(0xFF001018))) { Text(stringResource(R.string.diagnostic_export)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { NebulaDiagnosticLogger.shareLogs(context) }) { Text(stringResource(R.string.diagnostic_share)) }
            TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.diagnostic_delete)) }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        Text(stringResource(R.string.diagnostic_redaction_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }

    if (showLog) AlertDialog(
        onDismissRequest = { showLog = false },
        title = { Text(stringResource(R.string.diagnostic_log_title)) },
        text = {
            Text(logText.takeLast(18000), modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall)
        },
        confirmButton = { TextButton(onClick = { showLog = false }) { Text(stringResource(R.string.action_close)) } }
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.diagnostic_delete_title)) },
        text = { Text(stringResource(R.string.diagnostic_delete_description)) },
        confirmButton = {
            TextButton(onClick = {
                NebulaDiagnosticLogger.deleteLogs(context)
                status = context.getString(R.string.diagnostic_delete_done)
                confirmDelete = false
            }) { Text(stringResource(R.string.menu_delete)) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } }
    )
}
