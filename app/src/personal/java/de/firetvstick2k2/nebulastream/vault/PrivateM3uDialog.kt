package de.firetvstick2k2.nebulastream.vault

import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.firetvstick2k2.nebulastream.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

private val M3uPanel = Color(0xFF101A27)
private val M3uBack = Color(0xFF05080D)
private val M3uBlue = Color(0xFF00A8FF)
private val M3uMuted = Color(0xFF9EADBC)
private const val CHANNEL_PAGE = 100

// Only invoked on explicit URL import. No probing on opening a list, no
// authentication/cookie forwarding or raw URL diagnostics. Bound body and
// redirect count, preserve ordinary server-provided relative links.
private fun fetchPrivateM3u(raw: String, cancelled: () -> Boolean): Pair<String, String> {
    require(PrivateM3u.validUrl(raw))
    val deadline = SystemClock.elapsedRealtime() + 20_000
    var current = raw
    repeat(4) { hop ->
        check(!cancelled() && SystemClock.elapsedRealtime() < deadline)
        val connection = URL(current).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 7000
            connection.readTimeout = 5000
            connection.setRequestProperty("User-Agent", "NEBULA/1.1")
            val status = connection.responseCode
            if (status in setOf(301, 302, 303, 307, 308)) {
                require(hop < 3)
                val location = connection.getHeaderField("Location") ?: error("Redirect unavailable")
                val next = URI(current).resolve(location).toString()
                require(PrivateM3u.validUrl(next))
                require(!URI(current).scheme.equals("https", true) || URI(next).scheme.equals("https", true))
                current = next
            } else {
                require(status in 200..299)
                val size = connection.contentLengthLong
                require(size < 0L || size <= PrivateM3u.MAX_INPUT)
                val text = connection.inputStream.use { input ->
                    PrivateM3u.readText(input) { cancelled() || SystemClock.elapsedRealtime() >= deadline }
                }
                check(!cancelled() && SystemClock.elapsedRealtime() < deadline)
                return text to current
            }
        } finally { connection.disconnect() }
    }
    error("Too many redirects")
}

