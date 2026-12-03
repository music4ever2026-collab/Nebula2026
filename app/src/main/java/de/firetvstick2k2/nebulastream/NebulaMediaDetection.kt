package de.firetvstick2k2.nebulastream

import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONTokener

/**
 * Passive detection of media URLs exposed by the page/WebView.
 * This does not fetch, extract, or bypass protected media.
 */
internal object NebulaMediaDetection {
    fun typeForUrl(rawUrl: String): String? {
        val path = runCatching { android.net.Uri.parse(rawUrl).path.orEmpty() }.getOrDefault(rawUrl)
            .lowercase()
        return when {
            listOf(".m3u8", ".mpd").any { path.endsWith(it) } -> "Streaming-Quelle"
            listOf(".mp4", ".m4v", ".webm", ".mov", ".ogv").any { path.endsWith(it) } -> "Video"
            listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".flac").any { path.endsWith(it) } -> "Audio"
            else -> null
        }
    }

    fun scanPage(view: WebView, onFound: (String, String) -> Unit) {
        val script = """
            (function() {
              var out = [];
              document.querySelectorAll('video,audio,source').forEach(function(e) {
                var u = e.currentSrc || e.src || e.getAttribute('src');
                if (u) out.push(u);
              });
              return JSON.stringify(Array.from(new Set(out)));
            })();
        """.trimIndent()
        view.evaluateJavascript(script) { result ->
            runCatching {
                val encoded = JSONTokener(result ?: "null").nextValue() as? String ?: return@runCatching
                val urls = JSONArray(encoded)
                for (i in 0 until urls.length()) {
                    val url = urls.optString(i)
                    val type = typeForUrl(url) ?: continue
                    onFound(url, type)
                }
            }
        }
    }
}
