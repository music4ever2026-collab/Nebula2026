package de.firetvstick2k2.nebulastream.licensing

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class Tsl1LicenseVerifierTest {
    private val now = 1_798_800_000L

    @Test
    fun acceptsValidLifetimeTokenWithSharedProductClaim() {
        val token = signedToken(
            JSONObject()
                .put("version", 1)
                .put("product", "topf_secret")
                .put("id", "123e4567-e89b-12d3-a456-426614174000")
                .put("customerName", "Testkunde")
                .put("customerEmail", "test@example.com")
                .put("type", "lifetime")
                .put("issuedAt", now - 60)
        )
        val result = Tsl1LicenseVerifier.verifyWithKey(token, publicKey, now)
        assertNotNull(result)
        assertEquals("topf_secret", Tsl1LicenseVerifier.PRODUCT_CLAIM)
        assertEquals("lifetime", result?.type)
        assertNull(result?.expiresAt)
    }

    @Test
    fun acceptsValidTimeLimitedTokenAndRejectsItAfterExpiry() {
        val token = signedToken(
            JSONObject()
                .put("version", 1)
                .put("product", "topf_secret")
                .put("id", "123e4567-e89b-12d3-a456-426614174000")
                .put("customerName", "Testkunde")
                .put("type", "yearly")
                .put("issuedAt", now - 60)
                .put("expiresAt", now + 3600)
                .put("durationValue", 1)
                .put("durationUnit", "years")
        )
        assertNotNull(Tsl1LicenseVerifier.verifyWithKey(token, publicKey, now))
        assertNull(Tsl1LicenseVerifier.verifyWithKey(token, publicKey, now + 3601))
        assertNotNull(Tsl1LicenseVerifier.verifyWithKey(token, publicKey, now + 3601, allowExpired = true))
    }

    @Test
    fun rejectsWrongProductClaimAndModifiedPayload() {
        val wrongClaim = signedToken(
            JSONObject()
                .put("version", 1)
                .put("product", "nebula")
                .put("id", "123e4567-e89b-12d3-a456-426614174000")
                .put("customerName", "Testkunde")
                .put("type", "lifetime")
                .put("issuedAt", now - 60)
        )
        assertNull(Tsl1LicenseVerifier.verifyWithKey(wrongClaim, publicKey, now))
        val valid = signedToken(
            JSONObject()
                .put("version", 1)
                .put("product", "topf_secret")
                .put("id", "123e4567-e89b-12d3-a456-426614174000")
                .put("customerName", "Testkunde")
                .put("type", "lifetime")
                .put("issuedAt", now - 60)
        )
        val parts = valid.split('.')
        val changedPayload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"version":1,"product":"topf_secret","id":"123e4567-e89b-12d3-a456-426614174000","customerName":"Angreifer","type":"lifetime","issuedAt":${now - 60}}""".toByteArray())
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL1.$changedPayload.${parts[2]}", publicKey, now))
    }

    @Test
    fun rejectsInvalidSignatureEvenWhenPayloadIsWellFormed() {
        val valid = signedToken(validLifetimePayload())
        val parts = valid.split('.')
        val alteredSignature = parts[2].dropLast(1) + if (parts[2].last() == 'A') "B" else "A"
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL1.${parts[1]}.$alteredSignature", publicKey, now))
    }

    @Test
    fun rejectsUnsupportedVersionAndMissingRequiredFields() {
        val wrongVersion = validLifetimePayload().put("version", 2)
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(wrongVersion), publicKey, now))

        val missingName = validLifetimePayload().apply { remove("customerName") }
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(missingName), publicKey, now))

        val missingType = validLifetimePayload().apply { remove("type") }
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(missingType), publicKey, now))
    }

    @Test
    fun rejectsInvalidTimeLimitedLicenseMetadata() {
        val missingExpiry = validLifetimePayload()
            .put("type", "monthly")
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(missingExpiry), publicKey, now))

        val invalidDuration = validTimeLimitedPayload().put("durationValue", 0)
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(invalidDuration), publicKey, now))

        val invalidUnit = validTimeLimitedPayload().put("durationUnit", "fortnights")
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(invalidUnit), publicKey, now))

        val expiryBeforeIssue = validTimeLimitedPayload().put("expiresAt", now - 120)
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(expiryBeforeIssue), publicKey, now))
    }

    @Test
    fun rejectsLifetimeLicenseThatContainsExpiry() {
        val payload = validLifetimePayload().put("expiresAt", now + 3600)
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(payload), publicKey, now))
    }

    @Test
    fun rejectsMalformedTokensAndInvalidPayloadFields() {
        assertNull(Tsl1LicenseVerifier.verifyWithKey("", publicKey, now))
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL2.a.b", publicKey, now))
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL1.invalid.invalid", publicKey, now))
        val badUuid = validLifetimePayload().put("id", "not-a-uuid")
        assertNull(Tsl1LicenseVerifier.verifyWithKey(signedToken(badUuid), publicKey, now))
    }

    private fun validLifetimePayload() = JSONObject()
        .put("version", 1)
        .put("product", "topf_secret")
        .put("id", "123e4567-e89b-12d3-a456-426614174000")
        .put("customerName", "Testkunde")
        .put("type", "lifetime")
        .put("issuedAt", now - 60)

    private fun validTimeLimitedPayload() = JSONObject()
        .put("version", 1)
        .put("product", "topf_secret")
        .put("id", "123e4567-e89b-12d3-a456-426614174000")
        .put("customerName", "Testkunde")
        .put("type", "yearly")
        .put("issuedAt", now - 60)
        .put("expiresAt", now + 3600)
        .put("durationValue", 1)
        .put("durationUnit", "years")

    private val keyPair by lazy {
        KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    }
    private val publicKey: String
        get() = Base64.getUrlEncoder().withoutPadding().encodeToString(keyPair.public.encoded)

    private fun signedToken(payload: JSONObject): String {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(bytes)
        val encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val encodedSignature = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign())
        return "TSL1.$encodedPayload.$encodedSignature"
    }
}
