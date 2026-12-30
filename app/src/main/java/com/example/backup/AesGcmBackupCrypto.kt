package com.example.backup

import com.example.security.PinCrypto
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupDecryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
data class EncryptedBackupEnvelope(
    val formatVersion: Int = 2,
    val algorithm: String = "AES/GCM/NoPadding",
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 120_000,
    // Format v2 compact Base64 fields
    val saltB64: String? = null,
    val ivB64: String? = null,
    val ciphertextB64: String? = null,
    // Format v1 legacy hex fields (retained for backward-compatible decrypt)
    val saltHex: String? = null,
    val ivHex: String? = null,
    val ciphertextHex: String? = null
)

/**
 * Password-based AES-256-GCM authenticated encryption for JSON backups.
 * - New exports use formatVersion 2 (compact Base64) and require passwords >= 10 chars.
 * - Decrypt supports both formatVersion 2 (Base64) and legacy formatVersion 1 (hex),
 *   and enforces strict KDF iteration bounds to prevent resource-exhaustion DoS payloads.
 */
object AesGcmBackupCrypto {

    const val MIN_PASSWORD_LENGTH = 10
    const val LEGACY_MIN_PASSWORD_LENGTH = 6
    const val MIN_ITERATIONS = 10_000
    const val MAX_ITERATIONS = 600_000

    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val DEFAULT_ITERATIONS = 120_000

    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }

    fun encrypt(plaintextUtf8: String, password: String): String {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "Backup password must be at least $MIN_PASSWORD_LENGTH characters."
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveAesKey(password, salt, DEFAULT_ITERATIONS)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextUtf8.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            formatVersion = 2,
            algorithm = ALGORITHM,
            kdf = KDF,
            iterations = DEFAULT_ITERATIONS,
            saltB64 = Base64Codec.encode(salt),
            ivB64 = Base64Codec.encode(iv),
            ciphertextB64 = Base64Codec.encode(ciphertext)
        )
        return json.encodeToString(envelope)
    }

    /**
     * Legacy v1 hex encoder exposed only for backward-compatibility tests.
     */
    internal fun encryptLegacyV1ForTest(plaintextUtf8: String, password: String, iterations: Int = DEFAULT_ITERATIONS): String {
        require(password.length >= LEGACY_MIN_PASSWORD_LENGTH)
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveAesKey(password, salt, iterations)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextUtf8.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            formatVersion = 1,
            algorithm = ALGORITHM,
            kdf = KDF,
            iterations = iterations,
            saltHex = PinCrypto.bytesToHex(salt),
            ivHex = PinCrypto.bytesToHex(iv),
            ciphertextHex = PinCrypto.bytesToHex(ciphertext)
        )
        return json.encodeToString(envelope)
    }

    fun decrypt(envelopeJson: String, password: String): String {
        val envelope = try {
            json.decodeFromString<EncryptedBackupEnvelope>(envelopeJson)
        } catch (e: Exception) {
            throw BackupDecryptionException("File is not a valid RupeeLedger encrypted backup.", e)
        }

        if (envelope.algorithm != ALGORITHM || envelope.kdf != KDF) {
            throw BackupDecryptionException("Unsupported backup encryption algorithm.")
        }

        if (envelope.formatVersion !in 1..2) {
            throw BackupDecryptionException("Unsupported backup encryption format.")
        }

        if (envelope.iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw BackupDecryptionException(
                "Backup key derivation iterations (${envelope.iterations}) are outside safe bounds ($MIN_ITERATIONS..$MAX_ITERATIONS)."
            )
        }

        return try {
            val salt: ByteArray
            val iv: ByteArray
            val ciphertext: ByteArray
            when (envelope.formatVersion) {
                2 -> {
                    salt = Base64Codec.decode(envelope.saltB64 ?: error("Missing salt"))
                    iv = Base64Codec.decode(envelope.ivB64 ?: error("Missing IV"))
                    ciphertext = Base64Codec.decode(envelope.ciphertextB64 ?: error("Missing ciphertext"))
                }
                else -> {
                    salt = PinCrypto.hexToBytes(envelope.saltHex ?: error("Missing legacy salt"))
                    iv = PinCrypto.hexToBytes(envelope.ivHex ?: error("Missing legacy IV"))
                    ciphertext = PinCrypto.hexToBytes(envelope.ciphertextHex ?: error("Missing legacy ciphertext"))
                }
            }
            require(salt.size == SALT_BYTES) { "Invalid salt size" }
            require(iv.size == IV_BYTES) { "Invalid IV size" }

            val key = deriveAesKey(password, salt, envelope.iterations)

            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: BackupDecryptionException) {
            throw e
        } catch (e: Exception) {
            throw BackupDecryptionException("Incorrect backup password or corrupted backup file.", e)
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val keyBytes = SecretKeyFactory.getInstance(KDF)
                .generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}

/**
 * Pure-Kotlin standard Base64 codec (no android.util.Base64 or Java 8 Base64 dependency)
 * so backups work identically on Android API 24+ and pure-JVM unit tests.
 */
object Base64Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val b1 = if (i + 1 < input.size) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < input.size) input[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(ALPHABET[(triple ushr 18) and 0x3F])
            out.append(ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (i + 1 < input.size) ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (i + 2 < input.size) ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decode(encoded: String): ByteArray {
        val clean = encoded.filterNot { it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 == 0) { "Invalid Base64 length." }

        val padding = when {
            clean.endsWith("==") -> 2
            clean.endsWith("=") -> 1
            else -> 0
        }
        val outLen = (clean.length / 4) * 3 - padding
        val out = ByteArray(outLen)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3

            if (outIdx < outLen) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(ch: Char): Int {
        val code = ch.code
        require(code in 0..127) { "Invalid Base64 character." }
        val v = DECODE_TABLE[code]
        require(v >= 0) { "Invalid Base64 character." }
        return v
    }
}
