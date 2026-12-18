package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinCrypto {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val secureRandom = SecureRandom()

    fun generateSaltHex(): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return bytesToHex(salt)
    }

    fun hashSecret(secret: String, saltHex: String): String {
        val salt = hexToBytes(saltHex)
        val chars = secret.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            val hash = factory.generateSecret(spec).encoded
            bytesToHex(hash)
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun verifySecret(candidate: String, saltHex: String, expectedHashHex: String): Boolean {
        val candidateHash = hexToBytes(hashSecret(candidate, saltHex))
        val expectedHash = hexToBytes(expectedHashHex)
        return MessageDigest.isEqual(candidateHash, expectedHash)
    }

    fun generateRecoveryCode(): String {
        fun group(len: Int): String = buildString(len) {
            repeat(len) {
                append(RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)])
            }
        }
        return "RL-${group(4)}-${group(4)}-${group(4)}"
    }

    fun normalizeRecoveryCode(raw: String): String {
        return raw.uppercase().filter { it.isLetterOrDigit() }
    }

    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    fun hexToBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Hex string must have even length." }
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character." }
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }
}
