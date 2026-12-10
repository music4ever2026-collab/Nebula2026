package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.Normalizer
import java.util.Locale

internal object TvLogoAssets {
    private const val PREFS = "nebula_tv_logos"
    private val revisionState = mutableIntStateOf(0)
    val revision: Int get() = revisionState.intValue

    private fun slug(raw: String): String = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace("&", " and ")
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')

    private fun idKey(channel: TvChannel): String = "id:" + slug(channel.tvgId)
    private fun nameKey(channel: TvChannel): String = "name:" + slug(channel.name)

    fun available(context: android.content.Context): List<String> = context.assets.list("tvlogos")
        ?.filter { it.substringAfterLast('.', "").lowercase(Locale.ROOT) in setOf("png", "jpg", "jpeg", "webp") }
        ?.sortedBy { it.lowercase(Locale.ROOT) }.orEmpty()

    fun manualFor(context: android.content.Context, channel: TvChannel): String? {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        return prefs.getString(idKey(channel), null) ?: prefs.getString(nameKey(channel), null)
    }

    fun assignManual(context: android.content.Context, channel: TvChannel, filename: String) {
        if (filename !in available(context)) return
        val edit = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit()
        if (channel.tvgId.isNotBlank()) edit.putString(idKey(channel), filename)
        if (channel.name.isNotBlank()) edit.putString(nameKey(channel), filename)
        edit.apply()
        revisionState.intValue++
    }

    fun clearManual(context: android.content.Context, channel: TvChannel) {
        val edit = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit()
        if (channel.tvgId.isNotBlank()) edit.remove(idKey(channel))
        if (channel.name.isNotBlank()) edit.remove(nameKey(channel))
        edit.apply()
        revisionState.intValue++
    }
    private var cachedNames: Set<String>? = null

    @Synchronized
    fun resolve(context: android.content.Context, channel: TvChannel): String? {
        val names = cachedNames ?: available(context).toSet().also { cachedNames = it }
        val manual = manualFor(context, channel)
        if (manual != null) {
            val actual = names.firstOrNull { it.equals(manual, ignoreCase = true) }
            if (actual != null) return "file:///android_asset/tvlogos/" + actual
        }
        fun variants(raw: String): List<String> {
            val cleaned = raw.trim()
                .replace(Regex("(?i)^\\s*(de\\s*[-:]\\s*|de\\s+)"), "")
                .replace(Regex("(?i)^\\s*(de|germany)[._-]+"), "")
                .trim()
            val base = slug(cleaned)
            if (base.isBlank()) return emptyList()
            val withoutHd = base.replace(Regex("(?i)(-hd)+$"), "")
            val aliases = listOf(
                withoutHd,
                withoutHd.replace("prosieben", "pro7").replace("pro-sieben", "pro7"),
                withoutHd.replace("pro-7", "pro7"),
                withoutHd.replace("sat-1", "sat.1"),
                withoutHd.replace("rtl-2", "rtl2"),
                withoutHd.replace("tagesschau-24", "tagesschau24"),
                withoutHd.replace("zdf-info", "zdfinfo"),
                withoutHd.replace("zdf-neo", "zdfneo")
            )
            return (listOf(base, withoutHd) + aliases).distinct()
        }
        val logoHint = channel.logo.substringAfterLast('/').substringBefore('?').substringBefore('#')
            .substringBeforeLast('.', missingDelimiterValue = channel.logo.substringAfterLast('/'))
        val directLogo = names.firstOrNull { it.equals(logoHint, ignoreCase = true) }
        if (directLogo != null) return "file:///android_asset/tvlogos/" + directLogo
        val ids = listOf(channel.tvgId, channel.tvgId.substringBefore('.'), channel.name, logoHint)
            .filter { it.isNotBlank() }
        val candidates = linkedSetOf<String>()
        ids.flatMap(::variants).forEach { base ->
            listOf(base, base + "-hd").forEach { stem ->
                listOf("png", "webp", "jpg", "jpeg").forEach { ext -> candidates += stem + "." + ext }
            }
        }
        val match = candidates.asSequence()
            .mapNotNull { candidate -> names.firstOrNull { it.equals(candidate, ignoreCase = true) } }
            .firstOrNull() ?: return null
        return "file:///android_asset/tvlogos/$match"
    }
}

@Composable
fun TvChannelLogo(channel: TvChannel, modifier: Modifier = Modifier, size: Dp = 44.dp, onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val revision = TvLogoAssets.revision
    val uri = remember(channel.name, channel.tvgId, revision) { TvLogoAssets.resolve(context, channel) }
    val logoModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    if (uri != null) {
        AsyncImage(
            model = uri,
            contentDescription = channel.name,
            modifier = logoModifier.size(size),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = logoModifier.size(size).clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF101A26)),
            contentAlignment = Alignment.Center
        ) {
            Text("TV", color = Color(0xFF087BFF), fontSize = 12.sp)
        }
    }
}
