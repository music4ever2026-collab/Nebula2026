package de.firetvstick2k2.nebulastream

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object NebulaBackupStore {
    private const val VERSION = 1
    private data class PrefSection(val prefs: String, val keys: List<String>)
    private val sections = linkedMapOf(
        "tv_library" to PrefSection("nebula_library", listOf("playlists", "active_playlist", "live_tv_cache", "live_tv_cache_updated")),
        "tv_guide" to PrefSection("nebula_tv_guide", listOf("selected_channel_order", "selected_channel_ids")),
        "radio" to PrefSection("nebula_radio", listOf("favorites")),
        "browser" to PrefSection("nebula_browser_favorites", listOf("items"))
    )

    fun create(context: Context, uri: Uri) {
        val root = JSONObject().put("format", "NEBULA_BACKUP")
            .put("version", VERSION).put("created_at", System.currentTimeMillis())
            .put("package", context.packageName)
        val data = JSONObject()
        sections.forEach { (name, spec) ->
            val prefs = context.getSharedPreferences(spec.prefs, Context.MODE_PRIVATE)
            val values = JSONObject()
            spec.keys.forEach { key ->
                if (prefs.contains(key)) {
                    when (val value = prefs.all[key]) {
                        is String -> values.put(key, value)
                        is Long -> values.put(key, value)
                        is Int -> values.put(key, value)
                        is Boolean -> values.put(key, value)
                        is Float -> values.put(key, value.toDouble())
                        else -> Unit
                    }
                }
            }
            data.put(name, values)
        }
        root.put("data", data)
        val bytes = root.toString(2).toByteArray(Charsets.UTF_8)
        require(bytes.size <= 20 * 1024 * 1024) { "Das Backup überschreitet 20 MB." }
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(bytes); out.flush()
        } ?: error("Die Backup-Datei konnte nicht angelegt werden.")
        validate(context, uri)
    }

    fun validate(context: Context, uri: Uri): JSONObject {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                require(total <= 20 * 1024 * 1024) { "Die Backup-Datei ist größer als 20 MB." }
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: error("Die Backup-Datei konnte nicht geöffnet werden.")
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        require(root.optString("format") == "NEBULA_BACKUP") { "Das ist keine kompatible Rocky Media Center-Backup-Datei." }
        require(root.optInt("version", -1) == VERSION) { "Diese Backup-Version wird nicht unterstützt." }
        val data = root.getJSONObject("data")
        sections.forEach { (name, spec) ->
            val values = data.getJSONObject(name)
            spec.keys.forEach { key ->
                if (!values.has(key)) return@forEach
                val value = values.get(key)
                require(value !is JSONObject && value !is JSONArray && value != JSONObject.NULL) {
                    "Ungültiger Wert im Bereich $name."
                }
                if (value is String) {
                    when {
                        name == "tv_library" && key == "playlists" -> validatePlaylists(value)
                        name == "tv_library" && key == "live_tv_cache" -> validateLiveTv(value)
                        name == "tv_guide" -> validateStringArray(value, "TV-Zeitung")
                        name == "radio" -> validateRadio(value)
                        name == "browser" -> validateBrowser(value)
                    }
                }
            }
        }
        return root
    }

    private fun validatePlaylists(raw: String) {
        val a = JSONArray(raw)
        require(a.length() <= 500) { "Zu viele TV-Playlists im Backup." }
        for (i in 0 until a.length()) {
            val p = a.getJSONObject(i)
            require(p.optString("id").isNotBlank() && p.optString("name").isNotBlank())
            val channels = p.getJSONArray("channels")
            require(channels.length() <= 100000) { "Zu viele TV-Sender im Backup." }
            for (j in 0 until channels.length()) {
                val c = channels.getJSONObject(j)
                require(c.optString("name").isNotBlank() && c.optString("url").isNotBlank())
            }
        }
    }

    private fun validateLiveTv(raw: String) {
        val a = JSONArray(raw)
        require(a.length() <= 100000) { "Zu viele Live-TV-Sender im Backup." }
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            require(c.optString("name").isNotBlank() && c.optString("url").isNotBlank())
        }
    }

    private fun validateStringArray(raw: String, label: String) {
        val a = JSONArray(raw)
        for (i in 0 until a.length()) require(a.get(i) is String) { "Ungültige Favoriten-Reihenfolge: $label." }
    }

    private fun validateRadio(raw: String) {
        val a = JSONArray(raw)
        for (i in 0 until a.length()) {
            val item = a.getJSONObject(i)
            require(item.optString("name").isNotBlank() && item.optString("url").isNotBlank())
        }
    }

    private fun validateBrowser(raw: String) {
        val a = JSONArray(raw)
        require(a.length() <= 1000)
        for (i in 0 until a.length()) {
            val item = a.getJSONObject(i)
            require(item.optString("title").isNotBlank() && item.optString("url").isNotBlank())
        }
    }

    fun restore(context: Context, root: JSONObject) {
        val data = root.getJSONObject("data")
        val previous = sections.mapValues { (_, spec) ->
            context.getSharedPreferences(spec.prefs, Context.MODE_PRIVATE).all.toMap()
        }
        try {
            sections.forEach { (name, spec) ->
                val prefs = context.getSharedPreferences(spec.prefs, Context.MODE_PRIVATE)
                val values = data.getJSONObject(name)
                val editor = prefs.edit()
                spec.keys.forEach { key ->
                    editor.remove(key)
                    if (values.has(key)) {
                        when (val value = values.get(key)) {
                            is String -> editor.putString(key, value)
                            is Long -> editor.putLong(key, value)
                            is Int -> editor.putInt(key, value)
                            is Boolean -> editor.putBoolean(key, value)
                            is Number -> editor.putLong(key, value.toLong())
                        }
                    }
                }
                check(editor.commit()) { "Speichern im Bereich $name fehlgeschlagen." }
            }
        } catch (error: Exception) {
            previous.forEach { (name, old) ->
                val spec = sections.getValue(name)
                val editor = context.getSharedPreferences(spec.prefs, Context.MODE_PRIVATE).edit()
                spec.keys.forEach { key ->
                    editor.remove(key)
                    when (val value = old[key]) {
                        is String -> editor.putString(key, value)
                        is Long -> editor.putLong(key, value)
                        is Int -> editor.putInt(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Float -> editor.putFloat(key, value)
                    }
                }
                editor.commit()
            }
            throw error
        }
    }

    fun summary(context: Context, root: JSONObject): String {
        val d = root.getJSONObject("data")
        fun size(section: String, key: String): Int = runCatching { JSONArray(d.getJSONObject(section).optString(key, "[]")).length() }.getOrDefault(0)
        return context.getString(R.string.backup_summary_playlists, size("tv_library", "playlists")) + "\n" +
            context.getString(R.string.backup_summary_live_tv, size("tv_library", "live_tv_cache")) + "\n" +
            context.getString(R.string.backup_summary_epg, size("tv_guide", "selected_channel_order")) + "\n" +
            context.getString(R.string.backup_summary_radio, size("radio", "favorites")) + "\n" +
            context.getString(R.string.backup_summary_browser, size("browser", "items"))
    }
}

