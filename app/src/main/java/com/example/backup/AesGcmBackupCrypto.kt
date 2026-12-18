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
    val formatVersion: Int = 1,
    val algorithm: String = "AES/GCM/NoPadding",
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 120_000,
    val saltHex: String,
    val ivHex: String,
    val ciphertextHex: String
)

/**
 * Password-based AES-256-GCM authenticated encryption for JSON backups.
 */
object AesGcmBackupCrypto {

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val DEFAULT_ITERATIONS = 120_000

    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    fun encrypt(plaintextUtf8: String, password: String): String {
        require(password.length >= 6) { "Backup password must be at least 6 characters." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveAesKey(password, salt, DEFAULT_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextUtf8.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            iterations = DEFAULT_ITERATIONS,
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

        if (envelope.formatVersion != 1 || envelope.iterations < 10_000) {
            throw BackupDecryptionException("Unsupported backup encryption format.")
        }

        return try {
            val salt = PinCrypto.hexToBytes(envelope.saltHex)
            val iv = PinCrypto.hexToBytes(envelope.ivHex)
            val ciphertext = PinCrypto.hexToBytes(envelope.ciphertextHex)
            val key = deriveAesKey(password, salt, envelope.iterations)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            throw BackupDecryptionException("Incorrect backup password or corrupted backup file.", e)
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
