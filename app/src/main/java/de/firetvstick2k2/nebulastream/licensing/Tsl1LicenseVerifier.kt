package de.firetvstick2k2.nebulastream.licensing

import android.util.Base64
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.UUID

data class NebulaLicense(
    val id: String,
    val customerName: String,
    val customerEmail: String,
    val type: String,
    val issuedAt: Long,
    val expiresAt: Long?,
    val durationValue: Int?,
    val durationUnit: String?
) {
    val isLifetime: Boolean get() = type == "lifetime"
}

/**
 * Verifies the shared Licence Studio TSL1 contract.
 * Product claim intentionally remains "topf_secret" so one licence works across apps.
 */
internal object Tsl1LicenseVerifier {
    const val PRODUCT_CLAIM = "topf_secret"
    const val PUBLIC_KEY_BASE64_URL =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEEO_8xiWBZLIQw--gBpf1Touzg5jPDJLbLHbHiRUlakcvVTgdEcqSBf3-wsU9pzvsF9yCpKZfz4lWWB4bj2LGnQ"

    private val allowedTypes = setOf("lifetime", "monthly", "quarterly", "half_yearly", "yearly", "custom")

    fun verify(token: String, allowExpired: Boolean = false): NebulaLicense? =
        verifyWithKey(token, PUBLIC_KEY_BASE64_URL, System.currentTimeMillis() / 1000L, allowExpired)

    internal fun verifyWithKey(
        token: String,
        publicKeyBase64Url: String,
        nowSeconds: Long,
        allowExpired: Boolean = false
    ): NebulaLicense? = runCatching {
        val parts = token.trim().split('.')
        require(parts.size == 3 && parts[0] == "TSL1")
        val payloadBytes = decodeBase64Url(parts[1])
        val signatureBytes = decodeBase64Url(parts[2])
        val publicKeyBytes = decodeBase64Url(publicKeyBase64Url)
        val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKeyBytes))
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initVerify(publicKey)
        signature.update(payloadBytes)
        require(signature.verify(signatureBytes))

        val payload = JSONObject(payloadBytes.toString(Charsets.UTF_8))
        require(payload.opt("version") is Int && payload.getInt("version") == 1)
        require(payload.opt("product") == PRODUCT_CLAIM)

        val id = payload.opt("id") as? String ?: error("Missing licence id")
        require(UUID_REGEX.matches(id))
        UUID.fromString(id)

        val customerName = payload.opt("customerName") as? String ?: error("Missing customer name")
        require(customerName.isNotBlank())
        val emailValue = payload.opt("customerEmail")
        val customerEmail = if (emailValue == null || emailValue == JSONObject.NULL) "" else {
            emailValue as? String ?: error("Invalid customer email")
        }
        val type = payload.opt("type") as? String ?: error("Missing licence type")
        require(type in allowedTypes)

        val issuedValue = payload.opt("issuedAt")
        require(issuedValue is Long || issuedValue is Int)
        val issuedAt = (issuedValue as Number).toLong()
        require(issuedAt > 0L && issuedAt <= nowSeconds + MAX_FUTURE_ISSUED_SKEW_SECONDS)

        if (type == "lifetime") {
            require(!payload.has("expiresAt"))
            NebulaLicense(id, customerName, customerEmail, type, issuedAt, null, null, null)
        } else {
            val expiresValue = payload.opt("expiresAt")
            require(expiresValue is Long || expiresValue is Int)
            val expiresAt = (expiresValue as Number).toLong()
            require(expiresAt > issuedAt)
            require(allowExpired || expiresAt > nowSeconds)
            val durationValue = payload.opt("durationValue")
            require(durationValue is Int)
            require(durationValue in 1..3650)
            val durationUnit = payload.opt("durationUnit") as? String ?: error("Missing duration unit")
            require(durationUnit in setOf("days", "months", "years"))
            NebulaLicense(id, customerName, customerEmail, type, issuedAt, expiresAt, durationValue, durationUnit)
        }
    }.getOrNull()

    private fun decodeBase64Url(value: String): ByteArray {
        require(value.isNotEmpty() && BASE64_URL_REGEX.matches(value))
        return Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private val BASE64_URL_REGEX = Regex("^[A-Za-z0-9_-]+$")
    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private const val MAX_FUTURE_ISSUED_SKEW_SECONDS = 300L
}
