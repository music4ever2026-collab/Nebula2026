package de.firetvstick2k2.nebulastream

import android.content.Intent
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.ui.platform.LocalContext
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebStorage
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

private val BrowserBlack = Color(0xFF000000)
private val BrowserBlue = Color(0xFF00A8FF)
private val BrowserMuted = Color(0xFF9AA9B8)
private val MediaGreen = Color(0xFF35D07F)

private data class BrowserFavorite(val title: String, val url: String)
private const val MAX_BROWSER_FAVORITES = 10

@Composable
fun NebulaBrowserScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val browserPrefs = remember { context.getSharedPreferences("nebula_browser_settings", android.content.Context.MODE_PRIVATE) }
    val session = remember { NebulaBrowserSession(browserPrefs) }
    val initialUrl = remember { session.startupUrl(browserPrefs.getBoolean("ignore_ssl_errors", false)) }
    var address by remember { mutableStateOf(initialUrl) }
    var homeSearch by remember { mutableStateOf("") }
    var startPage by remember { mutableStateOf(initialUrl.isBlank()) }
    val favorites = remember { mutableStateListOf<BrowserFavorite>().apply {
        val raw = context.getSharedPreferences("nebula_browser_favorites", android.content.Context.MODE_PRIVATE).getString("items", "[]")
        runCatching { JSONArray(raw).let { array -> for (i in 0 until minOf(array.length(), MAX_BROWSER_FAVORITES)) { val item = array.getJSONObject(i); add(BrowserFavorite(item.optString("title"), item.optString("url"))) } } }
    } }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var browserError by remember { mutableStateOf<String?>(
        if (initialUrl.isBlank() && browserPrefs.getBoolean("ignore_ssl_errors", false) &&
            (session.homeUrl().isNotBlank() || (session.restoreEnabled() && session.lastUrl().isNotBlank())))
            "Automatischer Start pausiert: Zertifikatsprüfung ist ausgeschaltet." else null
    ) }
    var consoleIssue by remember { mutableStateOf<String?>(null) }
    var fullScreen by remember { mutableStateOf(false) }
    var fullScreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var browserContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var orientationBeforeFullscreen by remember { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) }
    val detectedMedia = remember { mutableStateMapOf<String, NebulaMediaInfo>() }
    var showMediaDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var ignoreSslErrors by remember { mutableStateOf(browserPrefs.getBoolean("ignore_ssl_errors", false)) }
    var favoritesExpanded by remember { mutableStateOf(false) }
    var showFavoritesDialog by remember { mutableStateOf(false) }
    var showHomeSettings by remember { mutableStateOf(false) }
    var homeUrlInput by remember { mutableStateOf("") }
    var homeUrlError by remember { mutableStateOf(false) }
    var rememberLastPage by remember { mutableStateOf(session.restoreEnabled()) }
    var sourceEpoch by remember { mutableLongStateOf(0L) }
    var sourceSnapshot by remember { mutableStateOf<BrowserDomSnapshot?>(null) }
    var sourceBusy by remember { mutableStateOf(false) }
    var sourceExportBusy by remember { mutableStateOf(false) }
    var sourceMessage by remember { mutableStateOf<String?>(null) }
    var pendingSourceExport by remember { mutableStateOf<BrowserDomSnapshot?>(null) }
    val sourceScope = rememberCoroutineScope()
    var videoStatus by remember { mutableIntStateOf(VideoScreenWakePolicy.BROWSER_UNKNOWN) }
    var mediaWindowFocused by remember { mutableStateOf(false) }
    // Local DOM state only: no media URL, cookie, storage, text or content is read or transferred.
    LaunchedEffect(webView, browserContainer, fullScreenView, startPage, fullScreen, browserError, progress == 100, sourceEpoch) {
        videoStatus = VideoScreenWakePolicy.BROWSER_UNKNOWN
        mediaWindowFocused = false
        val view = webView ?: return@LaunchedEffect
        if (startPage || browserError != null) return@LaunchedEffect
        while (true) {
            val visibleView = fullScreenView ?: browserContainer ?: view
            mediaWindowFocused = visibleView.isShown && visibleView.rootView.hasWindowFocus()
            val status = if (mediaWindowFocused && (progress == 100 || fullScreen)) {
                withTimeoutOrNull(1_200L) {
                    suspendCancellableCoroutine<Int> { continuation ->
                        try {
                            view.evaluateJavascript(VideoScreenWakePolicy.browserVideoStateScript) { raw ->
                                if (continuation.isActive) continuation.resume(raw?.toIntOrNull() ?: VideoScreenWakePolicy.BROWSER_UNKNOWN)
                            }
                        } catch (_: RuntimeException) {
                            if (continuation.isActive) continuation.resume(VideoScreenWakePolicy.BROWSER_UNKNOWN)
                        }
                    }
                } ?: VideoScreenWakePolicy.BROWSER_UNKNOWN
            } else VideoScreenWakePolicy.BROWSER_UNKNOWN
            videoStatus = status
            delay(2_500L)
        }
    }
    val wakeVideoView = fullScreenView ?: browserContainer
    val keepBrowserScreenOn = VideoScreenWakePolicy.browser(
        status = videoStatus, nativeFullscreen = fullScreen && fullScreenView != null,
        visible = mediaWindowFocused && !startPage && browserError == null
    )
    DisposableEffect(wakeVideoView, keepBrowserScreenOn) {
        // This is the visible dialog's view, not the activity window behind it.
        val ownsFlag = wakeVideoView != null && keepBrowserScreenOn && !wakeVideoView.keepScreenOn
        if (ownsFlag) wakeVideoView?.keepScreenOn = true
        onDispose { if (ownsFlag) wakeVideoView?.keepScreenOn = false }
    }

    fun clearSource() {
        sourceEpoch++
        sourceSnapshot = null
        pendingSourceExport = null
        sourceMessage = null
        sourceBusy = false
    }

    val sourceExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val snapshot = pendingSourceExport
        pendingSourceExport = null
        if (uri != null && snapshot != null && sourceSnapshot === snapshot && snapshot.epoch == sourceEpoch && !sourceExportBusy) {
            sourceExportBusy = true
            sourceScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
                            it.write(snapshot.text)
                        } ?: error("No output")
                    }.isSuccess
                }
                if (sourceSnapshot === snapshot && snapshot.epoch == sourceEpoch)
                    sourceMessage = context.getString(if (ok) R.string.browser_source_saved else R.string.browser_source_save_error)
                sourceExportBusy = false
            }
        }
    }

    fun readSource() {
        val view = webView ?: return
        val url = view.url
        if (sourceBusy || startPage || progress != 100 || browserError != null || !BrowserSourcePolicy.eligible(url)) return
        clearSource()
        val epoch = sourceEpoch
        val title = view.title.orEmpty()
        sourceBusy = true
        try {
            view.evaluateJavascript(BrowserSourcePolicy.readDomScript) { raw ->
                if (webView !== view || epoch != sourceEpoch || view.url != url || startPage || browserError != null) return@evaluateJavascript
                sourceScope.launch {
                    val decoded = withContext(Dispatchers.Default) { BrowserSourcePolicy.decode(raw, title, epoch) }
                    if (webView !== view || epoch != sourceEpoch || view.url != url || startPage || browserError != null) return@launch
                    sourceBusy = false
                    if (decoded == null) sourceMessage = context.getString(R.string.browser_source_unavailable)
                    else sourceSnapshot = decoded
                }
            }
        } catch (_: Exception) {
            if (epoch == sourceEpoch) {
                sourceBusy = false
                sourceMessage = context.getString(R.string.browser_source_unavailable)
            }
        }
    }

    fun showInternalHome() {
        clearSource()
        val previous = webView
        webView = null
        browserContainer = null
        startPage = true
        address = ""
        progress = 0
        canGoBack = false
        canGoForward = false
        browserError = null
        consoleIssue = null
        detectedMedia.clear()
        previous?.apply {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            webViewClient = WebViewClient()
            webChromeClient = null
            destroy()
        }
    }

    fun clearBrowserData() {
        clearSource()
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            clearCache(true)
            clearFormData()
            clearSslPreferences()
        }
        showInternalHome()
        session.clearLast()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    fun recordMedia(url: String) {
        val type = NebulaMediaDetection.typeForUrl(url) ?: return
        detectedMedia.putIfAbsent(url, NebulaMediaInfo(type))
    }

    fun saveFavorites() {
        val array = JSONArray()
        favorites.forEach { array.put(JSONObject().put("title", it.title).put("url", it.url)) }
        context.getSharedPreferences("nebula_browser_favorites", android.content.Context.MODE_PRIVATE).edit().putString("items", array.toString()).apply()
    }

    fun navigate(raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        clearSource()
        if (value.equals("nebula://private", ignoreCase = true) || value.equals("nebula:private", ignoreCase = true)) {
            context.startActivity(Intent(context, PrivateSpaceActivity::class.java))
            onClose()
            return
        }
        val candidate = if (value.contains("://")) value else if (value.contains('.') && !value.contains(' ')) "https://$value" else "https://www.google.com/search?q=" + Uri.encode(value)
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return
        if (uri.scheme != "http" && uri.scheme != "https") {
            browserError = "Nur normale HTTP- und HTTPS-Webseiten werden geöffnet."
            return
        }
        browserError = null
        consoleIssue = null
        val wasStartPage = startPage
        startPage = false
        detectedMedia.clear()
        address = uri.toString()
        session.recordLast(address)
        if (!wasStartPage) webView?.loadUrl(address)
    }

    fun openConfiguredHome() {
        val configured = session.homeUrl()
        if (configured.isBlank()) showInternalHome() else navigate(configured)
    }

    fun exitFullScreen() {
        fullScreenView?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
        fullScreenView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        fullScreen = false
        webView?.visibility = View.VISIBLE
        (context as? Activity)?.let { activity ->
            activity.requestedOrientation = orientationBeforeFullscreen
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
        browserContainer?.requestLayout()
    }

    BackHandler(enabled = true) {
        when {
            sourceSnapshot != null || sourceBusy -> clearSource()
            showMediaDialog -> showMediaDialog = false
            fullScreen -> exitFullScreen()
            webView?.canGoBack() == true -> { clearSource(); webView?.goBack() }
            !startPage -> showInternalHome()
            else -> onClose()
        }
    }

    sourceSnapshot?.let { snapshot ->
        NebulaBrowserSourceDialog(
            snapshot = snapshot,
            message = sourceMessage,
            exporting = sourceExportBusy,
            onClose = { clearSource() },
            onCopy = { text ->
                val ok = runCatching {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DOM", text))
                }.isSuccess
                sourceMessage = context.getString(if (ok) R.string.browser_source_copied else R.string.browser_source_copy_error)
            },
            onExport = {
                if (!sourceExportBusy && pendingSourceExport == null && sourceSnapshot === snapshot) {
                    pendingSourceExport = snapshot
                    try { sourceExport.launch(BrowserSourcePolicy.filename(snapshot)) }
                    catch (_: Exception) {
                        pendingSourceExport = null
                        sourceMessage = context.getString(R.string.browser_source_save_error)
                    }
                }
            }
        )
    }

    // A renderer that does not return cannot leave the UI indefinitely busy.
    LaunchedEffect(sourceBusy, sourceEpoch) {
        if (sourceBusy) {
            kotlinx.coroutines.delay(12_000)
            if (sourceBusy) {
                clearSource()
                sourceMessage = context.getString(R.string.browser_source_unavailable)
            }
        }
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text("Browserdaten löschen?") },
            text = { Text("Cookies, Cache, WebStorage, Formular- und Verlaufsdaten sowie die gespeicherte letzte Seite werden entfernt. Deine Favoriten und die festgelegte Startseite bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    clearBrowserData()
                    showClearDataDialog = false
                    menuExpanded = false
                }) { Text("Jetzt löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showHomeSettings) {
        AlertDialog(
            onDismissRequest = { showHomeSettings = false },
            title = { Text("Startseite festlegen") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = homeUrlInput,
                        onValueChange = { if (it.length <= 8192) { homeUrlInput = it; homeUrlError = false } },
                        singleLine = true,
                        label = { Text("HTTP(S)-Adresse") },
                        isError = homeUrlError,
                        placeholder = { Text("https://example.org") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (homeUrlError) Text("Bitte eine gültige HTTP(S)-Adresse eingeben.", color = MaterialTheme.colorScheme.error)
                    TextButton(
                        enabled = NebulaBrowserSession.validUrl(webView?.url).isNotBlank(),
                        onClick = { homeUrlInput = NebulaBrowserSession.validUrl(webView?.url); homeUrlError = false }
                    ) { Text("Aktuelle Webseite übernehmen") }
                    TextButton(onClick = { homeUrlInput = ""; homeUrlError = false }) { Text("Rocky-Startseite (Standard)") }
                    Text("Eine leere Adresse verwendet die interne Startseite.", color = BrowserMuted)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val fixed = NebulaBrowserSession.homeInput(homeUrlInput)
                    if (homeUrlInput.isNotBlank() && fixed.isBlank()) homeUrlError = true
                    else { session.setHomeUrl(fixed); showHomeSettings = false }
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { showHomeSettings = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showFavoritesDialog) {
        AlertDialog(
            onDismissRequest = { showFavoritesDialog = false },
            title = { Text(stringResource(R.string.browser_favorites)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (favorites.isEmpty()) Text(stringResource(R.string.browser_favorites_empty), color = BrowserMuted)
                    favorites.forEach { favorite ->
                        TextButton(onClick = {
                            showFavoritesDialog = false
                            navigate(favorite.url)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(favorite.title, color = BrowserBlue, maxLines = 2)
                                Text(favorite.url, color = BrowserMuted, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFavoritesDialog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }

    if (showMediaDialog) {
        AlertDialog(
            onDismissRequest = { showMediaDialog = false },
            title = { Text(stringResource(R.string.browser_detected_media)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.browser_detected_intro))
                    detectedMedia.entries.take(12).forEach { entry ->
                        Column {
                            Text(entry.value.type, color = MediaGreen, style = MaterialTheme.typography.labelLarge)
                                Text(entry.value.detailLabel(), style = MaterialTheme.typography.bodySmall)
                            Text(entry.key, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            if (entry.value.type != "Streaming-Quelle") {
                                TextButton(onClick = { NebulaMediaDownload.enqueue(context, entry.key) }) { Text(stringResource(R.string.browser_download)) }
                            } else {
                                Text(stringResource(R.string.browser_download_unsupported), style = MaterialTheme.typography.labelSmall, color = BrowserMuted)
                            }
                        }
                    }
                    if (detectedMedia.size > 12) Text("${stringResource(R.string.browser_more_sources)} ${detectedMedia.size - 12}")
                    Text(stringResource(R.string.browser_download_hint), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showMediaDialog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!fullScreen) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
                    placeholder = { Text("Suchen", style = MaterialTheme.typography.labelSmall, color = BrowserMuted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigate(address) })
                )
                Button(onClick = { navigate(address) }, modifier = Modifier.height(42.dp), contentPadding = PaddingValues(horizontal = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = BrowserBlue, contentColor = BrowserBlack)) { Text(stringResource(R.string.browser_go), style = MaterialTheme.typography.labelMedium) }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(42.dp)) { Text("☰", color = BrowserBlue, fontSize = 25.sp) }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Zurück") }, enabled = canGoBack, onClick = { menuExpanded = false; clearSource(); webView?.goBack() })
                        DropdownMenuItem(text = { Text("Vorwärts") }, enabled = canGoForward, onClick = { menuExpanded = false; clearSource(); webView?.goForward() })
                        DropdownMenuItem(text = { Text("Neu laden") }, enabled = webView != null, onClick = { menuExpanded = false; clearSource(); browserError = null; webView?.reload() })
                        DropdownMenuItem(text = { Text("Startseite") }, onClick = { menuExpanded = false; openConfiguredHome() })
                        DropdownMenuItem(text = { Text("Startseite festlegen") }, onClick = {
                            menuExpanded = false; homeUrlInput = session.homeUrl(); homeUrlError = false; showHomeSettings = true
                        })
                        DropdownMenuItem(text = { Text("Letzte Seite merken: ${if (rememberLastPage) "EIN" else "AUS"}") }, onClick = {
                            menuExpanded = false
                            rememberLastPage = !rememberLastPage
                            session.setRestoreEnabled(rememberLastPage)
                            if (rememberLastPage) session.recordLast(webView?.url)
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.browser_favorites)) }, onClick = { menuExpanded = false; showFavoritesDialog = true })
                        DropdownMenuItem(text = { Text(if (favorites.any { it.url == webView?.url }) "Favorit gespeichert" else "Zu Favoriten hinzufügen") }, enabled = !webView?.url.isNullOrBlank() && webView?.url != "about:blank", onClick = {
                            menuExpanded = false
                            val current = webView?.url
                            if (!current.isNullOrBlank() && current != "about:blank" && favorites.none { it.url == current }) {
                                if (favorites.size >= MAX_BROWSER_FAVORITES) browserError = "Du kannst maximal 10 Favoriten speichern. Entferne zuerst einen bestehenden Favoriten."
                                else {
                                    favorites.add(BrowserFavorite(webView?.title?.takeIf { it.isNotBlank() } ?: current, current))
                                    saveFavorites()
                                    browserError = null
                                }
                            }
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.browser_source_title)) },
                            enabled = !sourceBusy && !startPage && progress == 100 && browserError == null && BrowserSourcePolicy.eligible(webView?.url),
                            onClick = { menuExpanded = false; readSource() })
                        DropdownMenuItem(text = { Text("Erkannte Medien") }, enabled = detectedMedia.isNotEmpty(), onClick = { menuExpanded = false; showMediaDialog = true })
                        DropdownMenuItem(text = { Text("Browserdaten löschen") }, onClick = { menuExpanded = false; showClearDataDialog = true })
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text("Zertifikatsprüfung ignorieren")
                                    Text(if (ignoreSslErrors) "EIN · unsichere Verbindungen erlaubt" else "AUS · Zertifikate werden geprüft", style = MaterialTheme.typography.labelSmall, color = BrowserMuted)
                                }
                            },
                            trailingIcon = {
                                Switch(checked = ignoreSslErrors, onCheckedChange = {
                                    ignoreSslErrors = it
                                    browserPrefs.edit().putBoolean("ignore_ssl_errors", it).apply()
                                })
                            },
                            onClick = {
                                ignoreSslErrors = !ignoreSslErrors
                                browserPrefs.edit().putBoolean("ignore_ssl_errors", ignoreSslErrors).apply()
                            }
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_close)) }, onClick = { menuExpanded = false; onClose() })
                    }
                }
            }
            if (sourceBusy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = BrowserBlue)
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = BrowserBlue)
            browserError?.let { message -> Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (sourceSnapshot == null) sourceMessage?.let { Text(it, color = BrowserMuted, style = MaterialTheme.typography.bodySmall) }
            consoleIssue?.let { message ->
                Text(stringResource(R.string.browser_web_notice), color = BrowserMuted, style = MaterialTheme.typography.labelSmall, maxLines = 2)

            }
        }
        if (startPage && !fullScreen) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spacer(Modifier.height(24.dp))
                Text("Startseite", color = BrowserBlue, style = MaterialTheme.typography.headlineMedium)
                
                OutlinedTextField(
                    value = homeSearch,
                    onValueChange = { homeSearch = it },
                    modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(54.dp),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    placeholder = { Text("Suchen", color = BrowserMuted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { navigate(homeSearch); homeSearch = "" })
                )
                Button(
                    onClick = { navigate(homeSearch); homeSearch = "" },
                    enabled = homeSearch.isNotBlank(),
                    modifier = Modifier.widthIn(max = 160.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrowserBlue, contentColor = BrowserBlack)
                ) { Text("Google-Suche") }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { favoritesExpanded = !favoritesExpanded }) {
                        Text("${if (favoritesExpanded) "▾" else "▸"} ${stringResource(R.string.browser_favorites)} (${favorites.size})", color = BrowserBlue)
                    }
                    Spacer(Modifier.weight(1f))
                }
                if (favoritesExpanded) {
                    if (favorites.isEmpty()) Text(stringResource(R.string.browser_favorites_empty), color = BrowserMuted, style = MaterialTheme.typography.bodySmall)
                    favorites.forEach { favorite ->
                        var askDelete by remember(favorite.url) { mutableStateOf(false) }
                        Surface(color = Color(0xFF101722), shape = MaterialTheme.shapes.small, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { navigate(favorite.url) }) {
                                    Text(favorite.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(favorite.url, color = BrowserMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                                TextButton(onClick = { askDelete = true }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                    Text("Entfernen", color = Color(0xFFFF7B7B), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (askDelete) AlertDialog(onDismissRequest = { askDelete = false }, title = { Text(stringResource(R.string.browser_delete_favorite)) }, text = { Text(favorite.title) }, confirmButton = { TextButton(onClick = { favorites.remove(favorite); saveFavorites(); askDelete = false }) { Text(stringResource(R.string.menu_delete)) } }, dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.action_cancel)) } })
                    }
                }
            }
        } else AndroidView(
            modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    val container = this
                    browserContainer = container
                    val browser = WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(false)
                        // Allow HTTP media/resources inside HTTPS pages automatically.
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        settings.mediaPlaybackRequiresUserGesture = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme?.lowercase()
                                if (scheme != "http" && scheme != "https") {
                                    browserError = "Dieser Linktyp wird im Browser nicht geöffnet."
                                    return true
                                }
                                return false
                            }
                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                if (webView !== view || startPage) return
                                clearSource()
                                url?.let { address = it; session.recordLast(it) }
                                progress = 5
                                browserError = null
                                detectedMedia.clear()
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                            }
                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                if (webView !== view || startPage) return
                                // Includes same-document history changes in SPA navigation.
                                clearSource()
                                if (url != null && url == view.url && NebulaBrowserSession.validUrl(url).isNotBlank()) { address = url; session.recordLast(url) }
                            }
                            override fun onLoadResource(view: WebView, url: String?) {
                                if (webView === view && !startPage) url?.let(::recordMedia)
                            }
                            override fun onPageFinished(view: WebView, url: String?) {
                                if (webView !== view || startPage || (url != null && url != view.url)) return
                                url?.let { address = it; session.recordLast(it) }
                                progress = 100
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                                NebulaMediaDetection.scanPage(view) { mediaUrl, info -> if (webView === view && !startPage) detectedMedia[mediaUrl] = info }
                                view.evaluateJavascript(
                                    "(function(){if(window.__nebulaFsOrientation)return;window.__nebulaFsOrientation=true;document.addEventListener('fullscreenchange',function(){if(document.fullscreenElement&&screen.orientation&&screen.orientation.lock){screen.orientation.lock('landscape').catch(function(){});}else if(screen.orientation&&screen.orientation.unlock){screen.orientation.unlock();}});})();",
                                    null
                                )
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    clearSource()
                                    browserError = "Seite konnte nicht geladen werden: ${error.description} (Code ${error.errorCode})"
                                    progress = 100
                                }
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                                if (request.isForMainFrame) {
                                    clearSource()
                                    browserError = "Serverantwort: HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase}"
                                }
                            }
                            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                                if (ignoreSslErrors) {
                                    handler.proceed()
                                    browserError = null
                                } else {
                                    handler.cancel()
                                    browserError = "Sichere Verbindung abgelehnt: Das SSL-Zertifikat der Seite ist ungültig. Du kannst die Prüfung im Browser-Menü deaktivieren."
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) consoleIssue = message.message().take(180)
                                return true
                            }
                            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                if (fullScreenView != null) { callback.onCustomViewHidden(); return }
                                clearSource()
                                val activity = context as? Activity
                                orientationBeforeFullscreen = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                fullScreenView = view
                                customViewCallback = callback
                                webView?.visibility = View.GONE
                                // The normal browser is hosted inside a Compose Dialog.
                                // Attach fullscreen media to that Dialog's actual root window,
                                // not the Activity window behind it.
                                val dialogDecor = browserContainer?.rootView as? ViewGroup
                                dialogDecor?.addView(
                                    view,
                                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                )
                                dialogDecor?.bringChildToFront(view)
                                dialogDecor?.systemUiVisibility =
                                    (View.SYSTEM_UI_FLAG_FULLSCREEN
                                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
                                fullScreen = true
                            }
                            override fun onHideCustomView() { exitFullScreen() }
                        }
                    }
                    webView = browser
                    addView(browser, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    browser.loadUrl(address.ifBlank { "about:blank" })
                }
            },
            update = { container -> browserContainer = container }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            clearSource()
            fullScreenView?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
            customViewCallback?.onCustomViewHidden()
            webView?.apply {
                stopLoading()
                clearHistory()
                clearCache(true)
                clearFormData()
                clearSslPreferences()
                loadUrl("about:blank")
                destroy()
            }
            webView = null
            browserContainer = null
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }
}
