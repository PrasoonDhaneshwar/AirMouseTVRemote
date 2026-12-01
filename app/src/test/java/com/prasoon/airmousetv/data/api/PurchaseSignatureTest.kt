package com.prasoon.airmousetv.data.api

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class PurchaseSignatureTest {

    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val json = """{"productId":"pointer_unlock","purchaseState":0}"""

    private fun sign(data: String): ByteArray = Signature.getInstance("SHA1withRSA").run {
        initSign(keys.private)
        update(data.toByteArray(Charsets.UTF_8))
        sign()
    }

    @Test
    fun `a purchase signed with the app's key passes`() {
        assertTrue(isSignedByPlay(keys.public.encoded, json, sign(json)))
    }

    @Test
    fun `a changed purchase fails`() {
        assertFalse(isSignedByPlay(keys.public.encoded, json.replace("pointer_unlock", "other"), sign(json)))
    }

    @Test
    fun `another key's signature fails`() {
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        assertFalse(isSignedByPlay(other.public.encoded, json, sign(json)))
    }

    @Test
    fun `garbage counts as not signed`() {
        assertFalse(isSignedByPlay(byteArrayOf(1, 2, 3), json, byteArrayOf(4, 5)))
        assertFalse(isSignedByPlay(keys.public.encoded, json, ByteArray(0)))
    }
}