@Composable
internal fun PrivateM3uDialog(activity: FragmentActivity, folder: File, onClose: () -> Unit,
                              onPlay: (PrivateM3uChannel) -> Unit) {
    val scope = rememberCoroutineScope()
    var store by remember { mutableStateOf<PrivateM3uStore?>(null) }
    var lists by remember { mutableStateOf<List<PrivateM3uList>>(emptyList()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var channels by remember { mutableStateOf<List<PrivateM3uChannel>>(emptyList()) }
    var revision by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }
    var operation by remember { mutableStateOf<String?>(null) }
    var targetId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var pendingFile by remember { mutableStateOf<Uri?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun clearDraft() {
        operation = null; targetId = null; pendingFile = null; name = ""; url = ""
    }
    DisposableEffect(activity.lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                activeJob?.cancel()
                activeJob = null
                clearDraft()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            activeJob?.cancel()
        }
    }

    LaunchedEffect(folder) {
        try {
            val result = withContext(Dispatchers.IO) { PrivateM3uStore(folder) }
            store = result
            lists = withContext(Dispatchers.IO) { result.lists() }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { notice = activity.getString(R.string.private_m3u_error) }
    }

    LaunchedEffect(store, selectedId, revision) {
        val id = selectedId
        val current = store
        channels = emptyList()
        if (id != null && current != null) {
            try { channels = withContext(Dispatchers.IO) { current.channels(id) } }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { notice = activity.getString(R.string.private_m3u_error) }
        }
    }

    fun perform(block: suspend (PrivateM3uStore) -> Unit) {
        val current = store ?: return
        if (activeJob?.isActive == true) return
        notice = null
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block(current)
                lists = withContext(Dispatchers.IO) { current.lists() }
                revision++
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { notice = activity.getString(R.string.private_m3u_error) }
            finally { if (activeJob === kotlin.coroutines.coroutineContext[Job]) activeJob = null }
        }
        activeJob = job
        job.start()
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && store != null) {
            pendingFile = uri
            name = activity.getString(R.string.private_m3u_new)
            operation = "file"
            // The chosen file is read once after explicit name confirmation.
            // No persistent read grant or chosen source path in storage.
            scope.launch {
                val label = withContext(Dispatchers.IO) { runCatching {
                    activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
                    }
                }.getOrNull() }
                if (pendingFile == uri && operation == "file" && !label.isNullOrBlank()) name = label.take(100)
            }
        }
    }

    fun goBack() {
        if (selectedId != null) {
            selectedId = null; channels = emptyList(); query = ""; page = 0; notice = null
        } else {
            activeJob?.cancel(); clearDraft(); onClose()
        }
    }

    val busy = activeJob != null
    val selected = lists.firstOrNull { it.id == selectedId }
    val filtered = remember(channels, query) {
        val term = query.trim()
        channels.filter { term.isBlank() || it.title.contains(term, true) || it.group.contains(term, true) }
    }
    val pages = maxOf(1, (filtered.size + CHANNEL_PAGE - 1) / CHANNEL_PAGE)
    val pageSafe = page.coerceIn(0, pages - 1)

    Dialog(onDismissRequest = ::goBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = M3uBack) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = ::goBack) { Text(stringResource(R.string.explorer_action_back), color = M3uBlue) }
                    Text(selected?.name ?: stringResource(R.string.private_m3u_title), color = Color.White,
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                if ((store == null && notice == null) || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (selected == null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { filePicker.launch(arrayOf("application/x-mpegURL", "audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*")) },
                            enabled = store != null && !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.private_m3u_file)) }
                        Button(onClick = { name = ""; url = ""; operation = "url" },
                            enabled = store != null && !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.private_m3u_url)) }
                    }
                    if (lists.isEmpty()) Text(stringResource(R.string.private_m3u_empty), color = M3uMuted)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(lists, key = { it.id }) { list ->
                            Column(Modifier.fillMaxWidth().background(M3uPanel, RoundedCornerShape(12.dp)).padding(8.dp)) {
                                TextButton(onClick = {
                                    selectedId = list.id; query = ""; page = 0; notice = null
                                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.weight(1f)) {
                                        Text(list.name, color = Color.White, fontSize = 17.sp, maxLines = 2)
                                        Text(stringResource(R.string.menu_playlist_channel_count, list.count), color = M3uMuted)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { targetId = list.id; name = list.name; operation = "rename" }, enabled = !busy) {
                                        Text(stringResource(R.string.menu_rename_playlist), color = M3uBlue)
                                    }
                                    TextButton(onClick = { targetId = list.id; operation = "delete" }, enabled = !busy) {
                                        Text(stringResource(R.string.menu_delete), color = Color(0xFFFF8A80))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(value = query, onValueChange = { query = it.take(160); page = 0 },
                        placeholder = { Text(stringResource(R.string.action_search)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(filtered.drop(pageSafe * CHANNEL_PAGE).take(CHANNEL_PAGE)) { channel ->
                            TextButton(onClick = { onPlay(channel) }, enabled = !busy, modifier = Modifier.fillMaxWidth()
                                .background(M3uPanel, RoundedCornerShape(8.dp))) {
                                Column(Modifier.weight(1f)) {
                                    Text(channel.title, color = Color.White, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (channel.group.isNotBlank()) Text(channel.group, color = M3uMuted, maxLines = 1)
                                }
                                Text("▶", color = M3uBlue)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { page = pageSafe - 1 }, enabled = pageSafe > 0) { Text("◀") }
                        Text("${filtered.size} · ${pageSafe + 1} / $pages", color = M3uMuted)
                        Button(onClick = { page = pageSafe + 1 }, enabled = pageSafe + 1 < pages) { Text("▶") }
                    }
                }
                notice?.let { Text(it, color = M3uMuted, fontSize = 13.sp) }
            }
        }
    }

    when (operation) {
        "file", "url", "rename" -> {
            val kind = operation
            AlertDialog(onDismissRequest = ::clearDraft, containerColor = M3uPanel,
                title = { Text(stringResource(if (kind == "rename") R.string.playlist_rename_title else R.string.private_m3u_new)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it.take(100) },
                            label = { Text(stringResource(R.string.playlist_url_name)) }, singleLine = true)
                        if (kind == "url") OutlinedTextField(value = url, onValueChange = { url = it.take(PrivateM3u.MAX_URL) },
                            label = { Text(stringResource(R.string.private_m3u_url)) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password))
                        Text(stringResource(R.string.private_m3u_local_note), color = M3uMuted, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    TextButton(enabled = PrivateM3u.validName(name.trim()) && (kind != "url" || PrivateM3u.validUrl(url.trim())),
                        onClick = {
                            val value = name.trim(); val source = url.trim()
                            val file = pendingFile; val id = targetId
                            clearDraft()
                            perform { current ->
                                val job = kotlin.coroutines.coroutineContext
                                withContext(Dispatchers.IO) {
                                    if (kind == "rename") current.rename(id ?: error("No list"), value)
                                    else {
                                        val parsed = if (kind == "url") {
                                            val (text, base) = fetchPrivateM3u(source) { !job.isActive }
                                            PrivateM3u.parse(text, base, value)
                                        } else {
                                            val text = activity.contentResolver.openInputStream(file ?: error("No file"))?.use {
                                                PrivateM3u.readText(it) { !job.isActive }
                                            } ?: error("File unavailable")
                                            PrivateM3u.parse(text, null, value)
                                        }
                                        current.add(value, parsed) { !job.isActive }
                                    }
                                }
                            }
                        }) { Text(stringResource(R.string.action_save), color = M3uBlue) }
                },
                dismissButton = { TextButton(onClick = ::clearDraft) { Text(stringResource(R.string.action_cancel)) } })
        }
        "delete" -> AlertDialog(onDismissRequest = ::clearDraft, containerColor = M3uPanel,
            title = { Text(stringResource(R.string.playlist_delete_confirm)) },
            text = { Text(stringResource(R.string.private_m3u_delete_note)) },
            confirmButton = { TextButton(onClick = {
                val id = targetId; clearDraft()
                if (id != null) perform { current -> withContext(Dispatchers.IO) { current.remove(id) } }
            }) { Text(stringResource(R.string.menu_delete), color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton(onClick = ::clearDraft) { Text(stringResource(R.string.action_cancel)) } })
    }
}