@Composable
fun NebulaBackupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(context.getString(R.string.backup_intro)) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    var pendingSummary by remember { mutableStateOf("") }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { runCatching { NebulaBackupStore.create(context, uri) } }
            busy = false
            status = result.fold({ context.getString(R.string.backup_created) }, { context.getString(R.string.backup_create_failed) })
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) { runCatching { NebulaBackupStore.validate(context, uri) } }
            busy = false
            result.onSuccess {
                pending = it
                pendingSummary = NebulaBackupStore.summary(context, it)
            }.onFailure { status = context.getString(R.string.backup_rejected) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy && pending == null) onDismiss() },
        title = { Text(stringResource(R.string.backup_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.backup_includes))
                Text(stringResource(R.string.backup_excludes))
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(enabled = !busy && pending == null, onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    createBackup.launch("Rocky-Media-Center-Backup-$stamp.json")
                }) { Text(stringResource(R.string.backup_create)) }
                OutlinedButton(enabled = !busy && pending == null, onClick = {
                    openBackup.launch(arrayOf("application/json", "text/*", "*/*"))
                }) { Text(stringResource(R.string.backup_choose)) }
                TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        }
    )

    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = { Text(stringResource(R.string.backup_restore_description, pendingSummary)) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        val result = withContext(Dispatchers.IO) { runCatching { NebulaBackupStore.restore(context, backup) } }
                        busy = false
                        pending = null
                        status = result.fold({ context.getString(R.string.backup_restore_done) }, { context.getString(R.string.backup_restore_failed) })
                    }
                }) { Text(stringResource(R.string.backup_restore)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}
