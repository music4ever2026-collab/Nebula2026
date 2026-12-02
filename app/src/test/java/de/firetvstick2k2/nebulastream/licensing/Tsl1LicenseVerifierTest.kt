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
    fun rejectsMalformedTokensAndInvalidPayloadFields() {
        assertNull(Tsl1LicenseVerifier.verifyWithKey("", publicKey, now))
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL2.a.b", publicKey, now))
        assertNull(Tsl1LicenseVerifier.verifyWithKey("TSL1.invalid.invalid", publicKey, now))
        val badUuid = signedToken(
            JSONObject()
                .put("version", 1)
                .put("product", "topf_secret")
                .put("id", "not-a-uuid")
                .put("customerName", "Testkunde")
                .put("type", "lifetime")
                .put("issuedAt", now - 60)
        )
        assertNull(Tsl1LicenseVerifier.verifyWithKey(badUuid, publicKey, now))
    }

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
