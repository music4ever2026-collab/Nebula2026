package de.firetvstick2k2.nebulastream.licensing

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Read-only presentation adapter for the existing encrypted TSL1 licence.
 * It never writes, clears, or exposes the stored token.
 */
data class NebulaLicenseDisplayInfo(
    val activated: Boolean,
    val licenseType: String,
    val validUntil: String?,
    val expired: Boolean
)

fun readNebulaLicenseDisplayInfo(context: Context): NebulaLicenseDisplayInfo {
    val token = runCatching { SecureLicenseStore(context).read() }.getOrNull()
        ?: return NebulaLicenseDisplayInfo(false, "Nicht aktiviert", null, false)
    val license = Tsl1LicenseVerifier.verify(token, allowExpired = true)
        ?: return NebulaLicenseDisplayInfo(false, "Nicht aktiviert", null, false)

    val expired = license.expiresAt?.let { it <= System.currentTimeMillis() / 1000L } ?: false
    val type = when (license.type) {
        "lifetime" -> "Lifetime"
        "monthly" -> "1 Monat"
        "quarterly" -> "3 Monate"
        "half_yearly" -> "6 Monate"
        "yearly" -> "1 Jahr"
        "custom" -> "Individuelle Lizenz"
        else -> "Unbekannt"
    }
    val validUntil = license.expiresAt?.let {
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(it * 1000L))
    }
    return NebulaLicenseDisplayInfo(!expired, type, validUntil, expired)
}
