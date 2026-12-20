package de.firetvstick2k2.nebulastream.vault

import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

private val VsBackground = Color(0xFF070B13)
private val VsPanel = Color(0xFF111B2A)
private val VsAccent = Color(0xFF8C9EFF)

private fun vsLog(context: android.content.Context, message: String) {
    NebulaDiagnosticLogger.writeAsync(context, "VS", message, "INFO")
}
private fun vsError(context: android.content.Context, message: String, error: Throwable? = null) {
    NebulaDiagnosticLogger.writeAsync(
        context, "VS", message + (error?.let { " | ${it.javaClass.simpleName}: ${it.message}" } ?: ""),
        "ERROR"
    )
}

private data class VsSource(val id: String, val searchUrl: String, val baseUrl: String)
private data class VsResult(val title: String, val thumb: String, val pageUrl: String, val source: String)
private data class VsSearchPage(
    val results: List<VsResult>,
    val pageUrls: Map<Int, String>,
    val previousPageUrl: String?,
    val nextPageUrl: String?
)
private data class VsPagination(
    val pageUrls: Map<Int, String>,
    val previousPageUrl: String?,
    val nextPageUrl: String?
)

private object VsSearchEngine {
    // Independent Android source adapters. The list can be extended without changing the UI.
    private val sources = listOf(
        VsSource("XNXX", "https://www.xnxx.com/search/{q}", "https://www.xnxx.com"),
        VsSource("Tube8", "https://www.tube8.com/searches.html/?q={q}", "https://www.tube8.com")
    )

    val sourceIds: List<String> get() = sources.map { it.id }

    suspend fun search(
        context: android.content.Context,
        query: String,
        sourceId: String,
        page: Int,
        requestedUrl: String? = null
    ): VsSearchPage = withContext(Dispatchers.IO) {
        val source = sources.firstOrNull { it.id == sourceId }
            ?: throw IllegalArgumentException("Unbekannte Suchquelle: $sourceId")
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val searchUrl = requestedUrl ?: source.searchUrl.replace("{q}", encoded)
        val requestedHost = runCatching { URL(searchUrl).host.lowercase() }.getOrDefault("")
        val allowedHost = runCatching { URL(source.baseUrl).host.lowercase() }.getOrDefault("")
        require(requestedHost == allowedHost || requestedHost.endsWith(".$allowedHost")) {
            "Ungültige Suchadresse für $sourceId."
        }
        vsLog(context, "SEARCH_START source=$sourceId page=$page queryLength=${query.trim().length}")
        val html = request(context, searchUrl, source.baseUrl + "/")
        val parsed = when (source.id) {
            "XNXX" -> parseXnxxSearchResults(context, source, html)
            "Tube8" -> parseTube8SearchResults(context, source, html)
            "YouPorn" -> parseYouPornSearchResults(source, html)
            else -> parseGenericSearchResults(source, html)
        }
        val navigation = parsePagination(source, html, searchUrl, page)
        val found = parsed.distinctBy { it.pageUrl }.take(35)
        vsLog(context, "SEARCH_FINISH source=$sourceId page=$page results=${found.size} hasNext=${navigation.nextPageUrl != null}")
        VsSearchPage(found, navigation.pageUrls, navigation.previousPageUrl, navigation.nextPageUrl)
    }

