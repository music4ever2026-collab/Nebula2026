package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.Normalizer
import java.util.Locale

private object TvLogoAssets {
    private var cachedNames: Set<String>? = null

    @Synchronized
    fun resolve(context: android.content.Context, channel: TvChannel): String? {
        val names = cachedNames ?: context.assets.list("tvlogos")?.toSet().orEmpty().also { cachedNames = it }
        fun slug(raw: String): String = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        val ids = listOf(channel.tvgId, channel.tvgId.substringBefore('.'), channel.name)
            .filter { it.isNotBlank() }
        val candidates = linkedSetOf<String>()
        ids.forEach { raw ->
            val base = slug(raw)
            if (base.isNotBlank()) {
                candidates += "$base.png"
                candidates += "$base-hd.png"
                candidates += base.replace("-hd", "") + ".png"
            }
        }
        val match = candidates.firstOrNull { it in names } ?: return null
        return "file:///android_asset/tvlogos/$match"
    }
}

@Composable
fun TvChannelLogo(channel: TvChannel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val uri = remember(channel.name, channel.tvgId) { TvLogoAssets.resolve(context, channel) }
    if (uri != null) {
        AsyncImage(
            model = uri,
            contentDescription = channel.name,
            modifier = modifier.size(44.dp),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF101A26)),
            contentAlignment = Alignment.Center
        ) {
            Text("TV", color = Color(0xFF087BFF), fontSize = 12.sp)
        }
    }
}
