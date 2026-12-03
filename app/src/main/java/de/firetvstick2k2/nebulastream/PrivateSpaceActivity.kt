package de.firetvstick2k2.nebulastream

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
        var unlocked by remember { mutableStateOf(false) }
        var setupMode by remember { mutableStateOf(!pinFile().exists()) }
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var target by remember { mutableStateOf<String?>(null) }
        var address by remember { mutableStateOf("") }\n        val detectedMedia = remember { mutableStateMapOf<String, String>() }\n        var showMediaDialog by remember { mutableStateOf(false) }\n\n        fun recordMedia(url: String) {\n            NebulaMediaDetection.typeForUrl(url)?.let { detectedMedia[url] = it }\n        }

        BackHandler(enabled = true) {
    ackage de.firetvstick2k2.nebulastream

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
        var unlocked by remember { mutableStateOf(false) }
        var setupMode by remember { mutableStateOf(!pinFile().exists()) }
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var target by remember { mutableStateOf<String?>(null) }
        var address by remember { mutableStateOf("") }\n        val detectedMedia = remember { mutableStateMapOf<String, String>() }\n        var showMediaDialog by remember { mutableStateOf(false) }\n\n        fun recordMedia(url: String) {\n            NebulaMediaDetection.typeForUrl(url)?.let { detectedMedia[url] = it }\n        }

        BackHandler(enabled = true) {
            if (showMediaDialog) {
                showMediaDialog = false
            } else if (target != null) {
                target = null
                wipeSession()
            } else finishPrivateSpace()
        }

        if (showMediaDialog) {\n            AlertDialog(\n                onDismissRequest = { showMediaDialog = false },\n                title = { Text("Medien erkannt") },\n                text = {\n                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                        Text("NEBULA hat folgende öffentlich erkennbare Medienquellen gefunden:")\n                        detectedMedia.entries.take(12).forEach { entry ->\n                            Column {\n                                Text(entry.value, color = Color(0xFF35D07F), style = MaterialTheme.typography.labelLarge)\n                                Text(entry.key, style = MaterialTheme.typography.bodySmall, maxLines = 2)\n                            }\n                        }\n                        if (detectedMedia.size > 12) Text("Weitere Quellen: ${detectedMedia.size - 12}")\n                        Text("Nur Erkennung – es wird nichts heruntergeladen.", style = MaterialTheme.typography.bodySmall)\n                    }\n                },\n                confirmButton = { TextButton(onClick = { showMediaDialog = false }) { Text("Schließen") } }\n            )\n        }\n\n        MaterialTheme(colorScheme = darkColorScheme(primary = PrivateBlue, background = PrivateBlack, surface = PrivateCard)) {
                    if (showMediaDialog) {
                showMediaDialog = false
            } else if (target != null) {
                target = null
                wipeSession()
            } else finishPrivateSpace()
        }

        if (showMediaDialog) {\n            AlertDialog(\n                onDismissRequest = { showMediaDialog = false },\n                title = { Text("Medien erkannt") },\n                text = {\n                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {\n                        Text("NEBULA hat folgende öffentlich erkennbare Medienquellen gefunden:")\n                        detectedMedia.entries.take(12).forEach { entry ->\n                            Column {\n                                Text(entry.value, color = Color(0xFF35D07F), style = MaterialTheme.typography.labelLarge)\n                                Text(entry.key, style = MaterialTheme.typography.bodySmall, maxLines = 2)\n                            }\n                        }\n                        if (detectedMedia.size > 12) Text("Weitere Quellen: ${detectedMedia.size - 12}")\n                        Text("Nur Erkennung – es wird nichts heruntergeladen.", style = MaterialTheme.typography.bodySmall)\n                    }\n                },\n                confirmButton = { TextButton(onClick = { showMediaDialog = false }) { Text("Schließen") } }\n            )\n        }\n\n        MaterialTheme(colorScheme = darkColorScheme(primary = PrivateBlue, background = PrivateBlack, surface = PrivateCard)) {
            Surface(Modifier.fillMaxSize(), color = PrivateBlack) {
                when {
                    !unlocked -> Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("NEBULA", color = PrivateBlue, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("PRIVATE SPACE", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(if (setupMode) "Lege deinen persönlichen PIN fest" else "Privater Bereich – PIN erforderlich", color = Color.LightGray)
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(
                            value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(12); error = null },
                            label = { Text("PIN (4–12 Ziffern)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (setupMode) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = confirmPin, onValueChange = { confirmPin = it.filter(Char::isDigit).take(12); error = null },
                                label = { Text("PIN wiederholen") }, singleLine = true,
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
                                    pin.length < 4 -> error = "Bitte mindestens 4 Ziffern eingeben."
                                    setupMode && pin != confirmPin -> error = "Die PINs stimmen nicht überein."
                                    setupMode -> {
                                        savePin(pin)
                                        setupMode = false
                                        unlocked = true
                                        pin = ""; confirmPin = ""
                                    }
                                    verifyPin(pin) -> { unlocked = true; pin = ""; error = null }
                                    else -> { error = "PIN ist nicht korrekt."; pin = "" }
                                }
                            }
                        ) { Text(if (setupMode) "PIN speichern und öffnen" else "Entsperren") }
                        Spacer(Modifier.height(14.dp))
                        Text("Der PIN bleibt gespeichert. Sitzungsdaten werden beim Schließen gelöscht.", color = Color.Gray, fontSize = 12.sp)
                    }
                    target != null -> Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { target = null; wipeSession() }) { Text("Zurück", color = PrivateBlue) }
                            Text("PRIVATE SPACE", color = PrivateBlue, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { finishPrivateSpace() }) { Text("Schließen", color = PrivateBlue) }
                        }
                        OutlinedTextField(
                            value = address, onValueChange = { address = it }, singleLine = true,
                            label = { Text("Webadresse") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.End) {
                            Button(onClick = { loadAddress(address) }) { Text("Los") }
                        }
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
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.mediaPlaybackRequiresUserGesture = true
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    webViewClient = WebViewClient()
                                    webChromeClient = WebChromeClient()
                                    loadUrl(target!!)
                                }
                            }
                        )
                    }
                    else -> Column(Modifier.fillMaxSize().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("NEBULA", color = PrivateBlue, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                                Text("PRIVATE SPACE", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { finishPrivateSpace() }) { Text("Schließen", color = PrivateBlue) }
                        }
                        Text("Dein privater Browserbereich", color = Color.LightGray, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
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
                                        Text("PRIVATE", color = PrivateBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Text(site.first, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Text("Beim Schließen werden Cookies, Cache, Verlauf und Webspeicher dieser privaten Sitzung gelöscht.", color = Color.Gray, fontSize = 12.sp)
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
            Surface(Modifier.fillMaxSize(), color = PrivateBlack) {
                when {
                    !unlocked -> Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("NEBULA", color = PrivateBlue, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("PRIVATE SPACE", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(if (setupMode) "Lege deinen persönlichen PIN fest" else "Privater Bereich – PIN erforderlich", color = Color.LightGray)
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(
                            value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(12); error = null },
                            label = { Text("PIN (4–12 Ziffern)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (setupMode) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = confirmPin, onValueChange = { confirmPin = it.filter(Char::isDigit).take(12); error = null },
                                label = { Text("PIN wiederholen") }, singleLine = true,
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
                                    pin.length < 4 -> error = "Bitte mindestens 4 Ziffern eingeben."
                                    setupMode && pin != confirmPin -> error = "Die PINs stimmen nicht überein."
                                    setupMode -> {
                                        savePin(pin)
                                        setupMode = false
                                        unlocked = true
                                        pin = ""; confirmPin = ""
                                    }
                                    verifyPin(pin) -> { unlocked = true; pin = ""; error = null }
                                    else -> { error = "PIN ist nicht korrekt."; pin = "" }
                                }
                            }
                        ) { Text(if (setupMode) "PIN speichern und öffnen" else "Entsperren") }
                        Spacer(Modifier.height(14.dp))
                        Text("Der PIN bleibt gespeichert. Sitzungsdaten werden beim Schließen gelöscht.", color = Color.Gray, fontSize = 12.sp)
                    }
                    target != null -> Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { target = null; wipeSession() }) { Text("Zurück", color = PrivateBlue) }
                            Text("PRIVATE SPACE", color = PrivateBlue, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { finishPrivateSpace() }) { Text("Schließen", color = PrivateBlue) }
                        }
                        OutlinedTextField(
                            value = address, onValueChange = { address = it }, singleLine = true,
                            label = { Text("Webadresse") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.End) {
                            Button(onClick = { loadAddress(address) }) { Text("Los") }
                        }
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
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.mediaPlaybackRequiresUserGesture = true
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    webViewClient = WebViewClient()
                                    webChromeClient = WebChromeClient()
                                    loadUrl(target!!)
                                }
                            }
                        )
                    }
                    else -> Column(Modifier.fillMaxSize().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("NEBULA", color = PrivateBlue, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                                Text("PRIVATE SPACE", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { finishPrivateSpace() }) { Text("Schließen", color = PrivateBlue) }
                        }
                        Text("Dein privater Browserbereich", color = Color.LightGray, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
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
                                        Text("PRIVATE", color = PrivateBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Text(site.first, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Text("Beim Schließen werden Cookies, Cache, Verlauf und Webspeicher dieser privaten Sitzung gelöscht.", color = Color.Gray, fontSize = 12.sp)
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