    private fun parsePagination(
        source: VsSource,
        html: String,
        currentUrl: String,
        currentPage: Int
    ): VsPagination {
        val pages = linkedMapOf<Int, String>()
        pages[currentPage] = currentUrl
        var previousUrl: String? = null
        var nextUrl: String? = null
        val nav = Regex("""(?is)<nav\b[^>]*(?:pagination|pager)[^>]*>.*?</nav>""")
            .find(html)?.value
        val region = nav ?: html
        val anchors = Regex("""(?is)<a\b[^>]*>.*?</a>""")
        for (match in anchors.findAll(region)) {
            val anchor = match.value
            val opening = anchor.substringBefore('>') + ">"
            val href = htmlAttribute(opening, "href")?.let(::decodeEntities)?.trim().orEmpty()
            if (href.isBlank() || href.startsWith("javascript:", true) || href == "#") continue
            val absolute = absoluteUrl(source.baseUrl, href)
            val host = runCatching { URL(absolute).host.lowercase() }.getOrDefault("")
            val allowedHost = runCatching { URL(source.baseUrl).host.lowercase() }.getOrDefault("")
            if (host.isBlank() || !(host == allowedHost || host.endsWith(".$allowedHost"))) continue

            val label = htmlAttribute(opening, "aria-label").orEmpty()
            val rel = htmlAttribute(opening, "rel").orEmpty()
            val classes = htmlAttribute(opening, "class").orEmpty()
            val text = anchor.substringAfter('>', "").substringBeforeLast("</a>", "")
                .replace(Regex("""(?is)<[^>]+>"""), "").trim()
            val pageNumber = htmlAttribute(opening, "data-page-number")?.toIntOrNull()
                ?: Regex("""(?i)page\s+(\d+)""").find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: text.toIntOrNull()
                ?: runCatching {
                    val parsedUrl = URL(absolute)
                    Regex("""(?:^|&)page=(\d+)""").find(parsedUrl.query.orEmpty())
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: parsedUrl.path.trimEnd('/').substringAfterLast('/').toIntOrNull()
                }.getOrNull()
            if (pageNumber != null && pageNumber in 1..10000) pages[pageNumber] = absolute

            val isNext = label.contains("next", true) || rel.contains("next", true) ||
                classes.contains("next", true) || text.equals("next", true) || text == "›" || text == "»"
            val isPrevious = label.contains("previous", true) || label.contains("prev", true) ||
                rel.contains("prev", true) || classes.contains("prev", true) ||
                text.equals("previous", true) || text.equals("prev", true) || text == "‹" || text == "«"
            if (isNext) nextUrl = absolute
            if (isPrevious) previousUrl = absolute
        }
        if (nextUrl == null) nextUrl = pages[currentPage + 1]
        if (previousUrl == null) previousUrl = pages[currentPage - 1]
        if (nextUrl != null && pages[currentPage + 1] == null) pages[currentPage + 1] = nextUrl
        if (previousUrl != null && pages[currentPage - 1] == null) pages[currentPage - 1] = previousUrl
        return VsPagination(pages, previousUrl, nextUrl)
    }

