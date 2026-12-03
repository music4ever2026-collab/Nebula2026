package de.firetvstick2k2.nebulastream

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val BrowserBlack = Color(0xFF000000)
private val BrowserBlue = Color(0xFF00A8FF)
private val BrowserMuted = Color(0xFF9AA9B8)

@Composable
fun NebulaBrowserScreen(onClose: () -> Unit) {
    var address by remember { mutableStateOf("https://") }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    fun navigate(raw: String) {
        val value = raw.trim()
        if (value.isBlank()) return
        val candidate = if (value.contains("://")) value else if (value.contains('.') && !value.contains(' ')) "https://$value" else "https://www.google.com/search?q=" + Uri.encode(value)
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return
        if (uri.scheme != "http" && uri.scheme != "https") return
        address = uri.toString()
        webView?.loadUrl(address)
    }

    BackHandler(enabled = true) { if (webView?.canGoBack() == true) webView?.goBack() else onClose() }

    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("NEBULA  •  BROWSER", color = BrowserBlue, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Schließen", color = BrowserBlue) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            OutlinedTextField(value = address, onValueChange = { address = it }, modifier = Modifier.weight(1f), singleLine = true,
                label = { Text("Webadresse oder Suche") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigate(address) }))
            Button(onClick = { navigate(address) }, colors = ButtonDefaults.buttonColors(containerColor = BrowserBlue, contentColor = BrowserBlack)) { Text("Los") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { webView?.goBack() }, enabled = canGoBack) { Text("‹") }
            OutlinedButton(onClick = { webView?.goForward() }, enabled = canGoForward) { Text("›") }
            OutlinedButton(onClick = { webView?.reload() }, enabled = webView != null) { Text("↻") }
            OutlinedButton(onClick = { address = "https://"; webView?.loadUrl("about:blank") }) { Text("⌂") }
            Spacer(Modifier.weight(1f))
            Text("$progress%", color = BrowserMuted, style = MaterialTheme.typography.labelSmall)
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = BrowserBlue)
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val scheme = request.url.scheme?.lowercase()
                        return scheme != "http" && scheme != "https"
                    }
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        url?.let { address = it }; progress = 5
                        canGoBack = view.canGoBack(); canGoForward = view.canGoForward()
                    }
                    override fun onPageFinished(view: WebView, url: String?) {
                        url?.let { address = it }; progress = 100
                        canGoBack = view.canGoBack(); canGoForward = view.canGoForward()
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                }
                webView = this
                loadUrl("about:blank")
            }
        }, update = { webView = it })
    }
    DisposableEffect(Unit) {
        onDispose { webView?.stopLoading(); webView?.destroy(); webView = null }
    }
}
