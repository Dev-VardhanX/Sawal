package com.devvardhan.sawal.domain.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class GoogleNoncePair(
    val rawNonce: String,
    val hashedNonce: String,
)

fun interface NonceGenerator {
    fun generate(): GoogleNoncePair
}

/**
 * Pure nonce generator for native Google ID-token sign-in with Supabase Auth:
 * sends the SHA-256 hex digest to Google Credential Manager and the raw nonce to Supabase.
 */
class GoogleNonceGenerator(
    private val randomBytesProvider: (ByteArray) -> Unit = { bytes -> SecureRandom().nextBytes(bytes) },
) : NonceGenerator {

    override fun generate(): GoogleNoncePair {
        val randomBytes = ByteArray(NONCE_BYTE_COUNT)
        randomBytesProvider(randomBytes)
        val rawNonce = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
        val hashedNonce = sha256Hex(rawNonce)
        return GoogleNoncePair(rawNonce = rawNonce, hashedNonce = hashedNonce)
    }

    companion object {
        private const val NONCE_BYTE_COUNT = 32

        fun sha256Hex(rawNonce: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                for (byte in digest) {
                    val v = byte.toInt() and 0xFF
                    if (v < 0x10) append('0')
                    append(v.toString(16))
                }
            }
        }
    }
}