    private fun parseXnxxSearchResults(
        context: android.content.Context,
        source: VsSource,
        html: String
    ): List<VsResult> {
        val results = mutableListOf<VsResult>()
        val seen = hashSetOf<String>()
        val divTag = Regex("""(?is)</?div\b[^>]*>""")
        // XNXX serves legacy video_<id>/data-eid cards and modern
        // video-thumb-<id>/data-video cards inside .video-listing.mozaique.
        val cardStarts = Regex(
            """(?is)<div\b(?=[^>]*(?:\bid\s*=\s*["']video(?:-thumb)?[-_][^"']*["']|\bdata-eid\s*=|\bdata-video\s*=|class\s*=\s*["'][^"']*\bthumb\b))[^>]*>"""
        )
        val candidates = mutableListOf<Pair<String, String>>()
        for (start in cardStarts.findAll(html)) {
            var depth = 0
            var blockEnd = -1
            for (tag in divTag.findAll(html, start.range.first)) {
                if (tag.value.startsWith("</")) depth-- else depth++
                if (depth == 0) {
                    blockEnd = tag.range.last + 1
                    break
                }
            }
            if (blockEnd > start.range.first) {
                candidates += html.substring(start.range.first, blockEnd) to start.value
            }
        }

        fun addCandidate(block: String, openingTag: String = "") {
            val data = htmlAttribute(openingTag, "data-video")
                ?.let(::decodeEntities)
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
            val anchors = Regex("""(?is)<a\b[^>]*>.*?</a>""").findAll(block).map { it.value }.toList()
            val videoAnchor = anchors.firstOrNull { anchor ->
                val tag = anchor.substringBefore('>') + ">"
                val href = htmlAttribute(tag, "href").orEmpty()
                href.contains("/video-", true) || href.contains("/video/", true)
            } ?: anchors.firstOrNull { htmlAttribute(it.substringBefore('>') + ">", "href") != null }
            val anchorTag = videoAnchor?.substringBefore('>')?.plus(">") ?: ""
            // In the legacy XNXX layout the image link has no title; a separate
            // text link later in the same card carries the title attribute.
            val titleAnchorTag = anchors.asSequence()
                .map { it.substringBefore('>') + ">" }
                .firstOrNull { !htmlAttribute(it, "title").isNullOrBlank() }
                ?: anchorTag
            val imageTag = Regex("""(?is)<img\b[^>]*>""").find(block)?.value.orEmpty()

            val href = data?.optString("url")?.takeIf { it.isNotBlank() && it != "null" }
                ?: data?.optString("videoUrl")?.takeIf { it.isNotBlank() && it != "null" }
                ?: data?.optString("href")?.takeIf { it.isNotBlank() && it != "null" }
                ?: htmlAttribute(anchorTag, "href")
                ?: return
            val thumb = sequenceOf(
                data?.optString("thumb"), data?.optString("thumbnail"),
                data?.optString("thumbUrl"), data?.optString("image"),
                htmlAttribute(imageTag, "data-src"),
                htmlAttribute(imageTag, "data-lazy-src"),
                htmlAttribute(imageTag, "data-original"),
                htmlAttribute(imageTag, "src")
            ).filterNotNull().firstOrNull {
                it.isNotBlank() && it != "null" && !it.startsWith("data:", true)
            } ?: return
            val title = sequenceOf(
                data?.optString("title"),
                htmlAttribute(titleAnchorTag, "title"),
                htmlAttribute(anchorTag, "title"),
                htmlAttribute(imageTag, "alt"),
                htmlAttribute(titleAnchorTag, "aria-label"),
                htmlAttribute(anchorTag, "aria-label")
            ).filterNotNull().firstOrNull { it.isNotBlank() && it != "null" } ?: return

            val absolutePage = absoluteUrl(source.baseUrl, href)
            val absoluteThumb = absoluteUrl(source.baseUrl, thumb)
            val host = runCatching { URL(absolutePage).host.lowercase() }.getOrDefault("")
            if (!(host == "xnxx.com" || host.endsWith(".xnxx.com"))) return
            if (!absoluteThumb.startsWith("http") || title.isBlank()) return
            if (absoluteThumb.contains("logo", true) || absoluteThumb.contains("placeholder", true)) return
            if (seen.add(absolutePage)) results += VsResult(decodeEntities(title), absoluteThumb, absolutePage, source.id)
        }

        for ((block, openingTag) in candidates) {
            addCandidate(block, openingTag)
            if (results.size >= 100) break
        }

        // Fallback for shell variants where the thumbnail anchor is outside the card wrapper.
        if (results.size < 100) {
            val anchors = Regex("""(?is)<a\b([^>]*?)href=["']([^"']+)["']([^>]*)>(.{0,12000}?)</a>""")
            for (match in anchors.findAll(html)) {
                val href = match.groupValues[2]
                if (!href.contains("/video-", true) && !href.contains("/video/", true)) continue
                val body = match.groupValues[4]
                val imageTag = Regex("""(?is)<img\b[^>]*>""").find(body)?.value ?: continue
                val thumb = sequenceOf("data-src", "data-lazy-src", "data-original", "src")
                    .mapNotNull { htmlAttribute(imageTag, it) }
                    .firstOrNull { it.isNotBlank() && !it.startsWith("data:", true) } ?: continue
                val anchorTag = "<a " + match.groupValues[1] + " href=\"" + href + "\" " + match.groupValues[3] + ">"
                val title = htmlAttribute(anchorTag, "title") ?: htmlAttribute(imageTag, "alt") ?: continue
                val absolutePage = absoluteUrl(source.baseUrl, href)
                val absoluteThumb = absoluteUrl(source.baseUrl, thumb)
                val host = runCatching { URL(absolutePage).host.lowercase() }.getOrDefault("")
                if (!(host == "xnxx.com" || host.endsWith(".xnxx.com"))) continue
                if (!absoluteThumb.startsWith("http") || title.isBlank()) continue
                if (seen.add(absolutePage)) results += VsResult(decodeEntities(title), absoluteThumb, absolutePage, source.id)
                if (results.size >= 100) break
            }
        }

        vsLog(context, "XNXX_SEARCH_CARDS cards=" + results.size + " candidates=" + candidates.size)
        return results
    }

    private fun parseTube8SearchResults(
        context: android.content.Context,
        source: VsSource,
        html: String
    ): List<VsResult> {
        val results = mutableListOf<VsResult>()
        val seen = hashSetOf<String>()
        // Tube8 search pages use article[data-testid="video-box"] cards.
        // Titles may be omitted from the server-rendered card, so retain the
        // video ID as a usable fallback instead of discarding valid results.
        val cards = Regex(
            """(?is)<article\\b(?=[^>]*data-testid\\s*=\\s*["']video-box["'])[^>]*>.*?</article>"""
        )
        for (match in cards.findAll(html)) {
            val card = match.value
            val opening = card.substringBefore('>') + ">"
            val videoId = htmlAttribute(opening, "data-video-id").orEmpty()
            val anchor = Regex(
                """(?is)<a\\b(?=[^>]*data-testid\\s*=\\s*["']plw_video_thumbnail_link["'])[^>]*>"""
            ).find(card)?.value
                ?: Regex("""(?is)<a\\b[^>]*href=["']([^"']*/porn-video/[^"']+)["'][^>]*>""")
                    .find(card)?.value
                ?: continue
            val href = htmlAttribute(anchor, "href")?.let(::decodeEntities) ?: continue
            val image = Regex("""(?is)<img\\b[^>]*>""").find(card)?.value.orEmpty()
            val thumb = sequenceOf(
                htmlAttribute(image, "data-src"),
                htmlAttribute(image, "data-poster"),
                htmlAttribute(image, "data-lazy-src"),
                htmlAttribute(image, "data-original"),
                htmlAttribute(image, "src")
            ).filterNotNull().firstOrNull {
                it.isNotBlank() && !it.startsWith("data:", true) &&
                    !it.contains("placeholder", true)
            } ?: continue
            val title = sequenceOf(
                htmlAttribute(opening, "aria-label"),
                htmlAttribute(opening, "title"),
                htmlAttribute(anchor, "aria-label"),
                htmlAttribute(anchor, "title"),
                htmlAttribute(image, "alt"),
                htmlAttribute(image, "title")
            ).filterNotNull().firstOrNull { it.isNotBlank() }
                ?: videoId.takeIf { it.isNotBlank() }?.let { "Tube8-Video $it" }
                ?: "Tube8-Video"
            val pageUrl = absoluteUrl(source.baseUrl, href)
            val thumbUrl = absoluteUrl(source.baseUrl, thumb)
            val host = runCatching { URL(pageUrl).host.lowercase() }.getOrDefault("")
            if (!(host == "tube8.com" || host.endsWith(".tube8.com"))) continue
            if (!thumbUrl.startsWith("http") || !seen.add(pageUrl)) continue
            results += VsResult(decodeEntities(title), thumbUrl, pageUrl, source.id)
            if (results.size >= 100) break
        }
        vsLog(context, "TUBE8_SEARCH_CARDS cards=" + results.size)
        return results
    }

