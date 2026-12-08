package com.bravo.warehouse.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import android.util.Base64

object PinCodeSecurity {

    private const val PREFIX = "pbkdf2"
    private const val ITERATIONS = 210_000
    private const val KEY_LENGTH = 256
    private const val SALT_LENGTH = 16

    private val random = SecureRandom()

    /**
     * إنشاء تجزئة آمنة لرمز PIN.
     */
    fun hash(pin: String): String {
        require(pin.matches(Regex("\\d{4,12}"))) {
            "يجب أن يتكون PIN من 4 إلى 12 رقماً"
        }

        val salt = ByteArray(SALT_LENGTH)
        random.nextBytes(salt)

        val hash = derive(pin, salt, ITERATIONS)

        return listOf(
            PREFIX,
            ITERATIONS.toString(),
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(hash, Base64.NO_WRAP)
        ).joinToString("$")
    }

    /**
     * التحقق من PIN سواء كان قديماً أو مجزأً.
     */
    fun verify(pin: String, storedValue: String): Boolean {
        if (pin.isBlank() || storedValue.isBlank()) return false

        return try {
            if (storedValue.startsWith("$PREFIX$")) {
                verifyHashed(pin, storedValue)
            } else {
                MessageDigest.isEqual(
                    pin.toByteArray(Charsets.UTF_8),
                    storedValue.toByteArray(Charsets.UTF_8)
                )
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * معرفة ما إذا كان PIN يحتاج إلى ترقية.
     */
    fun needsUpgrade(storedValue: String): Boolean {
        return !storedValue.startsWith("$PREFIX$")
    }

    private fun verifyHashed(
        pin: String,
        storedValue: String
    ): Boolean {
        val parts = storedValue.split("$")

        if (parts.size != 4 || parts[0] != PREFIX) {
            return false
        }

        val iterations = parts[1].toIntOrNull() ?: return false

        if (iterations !in 100_000..1_000_000) {
            return false
        }

        val salt = Base64.decode(parts[2], Base64.NO_WRAP)
        val expected = Base64.decode(parts[3], Base64.NO_WRAP)

        if (salt.size != SALT_LENGTH || expected.size != KEY_LENGTH / 8) {
            return false
        }

        val actual = derive(pin, salt, iterations)

        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(
        pin: String,
        salt: ByteArray,
        iterations: Int
    ): ByteArray {
        val spec = PBEKeySpec(
            pin.toCharArray(),
            salt,
            iterations,
            KEY_LENGTH
        )

        return try {
            SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }
}
