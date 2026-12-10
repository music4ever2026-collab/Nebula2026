package de.firetvstick2k2.nebulastream

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/**
 * Read-only inventory of codecs exposed by Android's MediaCodec framework.
 * This reports device capabilities; it does not guarantee every profile/level
 * can decode every file or stream in real-world conditions.
 */
data class NebulaCodecEntry(
    val codecName: String,
    val mimeType: String,
    val isEncoder: Boolean,
    val isHardwareAccelerated: Boolean?,
    val isSoftwareOnly: Boolean?,
    val isVendor: Boolean?
)

object NebulaCodecInventory {
    fun scan(): List<NebulaCodecEntry> {
        return MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .flatMap { info -> info.supportedTypes.map { mime ->
                NebulaCodecEntry(
                    codecName = info.name,
                    mimeType = mime,
                    isEncoder = info.isEncoder,
                    isHardwareAccelerated = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated else null,
                    isSoftwareOnly = if (Build.VERSION.SDK_INT >= 29) info.isSoftwareOnly else null,
                    isVendor = if (Build.VERSION.SDK_INT >= 29) info.isVendor else null
                )
            } }
            .sortedWith(compareBy<NebulaCodecEntry> { it.mimeType.lowercase() }
                .thenBy { it.isEncoder }
                .thenBy { it.codecName.lowercase() })
    }

    fun videoDecoders(): List<NebulaCodecEntry> =
        scan().filter { !it.isEncoder && it.mimeType.startsWith("video/", ignoreCase = true) }

    fun audioDecoders(): List<NebulaCodecEntry> =
        scan().filter { !it.isEncoder && it.mimeType.startsWith("audio/", ignoreCase = true) }
}