    private fun parseYouPornSearchResults(source: VsSource, html: String): List<VsResult> {
        val results = mutableListOf<VsResult>()
        val seen = hashSetOf<String>()
        // YouPorn search results are article cards; the image URL is lazy-loaded
        // and the title lives in a separate video-title-text anchor.
        val cards = Regex("""(?is)<article\b(?=[^>]*data-testid\s*=\s*["']video-box["'])[^>]*>(.{0,30000}?)</article>""")
        for (match in cards.findAll(html)) {
            val card = match.value
            val watchHref = Regex("""(?is)<a\b([^>]*?)href=["']([^"']*/watch/[^"']*)["']([^>]*)>""")
                .find(card)?.groupValues?.get(2) ?: continue
            val imageTag = Regex("""(?is)<img\b[^>]*>""").find(card)?.value ?: continue
            val thumb = sequenceOf(
                htmlAttribute(imageTag, "data-src"),
                htmlAttribute(imageTag, "data-poster"),
                htmlAttribute(imageTag, "data-original"),
                htmlAttribute(imageTag, "data-lazy-src"),
                htmlAttribute(imageTag, "src")
            ).filterNotNull().firstOrNull {
                it.isNotBlank() && !it.startsWith("data:", true) &&
                    !it.contains("placeholder", true) && !it.contains("blank", true)
            } ?: continue
            val titleAnchor = Regex("""(?is)<a\b[^>]*class=["'][^"']*video-title-text[^"']*["'][^>]*>(.{0,2000}?)</a>""")
                .find(card)?.groupValues?.get(1).orEmpty()
            val title = Regex("""(?is)<span\b[^>]*>(.*?)</span>""").find(titleAnchor)
                ?.groupValues?.get(1)?.replace(Regex("""(?is)<[^>]+>"""), "")?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: htmlAttribute(imageTag, "alt")
                ?: htmlAttribute(imageTag, "title")
                ?: continue
            val page = absoluteUrl(source.baseUrl, watchHref)
            val image = absoluteUrl(source.baseUrl, thumb)
            if (!page.startsWith("http") || !image.startsWith("http")) continue
            if (seen.add(page)) results += VsResult(decodeEntities(title), image, page, source.id)
            if (results.size >= 100) break
        }
        return results
    }

