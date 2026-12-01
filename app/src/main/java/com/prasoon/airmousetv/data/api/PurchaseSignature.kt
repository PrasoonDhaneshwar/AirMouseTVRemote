package com.prasoon.airmousetv.data.api

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * True if [signature] is Google Play's signature of [signedData] (a purchase's original JSON),
 * made with the key whose public half is [publicKey] (the app's licence key from Play Console,
 * decoded from Base64). Any malformed input counts as not signed.
 *
 * Without a server this is the best the phone can do: it stops a purchase made up by another app
 * or a patched Play Store, though a rooted phone can still patch this check out of the app.
 */
fun isSignedByPlay(publicKey: ByteArray, signedData: String, signature: ByteArray): Boolean = try {
    val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(publicKey))
    Signature.getInstance("SHA1withRSA").run {
        initVerify(key)
        update(signedData.toByteArray(Charsets.UTF_8))
        verify(signature)
    }
} catch (_: Exception) {
    false
}
