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
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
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
    var address by remember { mutableStateOf("about:blank") }
    var homeSearch by remember { mutableStateOf("") }
    var startPage by remember { mutableStateOf(true) }
    val favorites = remember { mutableStateListOf<BrowserFavorite>().apply {
        val raw = context.getSharedPreferences("nebula_browser_favorites", android.content.Context.MODE_PRIVATE).getString("items", "[]")
        runCatching { JSONArray(raw).let { array -> for (i in 0 until minOf(array.length(), MAX_BROWSER_FAVORITES)) { val item = array.getJSONObject(i); add(BrowserFavorite(item.optString("title"), item.optString("url"))) } } }
    } }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var browserError by remember { mutableStateOf<String?>(null) }
    var consoleIssue by remember { mutableStateOf<String?>(null) }
    var fullScreen by remember { mutableStateOf(false) }
    var fullScreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var browserContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var orientationBeforeFullscreen by remember { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) }
    val detectedMedia = remember { mutableStateMapOf<String, NebulaMediaInfo>() }
    var showMediaDialog by remember { mutableStateOf(false) }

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
        startPage = false
        detectedMedia.clear()
        address = uri.toString()
        webView?.loadUrl(address)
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
            showMediaDialog -> showMediaDialog = false
            fullScreen -> exitFullScreen()
            webView?.canGoBack() == true -> webView?.goBack()
            !startPage -> { startPage = true; address = "about:blank"; detectedMedia.clear(); webView?.loadUrl("about:blank") }
            else -> onClose()
        }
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.browser_title), color = BrowserBlue, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (detectedMedia.isNotEmpty()) {
                    TextButton(onClick = { showMediaDialog = true }) { Text("⬇", color = MediaGreen, style = MaterialTheme.typography.headlineLarge) }
                }
                TextButton(onClick = {
                    val current = webView?.url
                    if (!current.isNullOrBlank() && current != "about:blank" && favorites.none { it.url == current }) {
                        if (favorites.size >= MAX_BROWSER_FAVORITES) {
                            browserError = "Du kannst maximal 10 Favoriten speichern. Entferne zuerst einen bestehenden Favoriten."
                        } else {
                            favorites.add(BrowserFavorite(webView?.title?.takeIf { it.isNotBlank() } ?: current, current))
                            saveFavorites()
                            browserError = null
                        }
                    }
                }) { Text(if (favorites.any { it.url == webView?.url }) "♥" else "♡", color = Color(0xFFFF5B8A), style = MaterialTheme.typography.headlineSmall) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_close), color = BrowserBlue) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                OutlinedTextField(value = address, onValueChange = { address = it }, modifier = Modifier.weight(1f).height(56.dp), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp),
                    label = { Text(stringResource(R.string.browser_address_hint), style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigate(address) }))
                Button(onClick = { navigate(address) }, modifier = Modifier.height(46.dp), contentPadding = PaddingValues(horizontal = 14.dp), colors = ButtonDefaults.buttonColors(containerColor = BrowserBlue, contentColor = BrowserBlack)) { Text(stringResource(R.string.browser_go), style = MaterialTheme.typography.labelLarge) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("‹", "›", "↻", "⌂").forEachIndexed { index, glyph ->
                    OutlinedButton(onClick = {
                        when(index) {
                            0 -> webView?.goBack()
                            1 -> webView?.goForward()
                            2 -> { browserError = null; webView?.reload() }
                            else -> { address = "about:blank"; startPage = true; browserError = null; detectedMedia.clear(); webView?.loadUrl("about:blank") }
                        }
                    }, enabled = when(index) { 0 -> canGoBack; 1 -> canGoForward; 2 -> webView != null; else -> true },
                        modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
                        Text(glyph, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("$progress%", color = BrowserMuted, style = MaterialTheme.typography.labelSmall)
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = BrowserBlue)
            browserError?.let { message -> Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            consoleIssue?.let { message ->
                Text(stringResource(R.string.browser_web_notice), color = BrowserMuted, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                if (message.contains("Mixed Content", ignoreCase = true) || message.contains("mixed content", ignoreCase = true)) {
                    TextButton(onClick = {
                        webView?.settings?.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        webView?.reload()
                        consoleIssue = "HTTP-Inhalte für diese Browser-Sitzung ausdrücklich freigegeben."
                    }) { Text(stringResource(R.string.browser_allow_http), color = Color(0xFFFFC266)) }
                }
            }
        }
        if (startPage && !fullScreen) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.browser_home), color = BrowserBlue, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = homeSearch,
                        onValueChange = { homeSearch = it },
                        modifier = Modifier.weight(1f).height(52.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        placeholder = { Text(stringResource(R.string.action_search), color = BrowserMuted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { navigate(homeSearch); homeSearch = "" })
                    )
                    Button(onClick = { navigate(homeSearch); homeSearch = "" },
                        enabled = homeSearch.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = BrowserBlue, contentColor = BrowserBlack)) {
                        Text(stringResource(R.string.browser_search_button))
                    }
                }
                Text(stringResource(R.string.browser_favorites), color = BrowserBlue, style = MaterialTheme.typography.titleMedium)
                if (favorites.isEmpty()) Text(stringResource(R.string.browser_favorites_empty), color = BrowserMuted)
                favorites.forEach { favorite ->
                    var askDelete by remember(favorite.url) { mutableStateOf(false) }
                    Surface(color = Color(0xFF101722), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { navigate(favorite.url) }) {
                                Text(favorite.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(favorite.url, color = BrowserMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            TextButton(onClick = { askDelete = true }) { Text(stringResource(R.string.browser_remove), color = Color(0xFFFF7B7B)) }
                        }
                    }
                    if (askDelete) AlertDialog(onDismissRequest = { askDelete = false }, title = { Text(stringResource(R.string.browser_delete_favorite)) }, text = { Text(favorite.title) }, confirmButton = { TextButton(onClick = { favorites.remove(favorite); saveFavorites(); askDelete = false }) { Text(stringResource(R.string.action_delete)) } }, dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.action_cancel)) } })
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
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
                                url?.let { address = it }
                                progress = 5
                                browserError = null
                                detectedMedia.clear()
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                            }
                            override fun onLoadResource(view: WebView, url: String?) {
                                url?.let(::recordMedia)
                            }
                            override fun onPageFinished(view: WebView, url: String?) {
                                url?.let { address = it; if (it == "about:blank" && address == "about:blank") startPage = true }
                                progress = 100
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                                NebulaMediaDetection.scanPage(view) { mediaUrl, info -> detectedMedia[mediaUrl] = info }
                                view.evaluateJavascript(
                                    "(function(){if(window.__nebulaFsOrientation)return;window.__nebulaFsOrientation=true;document.addEventListener('fullscreenchange',function(){if(document.fullscreenElement&&screen.orientation&&screen.orientation.lock){screen.orientation.lock('landscape').catch(function(){});}else if(screen.orientation&&screen.orientation.unlock){screen.orientation.unlock();}});})();",
                                    null
                                )
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    browserError = "Seite konnte nicht geladen werden: ${error.description} (Code ${error.errorCode})"
                                    progress = 100
                                }
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                                if (request.isForMainFrame) browserError = "Serverantwort: HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase}"
                            }
                            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                                handler.cancel()
                                browserError = "Sichere Verbindung abgelehnt: Das SSL-Zertifikat der Seite ist ungültig."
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
            fullScreenView?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
            customViewCallback?.onCustomViewHidden()
            webView?.stopLoading()
            webView?.destroy()
            webView = null
            browserContainer = null
        }
    }
}