    private fun parseGenericSearchResults(source: VsSource, html: String): List<VsResult> {
        val results = mutableListOf<VsResult>()
        val seen = hashSetOf<String>()
        val anchors = Regex("""(?is)<a\b([^>]*?)href=["']([^"']+)["']([^>]*)>(.{0,9000}?)</a>""")
        for (match in anchors.findAll(html)) {
            val href = match.groupValues[2]
            val anchorAttrs = match.groupValues[1] + " " + match.groupValues[3]
            val body = match.groupValues[4]
            val imageAttrs = Regex("""(?is)<img\b([^>]+)>""").find(body)?.groupValues?.get(1).orEmpty()
            val allAttrs = "$anchorAttrs $imageAttrs"
            val thumb = Regex("""(?i)(?:data-lazy-src|data-src|data-original|data-srcset|srcset|poster|src)=["']([^"', ]+)""")
                .find(allAttrs)?.groupValues?.get(1) ?: continue
            val title = Regex("""(?i)(?:data-video-title|aria-label|title|alt)=["']([^"']+)""")
                .find(allAttrs)?.groupValues?.get(1)
                ?: Regex("""(?is)>([^<]{3,160})<""").find(body)?.groupValues?.get(1)?.trim()
                ?: continue
            val absolutePage = absoluteUrl(source.baseUrl, href)
            val absoluteThumb = absoluteUrl(source.baseUrl, thumb)
            val videoPath = absolutePage.contains("/video", true) ||
                absolutePage.contains("/watch", true) ||
                absolutePage.contains("/view", true) ||
                absolutePage.contains("/videos/", true)
            if (videoPath && absolutePage.startsWith("http") && absoluteThumb.startsWith("http") &&
                !absoluteThumb.contains("logo", true) && !absoluteThumb.contains("placeholder", true) &&
                title.isNotBlank() && seen.add(absolutePage)) {
                results += VsResult(decodeEntities(title), absoluteThumb, absolutePage, source.id)
            }
            if (results.size >= 100) break
        }
        return results
    }

