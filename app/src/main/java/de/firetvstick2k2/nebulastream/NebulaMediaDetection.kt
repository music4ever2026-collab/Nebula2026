package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.content.Context
import android.app.DownloadManager
import android.os.Environment
import android.widget.Toast
import android.webkit.CookieManager
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONTokener

internal data class NebulaMediaInfo(
    val type: String,
    val width: Int? = null,
    val height: Int? = null,
    val durationSeconds: Double? = null
) {
    fun resolutionLabel(): String? {
        val h = height?.takeIf { it > 0 } ?: return null
        return "${h}p"
    }

    fun durationLabel(): String? {
        val seconds = durationSeconds?.takeIf { it.isFinite() && it > 0 }?.toLong() ?: return null
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val remainder = seconds % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remainder)
            else "%d:%02d".format(minutes, remainder)
    }

    fun detailLabel(): String = listOfNotNull(resolutionLabel(), durationLabel()).joinToString(" · ")
        .ifBlank { "Metadaten nicht verfügbar" }
}

internal object NebulaMediaDetection {
    fun typeForUrl(rawUrl: String): String? {
        val path = runCatching { Uri.parse(rawUrl).path.orEmpty() }.getOrDefault(rawUrl).lowercase()
        return when {
            listOf(".m3u8", ".mpd").any { path.endsWith(it) } -> "Streaming-Quelle"
            listOf(".mp4", ".m4v", ".webm", ".mov", ".ogv").any { path.endsWith(it) } -> "Video"
            listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".flac").any { path.endsWith(it) } -> "Audio"
            else -> null
        }
    }

    /**
     * Reads only metadata already exposed by page media elements. It does not fetch media,
     * inspect protected streams, or bypass site controls.
     */
    fun scanPage(view: WebView, onFound: (String, NebulaMediaInfo) -> Unit) {
        val script = """
            (function() {
              var out = [];
              document.querySelectorAll('video,audio,source').forEach(function(e) {
                var media = e;
                if (e.tagName === 'SOURCE') media = e.parentElement || e;
                var u = media.currentSrc || media.src || e.src || e.getAttribute('src');
                if (!u) return;
                var tag = (media.tagName || '').toLowerCase();
                var w = tag === 'video' ? (media.videoWidth || 0) : 0;
                var h = tag === 'video' ? (media.videoHeight || 0) : 0;
                var d = Number.isFinite(media.duration) ? media.duration : 0;
                out.push({url:u, width:w, height:h, duration:d});
              });
              return JSON.stringify(out);
            })();
        """.trimIndent()
        view.evaluateJavascript(script) { result ->
            runCatching {
                val encoded = JSONTokener(result ?: "null").nextValue() as? String ?: return@runCatching
                val urls = JSONArray(encoded)
                for (i in 0 until urls.length()) {
                    val item = urls.optJSONObject(i) ?: continue
                    val url = item.optString("url")
                    val type = typeForUrl(url) ?: continue
                    onFound(url, NebulaMediaInfo(
                        type = type,
                        width = item.optInt("width").takeIf { it > 0 },
                        height = item.optInt("height").takeIf { it > 0 },
                        durationSeconds = item.optDouble("duration").takeIf { it.isFinite() && it > 0 }
                    ))
                }
            }
        }
    }
}


internal object NebulaMediaDownload {
    fun enqueue(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (uri.scheme != "https" && uri.scheme != "http") return false
        val mediaType = NebulaMediaDetection.typeForUrl(url) ?: return false
        if (mediaType == "Streaming-Quelle") {
            Toast.makeText(context, "HLS/DASH-Streams können derzeit nicht als einzelne Datei gespeichert werden.", Toast.LENGTH_LONG).show()
            return false
        }
        return runCatching {
            val name = (uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "nebula_media").replace(Regex("[^A-Za-z0-9._-]"), "_")
            val request = DownloadManager.Request(uri)
                .setTitle(name)
                .setDescription("NEBULA – Mediendatei")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "NEBULA/$name")
            val userAgent = System.getProperty("http.agent")
            if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
            CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(context, "Download gestartet – Ziel: Downloads/NEBULA", Toast.LENGTH_LONG).show()
            true
        }.getOrElse {
            Toast.makeText(context, "Download konnte nicht gestartet werden: ${it.message ?: "unbekannter Fehler"}", Toast.LENGTH_LONG).show()
            false
        }
    }
}
