package com.devvardhan.sawal.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class GoogleNonceGeneratorTest {

    @Test
    fun `generates unique raw nonces and valid lowercase sha256 digests`() {
        val generator = GoogleNonceGenerator()
        val first = generator.generate()
        val second = generator.generate()

        assertTrue(first.rawNonce.isNotBlank())
        assertTrue(first.rawNonce.length >= 32)
        assertNotEquals(first.rawNonce, second.rawNonce)
        assertNotEquals(first.hashedNonce, second.hashedNonce)
        assertNotEquals(first.rawNonce, first.hashedNonce)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(first.hashedNonce))

        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(first.rawNonce.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expectedHash, first.hashedNonce)
    }

    @Test
    fun `produces deterministic raw and sha256 output for fixed bytes`() {
        val generator = GoogleNonceGenerator { bytes ->
            for (i in bytes.indices) {
                bytes[i] = i.toByte()
            }
        }
        val pair = generator.generate()

        assertEquals(GoogleNonceGenerator.sha256Hex(pair.rawNonce), pair.hashedNonce)
        assertEquals(64, pair.hashedNonce.length)
        assertEquals(pair.hashedNonce, GoogleNonceGenerator.sha256Hex(pair.rawNonce))
    }
}