    private fun htmlAttribute(tag: String, name: String): String? {
        val match = Regex("""(?is)\b${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
            .find(tag) ?: return null
        return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
    }

    suspend fun resolve(context: android.content.Context, result: VsResult): String = withContext(Dispatchers.IO) {
        val pageUrl = result.pageUrl
        val source = sources.firstOrNull { it.id == result.source }
            ?: throw IllegalStateException("Unbekannte Videoquelle: ${result.source}")
        val host = runCatching { URL(pageUrl).host }.getOrDefault("unknown")
        vsLog(context, "RESOLVE_START host=$host")
        if (pageUrl.matches(Regex("(?i)^https?://.+\\.(m3u8|mp4|mpd)(?:\\?.*)?$"))) {
            vsLog(context, "RESOLVE_DIRECT host=$host type=${pageUrl.substringBefore('?').substringAfterLast('.', "unknown")}")
            return@withContext pageUrl
        }
        val html = request(context, pageUrl, source.baseUrl + "/")
        vsLog(context, "RESOLVE_PAGE_OK host=$host htmlChars=${html.length}")
        if (result.source == "YouPorn" || result.source == "Tube8") {
            val normalized = html.replace("\\\"", "\"").replace("\\/", "/")
            vsLog(context, "${result.source.uppercase()}_PAGE_MARKERS playervars=${normalized.contains("playervars")} mediaDefinitions=${normalized.contains("mediaDefinitions")}")
        }
        if (result.source == "XNXX") {
            val playerCalls = Regex("""(?is)html5player\.(setVideoUrlHigh|setVideoUrlLow|setVideoHLS|setVideoTitle|setThumbUrl)\s*\(\s*(['"])(.*?)\2\s*\)""")
                .findAll(html)
                .associate { it.groupValues[1] to decodeJsString(it.groupValues[3]) }
            val hls = playerCalls["setVideoHLS"].orEmpty()
            val high = playerCalls["setVideoUrlHigh"].orEmpty()
            val low = playerCalls["setVideoUrlLow"].orEmpty()
            vsLog(context, "XNXX_PLAYER_DATA hls=${hls.isNotBlank()} high=${high.isNotBlank()} low=${low.isNotBlank()} scriptCalls=${playerCalls.size}")
            val candidates = listOf(hls, high, low)
                .filter { it.isNotBlank() }
                .map { absoluteUrl(pageUrl, it) }
                .filter { it.startsWith("https://") || it.startsWith("http://") }
            val stream = candidates.firstOrNull()
            if (stream != null) {
                val kind = when {
                    stream.substringBefore('?').endsWith(".m3u8", true) -> "hls"
                    stream.substringBefore('?').endsWith(".mp4", true) -> "mp4"
                    else -> "unknown"
                }
                vsLog(context, "XNXX_STREAM_SELECTED type=$kind")
                return@withContext stream
            }
            vsLog(context, "XNXX_PLAYER_DATA_MISSING htmlChars=${html.length}")
            throw IllegalStateException("XNXX-Playerdaten wurden auf der Videoseite nicht gefunden.")
        }
        if (result.source == "YouPorn" || result.source == "Tube8") {
            // Both providers expose per-video signed HLS and MP4 endpoints in mediaDefinitions.
            // Extract them from the current watch page; never persist signed URLs.
            val providerLabel = result.source
            // The player configuration can be embedded as an escaped JavaScript string.
            // Normalize only serialized quote and slash escapes before extracting JSON fields.
            val normalizedPlayerHtml = html
                .replace("\\\"", "\"")
                .replace("\\/", "/")
            val mediaBlock = Regex(
                """(?is)["']?mediaDefinitions?["']?\s*:\s*\[(.{0,40000}?)\]"""
            ).find(normalizedPlayerHtml)?.groupValues?.get(1)
                ?: throw IllegalStateException("$providerLabel-Playerdaten (mediaDefinitions) wurden nicht gefunden.")

            val definitions = Regex("""(?is)\{([^{}]{1,12000})\}""")
                .findAll(mediaBlock)
                .mapNotNull { match ->
                    val item = match.groupValues[1]
                    val format = Regex("""(?is)["']format["']\s*:\s*["']([^"']+)["']""")
                        .find(item)?.groupValues?.get(1)?.lowercase()
                    val rawUrl = Regex("""(?is)["']videoUrl["']\s*:\s*["']((?:\\.|[^"'])+)["']""")
                        .find(item)?.groupValues?.get(1)
                    val stream = rawUrl?.let(::decodeJsString)?.let { absoluteUrl(pageUrl, it) }
                    if (format != null && !stream.isNullOrBlank() &&
                        (format == "hls" || format == "mp4") &&
                        (stream.startsWith("https://") || stream.startsWith("http://"))) {
                        format to stream
                    } else null
                }.toList()

            val selected = definitions.firstOrNull { it.first == "hls" }
                ?: definitions.firstOrNull { it.first == "mp4" }
                ?: throw IllegalStateException("$providerLabel hat keine verwendbare HLS- oder MP4-Quelle geliefert.")
            vsLog(context, "${providerLabel.uppercase()}_PLAYER_DATA formats=${definitions.map { it.first }.distinct().joinToString(",")} selected=${selected.first}")
            return@withContext selected.second
        }
        val commonPatterns = listOf(
            "(?is)<source[^>]+src=[\\\"']([^\\\"']+)",
            "(?is)<video[^>]+src=[\\\"']([^\\\"']+)",
            "(?is)[\\\"'](?:file|hls|video_url|videoUrl|contentUrl|defaultQuality)[\\\"']\\s*:\\s*[\\\"']([^\\\"']+)",
            "(?is)<meta[^>]+property=[\\\"']og:video(?::url)?[\\\"'][^>]+content=[\\\"']([^\\\"']+)"
        )
        val sourcePatterns = when (result.source) {
            "Pornhub" -> listOf(
                "(?is)[\\\"']mediaDefinitions[\\\"']\\s*:\\s*(\\\\?\\\".*?\\\\?\\\")",
                "(?is)[\\\"']videoUrl[\\\"']\\s*:\\s*[\\\"'](https?:[^\\\"']+)",
                "(?is)[\\\"']quality[\\\"']\\s*:\\s*[\\\"'][^\\\"']+[\\\"']\\s*,\\s*[\\\"']url[\\\"']\\s*:\\s*[\\\"'](https?:[^\\\"']+)"
            )
            "YouPorn", "RedTube" -> listOf(
                "(?is)[\\\"'](?:videoUrl|contentUrl|mediaUrl|file|hls)[\\\"']\\s*:\\s*[\\\"'](https?:[^\\\"']+)",
                "(?is)[\\\"']sources[\\\"']\\s*:\\s*\\[.{0,12000}?[\\\"']src[\\\"']\\s*:\\s*[\\\"'](https?:[^\\\"']+)"
            )
            "XNXX" -> listOf(
                "(?is)[\\\"'](?:video_url|videoUrl|url|file)[\\\"']\\s*:\\s*[\\\"'](https?:[^\\\"']+)",
                "(?is)<video[^>]+(?:data-src|src)=[\\\"']([^\\\"']+)"
            )
            else -> emptyList()
        }
        val patterns = sourcePatterns + commonPatterns
        for (pattern in patterns) {
            val value = Regex(pattern).find(html)?.groupValues?.getOrNull(1) ?: continue
            val absolute = absoluteUrl(pageUrl, value)
            if (absolute.matches(Regex("(?i)^https?://.+\\.(m3u8|mp4|mpd)(?:\\?.*)?$"))) {
                vsLog(context, "RESOLVE_STREAM_FOUND host=$host type=${absolute.substringBefore('?').substringAfterLast('.', "unknown")}")
                return@withContext absolute
            }
        }
        vsLog(context, "RESOLVE_NO_STREAM host=$host htmlChars=${html.length}")
        throw IllegalStateException("Diese Quelle stellt keinen direkt erkennbaren Stream bereit.")
    }

    private fun request(context: android.content.Context, url: String, referer: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 9000
            connection.readTimeout = 12000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/121.0 Mobile Safari/537.36")
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.8")
            connection.setRequestProperty("Referer", referer ?: "https://www.google.com/")
            val status = connection.responseCode
            val host = runCatching { URL(url).host }.getOrDefault("unknown")
            vsLog(context, "HTTP_RESPONSE host=$host status=$status contentType=${connection.contentType ?: "unknown"}")
            if (status !in 200..299) throw IllegalStateException("HTTP $status")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (error: Throwable) {
            val host = runCatching { URL(url).host }.getOrDefault("unknown")
            vsError(context, "HTTP_REQUEST_FAIL host=$host", error)
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun decodeJsString(value: String): String = value
        .replace("\\/", "/")
        .replace("\\u0026", "&", ignoreCase = true)
        .replace("\\x26", "&", ignoreCase = true)
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")

    private fun absoluteUrl(base: String, value: String): String = runCatching { URL(URL(base), value).toString() }.getOrDefault("")
    private fun decodeEntities(value: String): String = value.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()
}

@Composable
internal fun VsVideoSearchDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<VsResult>>(emptyList()) }
    var selectedSource by remember { mutableStateOf(VsSearchEngine.sourceIds.first()) }
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(1) }
    var pageUrls by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var previousPageUrl by remember { mutableStateOf<String?>(null) }
    var nextPageUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Suchbegriff eingeben und suchen.") }
    var selected by remember { mutableStateOf<VsResult?>(null) }
    var streamUrl by remember { mutableStateOf<String?>(null) }
    var resolving by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }

    fun closePlayer() {
        player?.release()
        player = null
        selected = null
        streamUrl = null
        playerError = null
    }

    fun startSearch(page: Int, targetUrl: String? = null) {
        if (query.isBlank() || loading) return
        val requestedUrl = if (page == 1) null else {
            targetUrl ?: pageUrls[page] ?: if (page == currentPage + 1) nextPageUrl else null
        }
        if (page > 1 && requestedUrl.isNullOrBlank()) {
            message = "Diese Quelle stellt keine bestätigte Adresse für Seite $page bereit."
            return
        }
        currentPage = page.coerceAtLeast(1)
        loading = true
        results = emptyList()
        if (page == 1) {
            pageUrls = emptyMap()
            previousPageUrl = null
            nextPageUrl = null
        }
        message = "$selectedSource – Seite $currentPage wird geladen …"
        scope.launch {
            val found = runCatching {
                VsSearchEngine.search(context, query, selectedSource, currentPage, requestedUrl)
            }
            found.onSuccess { pageResult ->
                results = pageResult.results
                pageUrls = if (currentPage == 1) pageResult.pageUrls else pageUrls + pageResult.pageUrls
                previousPageUrl = pageResult.previousPageUrl
                nextPageUrl = pageResult.nextPageUrl
                message = if (pageResult.results.isEmpty()) {
                    "Keine Treffer auf Seite $currentPage."
                } else {
                    "${pageResult.results.size} Treffer – Seite $currentPage"
                }
            }.onFailure { error ->
                results = emptyList()
                message = "Suche fehlgeschlagen: ${error.message ?: "Unbekannter Fehler"}"
            }
            loading = false
        }
    }

    BackHandler(enabled = selected != null) { closePlayer() }
    Dialog(onDismissRequest = {
        // Android may dispatch Back to the Dialog window before the in-dialog BackHandler.
        // Treat dismissal as a stack pop: player -> results -> close VS.
        if (selected != null) closePlayer() else onDismiss()
    }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = VsBackground) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("VS", color = VsAccent, fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
                    Spacer(Modifier.width(10.dp))
                    Text("VIDEO SEARCH", color = Color.White, fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Schließen", color = VsAccent) }
                }
                if (selected == null) {
                    Box {
                        OutlinedButton(onClick = { sourceMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Suchseite: $selectedSource", color = Color.White)
                            Spacer(Modifier.weight(1f))
                            Text("⌄", color = VsAccent)
                        }
                        DropdownMenu(expanded = sourceMenuExpanded, onDismissRequest = { sourceMenuExpanded = false }) {
                            VsSearchEngine.sourceIds.forEach { sourceId ->
                                DropdownMenuItem(
                                    text = { Text(sourceId) },
                                    onClick = {
                                        selectedSource = sourceId
                                        sourceMenuExpanded = false
                                        if (query.isNotBlank()) startSearch(1)
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Videos suchen …") },
                        trailingIcon = {
                            IconButton(onClick = { startSearch(1) }) { Icon(Icons.Default.Search, contentDescription = "Suchen", tint = VsAccent) }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { startSearch(1) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = VsAccent, unfocusedBorderColor = Color(0xFF34445A)
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (loading) CircularProgressIndicator(Modifier.size(16.dp), color = VsAccent, strokeWidth = 2.dp)
                        Text(message, color = Color(0xFF9EADBC), fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(results) { result ->
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(VsPanel, RoundedCornerShape(8.dp))
                                    .clickable {
                                        selected = result
                                        vsLog(context, "RESULT_TAP source=${result.source} host=${runCatching { URL(result.pageUrl).host }.getOrDefault("unknown")}")
                                        resolving = true
                                        playerError = null
                                        scope.launch {
                                            val resolved = runCatching { VsSearchEngine.resolve(context, result) }
                                            resolving = false
                                            resolved.onSuccess { url ->
                                                vsLog(context, "RESOLVE_SUCCESS source=${result.source} host=${runCatching { URL(url).host }.getOrDefault("unknown")} type=${url.substringBefore('?').substringAfterLast('.', "unknown")}")
                                                streamUrl = url
                                                val requestHeaders = mapOf(
                                                    "Referer" to result.pageUrl,
                                                    "Origin" to "https://${runCatching { URL(result.pageUrl).host }.getOrDefault("")}",
                                                    "Accept" to "*/*"
                                                )
                                                val dataSourceFactory = DefaultHttpDataSource.Factory()
                                                    .setUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/121.0 Mobile Safari/537.36")
                                                    .setDefaultRequestProperties(requestHeaders)
                                                val mediaSourceFactory = DefaultMediaSourceFactory(context)
                                                    .setDataSourceFactory(dataSourceFactory)
                                                val exo = ExoPlayer.Builder(context)
                                                    .setMediaSourceFactory(mediaSourceFactory)
                                                    .build()
                                                player = exo
                                                val mediaItem = if ((result.source == "YouPorn" || result.source == "Tube8") && url.contains("/media/hls/")) {
                                                    MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build()
                                                } else MediaItem.fromUri(url)
                                                exo.setMediaItem(mediaItem)
                                                exo.addListener(object : Player.Listener {
                                                    override fun onPlayerError(error: PlaybackException) {
                                                        playerError = error.message ?: "Stream konnte nicht abgespielt werden."
                                                        vsError(context, "PLAYER_ERROR code=${error.errorCode} name=${error.errorCodeName}", error)
                                                    }
                                                    override fun onPlaybackStateChanged(playbackState: Int) {
                                                        vsLog(context, "PLAYER_STATE state=$playbackState playWhenReady=${exo.playWhenReady}")
                                                    }
                                                })
                                                exo.prepare()
                                                exo.playWhenReady = true
                                            }.onFailure {
                                                vsError(context, "RESOLVE_FAILED source=${result.source}", it)
                                                playerError = it.message ?: "Stream konnte nicht aufgelöst werden."
                                            }
                                        }
                                    }
                            ) {
                                AsyncImage(
                                    model = result.thumb,
                                    contentDescription = result.title,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                        .background(VsBackground, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                )
                                Text(
                                    result.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val previous = pageUrls[currentPage - 1] ?: previousPageUrl
                        TextButton(
                            onClick = { previous?.let { startSearch(currentPage - 1, it) } },
                            enabled = currentPage > 1 && previous != null && !loading
                        ) {
                            Text("‹", color = VsAccent, fontSize = 18.sp)
                        }
                        val visiblePages = pageUrls.keys
                            .filter { it in (currentPage - 2).coerceAtLeast(1)..(currentPage + 3) }
                            .sorted()
                        visiblePages.forEach { page ->
                            TextButton(
                                onClick = { pageUrls[page]?.let { startSearch(page, it) } },
                                enabled = page != currentPage && !loading
                            ) {
                                Text(
                                    page.toString(),
                                    color = if (page == currentPage) Color.White else VsAccent,
                                    fontWeight = if (page == currentPage) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
                                )
                            }
                        }
                        val next = pageUrls[currentPage + 1] ?: nextPageUrl
                        TextButton(
                            onClick = { next?.let { startSearch(currentPage + 1, it) } },
                            enabled = next != null && !loading
                        ) {
                            Text("›", color = VsAccent, fontSize = 18.sp)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { closePlayer() }) { Text("‹ Zurück", color = VsAccent) }
                        Spacer(Modifier.weight(1f))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(selected?.title.orEmpty(), color = Color.White, maxLines = 1)
                            Text("Quelle: ${selected?.source ?: "Unbekannt"}", color = VsAccent, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    if (resolving) {
                        Spacer(Modifier.height(24.dp))
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = VsAccent)
                        Text("Stream wird vorbereitet …", color = Color(0xFF9EADBC), modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else if (player != null) {
                        AndroidView(
                            factory = { viewContext ->
                                PlayerView(viewContext).apply {
                                    useController = true
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    this.player = player
                                }
                            },
                            update = { it.player = player },
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                        playerError?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(8.dp)) }
                    } else {
                        Text(playerError ?: "Stream nicht verfügbar.", color = Color(0xFFFF8A80), modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }
}
