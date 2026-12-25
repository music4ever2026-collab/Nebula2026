package de.firetvstick2k2.nebulastream

import android.os.Build
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val PrivateBlack = Color(0xFF05070B)
private val PrivateBlue = Color(0xFF087BFF)
private val PrivateCard = Color(0xFF101722)

class PrivateSpaceActivity : ComponentActivity() {
    private var privateWebView: WebView? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var orientationBeforeFullscreen: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    private fun showVideoFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (fullscreenView != null) {
            callback.onCustomViewHidden()
            return
        }
        orientationBeforeFullscreen = requestedOrientation
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        fullscreenView = view
        fullscreenCallback = callback
        privateWebView?.visibility = View.GONE
        (window.decorView as? ViewGroup)?.addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    private fun hideVideoFullscreen() {
        val view = fullscreenView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        fullscreenView = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        requestedOrientation = orientationBeforeFullscreen
        privateWebView?.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // This activity runs in its own Android process, so WebView gets an isolated
        // profile that can be wiped without touching the normal browser's cookies.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix("nebula_private")
        }
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 7, 11)
        window.navigationBarColor = android.graphics.Color.rgb(5, 7, 11)
        setContent { PrivateSpaceContent() }
    }

    @Composable
    private fun PrivateSpaceContent() {
        val browserUnsupportedLink = stringResource(R.string.private_browser_error_unsupported_link)
        val pinSetupHint = stringResource(R.string.private_pin_setup_hint)
        val pinRequiredHint = stringResource(R.string.private_pin_required_hint)
        val pinTooShort = stringResource(R.string.private_pin_too_short)
        val pinMismatch = stringResource(R.string.private_pin_mismatch)
        val pinIncorrect = stringResource(R.string.private_pin_incorrect)
        val pinSaveOpen = stringResource(R.string.private_pin_save_open)
        val pinUnlock = stringResource(R.string.private_pin_unlock)
        var unlocked by remember { mutableStateOf(false) }
        var setupMode by remember { mutableStateOf(!pinFile().exists()) }
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var target by remember { mutableStateOf<String?>(null) }
        var address by remember { mutableStateOf("") }
        var progress by remember { mutableIntStateOf(0) }
        var canGoBack by remember { mutableStateOf(false) }
        var canGoForward by remember { mutableStateOf(false) }
        var browserError by remember { mutableStateOf<String?>(null) }
        var consoleIssue by remember { mutableStateOf<String?>(null) }
        val detectedMedia = remember { mutableStateMapOf<String, NebulaMediaInfo>() }
        var showMediaDialog by remember { mutableStateOf(false) }

        fun recordMedia(url: String) {
            NebulaMediaDetection.typeForUrl(url)?.let { detectedMedia.putIfAbsent(url, NebulaMediaInfo(it)) }
        }

        fun navigate(raw: String) {
            val value = raw.trim()
            if (value.isBlank()) return
            val candidate = if (value.contains("://")) value
                else if (value.contains('.') && !value.contains(' ')) "https://$value"
                else "https://www.google.com/search?q=" + Uri.encode(value)
            val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return
            if (uri.scheme != "http" && uri.scheme != "https") {
                browserError = browserUnsupportedLink
                return
            }
            browserError = null
            consoleIssue = null
            detectedMedia.clear()
            address = uri.toString()
            privateWebView?.loadUrl(address)
        }

        BackHandler(enabled = true) {
            if (fullscreenView != null) {
                hideVideoFullscreen()
            } else if (showMediaDialog) {
                showMediaDialog = false
            } else if (privateWebView?.canGoBack() == true) {
                privateWebView?.goBack()
            } else if (target != null) {
                target = null
                wipeSession()
            } else finishPrivateSpace()
        }

        MaterialTheme(colorScheme = darkColorScheme(primary = PrivateBlue, background = PrivateBlack, surface = PrivateCard)) {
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
                                    Text(entry.value.type, color = Color(0xFF35D07F), style = MaterialTheme.typography.labelLarge)
                                    Text(entry.value.detailLabel(), style = MaterialTheme.typography.bodySmall)
                                    Text(entry.key, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    if (entry.value.type != "Streaming-Quelle") {
                                        TextButton(onClick = { NebulaMediaDownload.enqueue(this@PrivateSpaceActivity, entry.key) }) { Text(stringResource(R.string.browser_download)) }
                                    } else {
                                        Text(stringResource(R.string.browser_download_unsupported), style = MaterialTheme.typography.labelSmall, color = Color.LightGray)
                                    }
                                }
                            }
                            if (detectedMedia.size > 12) Text(stringResource(R.string.browser_more_sources) + " ${detectedMedia.size - 12}")
                            Text(stringResource(R.string.browser_download_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = { TextButton(onClick = { showMediaDialog = false }) { Text(stringResource(R.string.action_close)) } }
                )
            }
            Surface(Modifier.fillMaxSize(), color = PrivateBlack) {
                when {
                    !unlocked -> Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Rocky Media Center", color = PrivateBlue, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.private_space_title), color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(if (setupMode) pinSetupHint else pinRequiredHint, color = Color.LightGray)
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(
                            value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(12); error = null },
                            label = { Text(stringResource(R.string.private_pin_prompt)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (setupMode) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = confirmPin, onValueChange = { confirmPin = it.filter(Char::isDigit).take(12); error = null },
                                label = { Text(stringResource(R.string.private_pin_repeat)) }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        error?.let { Text(it, color = Color(0xFFFF7777), modifier = Modifier.padding(top = 10.dp)) }
                        Spacer(Modifier.height(18.dp))
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                when {
                                    pin.length < 4 -> error = pinTooShort
                                    setupMode && pin != confirmPin -> error = pinMismatch
                                    setupMode -> {
                                        savePin(pin)
                                        setupMode = false
                                        unlocked = true
                                        pin = ""; confirmPin = ""
                                    }
                                    verifyPin(pin) -> { unlocked = true; pin = ""; error = null }
                                    else -> { error = pinIncorrect; pin = "" }
                                }
                            }
                        ) { Text(if (setupMode) pinSaveOpen else pinUnlock) }
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.private_pin_session_hint), color = Color.Gray, fontSize = 12.sp)
                    }
                    target != null -> Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { target = null; wipeSession() }) { Text(stringResource(R.string.menu_back), color = PrivateBlue) }
                            Text(stringResource(R.string.private_space_title), color = PrivateBlue, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            if (detectedMedia.isNotEmpty()) {
                                TextButton(onClick = { showMediaDialog = true }) {
                                    Text("⬇", color = Color(0xFF35D07F), style = MaterialTheme.typography.headlineLarge)
                                }
                            }
                            TextButton(onClick = { finishPrivateSpace() }) { Text(stringResource(R.string.action_close), color = PrivateBlue) }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = address, onValueChange = { address = it }, singleLine = true,
                                label = { Text(stringResource(R.string.browser_address_hint)) }, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { navigate(address) })
                            )
                            Spacer(Modifier.width(6.dp))
                            Button(onClick = { navigate(address) }) { Text(stringResource(R.string.browser_go)) }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            OutlinedButton(onClick = { privateWebView?.goBack() }, enabled = canGoBack) { Text("‹") }
                            OutlinedButton(onClick = { privateWebView?.goForward() }, enabled = canGoForward) { Text("›") }
                            OutlinedButton(onClick = { browserError = null; privateWebView?.reload() }, enabled = privateWebView != null) { Text("↻") }
                            OutlinedButton(onClick = {
                                address = ""
                                browserError = null
                                consoleIssue = null
                                detectedMedia.clear()
                                privateWebView?.loadUrl("about:blank")
                            }, enabled = privateWebView != null) { Text("⌂") }
                            Spacer(Modifier.weight(1f))
                            Text("$progress%", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                        }
                        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = PrivateBlue)
                        browserError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodySmall) }
                        consoleIssue?.let { Text(stringResource(R.string.browser_web_notice) + " $it", color = Color.LightGray, modifier = Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.labelSmall, maxLines = 2) }
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    privateWebView = this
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
                                                browserError = ctx.getString(R.string.private_browser_error_unsupported_link)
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
                                            url?.let { address = it }
                                            progress = 100
                                            canGoBack = view.canGoBack()
                                            canGoForward = view.canGoForward()
                                            NebulaMediaDetection.scanPage(view) { mediaUrl, info -> detectedMedia[mediaUrl] = info }
                                            // Let sites using the browser Fullscreen API request landscape orientation too.
                                            view.evaluateJavascript(
                                                "(function(){if(window.__nebulaFsOrientation)return;window.__nebulaFsOrientation=true;document.addEventListener('fullscreenchange',function(){if(document.fullscreenElement&&screen.orientation&&screen.orientation.lock){screen.orientation.lock('landscape').catch(function(){});}else if(screen.orientation&&screen.orientation.unlock){screen.orientation.unlock();}});})();",
                                                null
                                            )
                                        }
                                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                            if (request.isForMainFrame) {
                                                browserError = ctx.getString(R.string.private_browser_error_page_load, error.errorCode)
                                                progress = 100
                                            }
                                        }
                                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                                            if (request.isForMainFrame) browserError = ctx.getString(R.string.private_browser_error_server_response, errorResponse.statusCode, errorResponse.reasonPhrase)
                                        }
                                        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                                            handler.cancel()
                                            browserError = ctx.getString(R.string.private_browser_error_ssl)
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) consoleIssue = message.message().take(180)
                                            return true
                                        }
                                        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                            showVideoFullscreen(view, callback)
                                        }

                                        override fun onHideCustomView() {
                                            hideVideoFullscreen()
                                        }
                                    }
                                    loadUrl(target!!)
                                }
                            }
                        )
                    }
                    else -> Column(Modifier.fillMaxSize().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("Rocky Media Center", color = PrivateBlue, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                                Text(stringResource(R.string.private_space_title), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { finishPrivateSpace() }) { Text(stringResource(R.string.action_close), color = PrivateBlue) }
                        }
                        Text(stringResource(R.string.private_browser_title), color = Color.LightGray, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                        val sites = listOf(
                            "Chaturbate" to "https://chaturbate.com/",
                            "1820Club" to "https://1820club.com/check.php",
                            "WhereToPorn" to "https://wheretoporn.com/",
                            "Astrina" to "https://astrina.io/catalog/?cat=adult"
                        )
                        LazyVerticalGrid(columns = GridCells.Adaptive(140.dp), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(sites) { site ->
                                Surface(
                                    color = PrivateCard, shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth().height(112.dp).clickable {
                                        address = site.second
                                        target = site.second
                                    }
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.Center) {
                                        Text(stringResource(R.string.private_space_title), color = PrivateBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Text(site.first, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Text(stringResource(R.string.private_browser_session_notice), color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    private fun loadAddress(raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        val url = if (value.contains("://")) value else "https://$value"
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        privateWebView?.loadUrl(url)
    }

    private fun pinFile() = File(filesDir, "nebula_private_pin.dat")

    private fun savePin(value: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(value, salt)
        pinFile().writeBytes(salt + hash)
    }

    private fun verifyPin(value: String): Boolean {
        val bytes = runCatching { pinFile().readBytes() }.getOrNull() ?: return false
        if (bytes.size != 48) return false
        val salt = bytes.copyOfRange(0, 16)
        val expected = bytes.copyOfRange(16, 48)
        return MessageDigest.isEqual(expected, derive(value, salt))
    }

    private fun derive(value: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun wipeSession() {
        if (fullscreenView != null) hideVideoFullscreen()
        privateWebView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            clearCache(true)
            clearFormData()
            clearSslPreferences()
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        privateWebView = null
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    private fun finishPrivateSpace() {
        wipeSession()
        finish()
    }

    override fun onDestroy() {
        wipeSession()
        super.onDestroy()
    }
}
