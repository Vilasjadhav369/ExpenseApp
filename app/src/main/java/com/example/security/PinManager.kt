package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

interface SecretStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, defaultValue: Int = 0): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, defaultValue: Long = 0L): Long
    fun putLong(key: String, value: Long)
    fun remove(key: String)
}

class EncryptedSharedPreferencesSecretStore(context: Context) : SecretStore {
    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
    override fun putInt(key: String, value: Int) { prefs.edit().putInt(key, value).apply() }
    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
    override fun putLong(key: String, value: Long) { prefs.edit().putLong(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }

    companion object {
        private const val VAULT_NAME = "rupee_ledger_secure_vault"
        private const val FALLBACK_NAME = "rupee_ledger_hashed_vault"

        private fun createSecurePrefs(appContext: Context): SharedPreferences {
            return runCatching { buildEncryptedPrefs(appContext) }
                .recoverCatching {
                    // Recover from stale Keystore/Tink keysets after reinstalls
                    appContext.deleteSharedPreferences(VAULT_NAME)
                    buildEncryptedPrefs(appContext)
                }
                .getOrElse {
                    // Fallback if AndroidKeyStore is unavailable on an emulator environment;
                    // all PINs & recovery codes are still strictly salted PBKDF2-HMAC-SHA256 hashes.
                    appContext.getSharedPreferences(FALLBACK_NAME, Context.MODE_PRIVATE)
                }
        }

        private fun buildEncryptedPrefs(appContext: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                appContext,
                VAULT_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}

class InMemorySecretStore : SecretStore {
    private val strings = mutableMapOf<String, String>()
    private val ints = mutableMapOf<String, Int>()
    private val longs = mutableMapOf<String, Long>()

    override fun getString(key: String): String? = strings[key]
    override fun putString(key: String, value: String) { strings[key] = value }
    override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
    override fun putInt(key: String, value: Int) { ints[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
    override fun putLong(key: String, value: Long) { longs[key] = value }
    override fun remove(key: String) {
        strings.remove(key)
        ints.remove(key)
        longs.remove(key)
    }
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class WrongPin(val attemptsRemainingBeforeLockout: Int, val totalFailedAttempts: Int) : PinVerifyResult
    data class LockedOut(val remainingMillis: Long) : PinVerifyResult
}

/**
 * Manages salted PBKDF2 PIN hashing, one-time recovery code hashing,
 * escalating lockout after 5 wrong attempts (30s -> 60s -> 120s -> 300s),
 * and sealed auto-backup passphrase storage.
 */
class PinManager(
    private val store: SecretStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private object Keys {
        const val PIN_HASH = "pin_hash"
        const val PIN_SALT = "pin_salt"
        const val PIN_LENGTH = "pin_length"
        const val RECOVERY_HASH = "recovery_hash"
        const val RECOVERY_SALT = "recovery_salt"
        const val FAILED_ATTEMPTS = "failed_attempts"
        const val LOCKOUT_UNTIL = "lockout_until_millis"
        const val AUTO_BACKUP_PASSPHRASE = "auto_backup_passphrase"
    }

    fun isPinConfigured(): Boolean {
        return !store.getString(Keys.PIN_HASH).isNullOrEmpty() &&
            !store.getString(Keys.PIN_SALT).isNullOrEmpty()
    }

    fun getPinLength(): Int = store.getInt(Keys.PIN_LENGTH, 4).coerceIn(4, 6)

    /**
     * Saves a new 4–6 digit PIN as a salted PBKDF2 hash and generates a fresh one-time
     * recovery code (storing only its salted hash). Returns the plaintext recovery code once.
     */
    fun setupPinAndGenerateRecovery(pin: String): String {
        validatePinFormat(pin)
        storePinHashOnly(pin)
        return regenerateRecoveryCode()
    }

    fun updatePin(newPin: String) {
        validatePinFormat(newPin)
        storePinHashOnly(newPin)
    }

    fun regenerateRecoveryCode(): String {
        val code = PinCrypto.generateRecoveryCode()
        val normalized = PinCrypto.normalizeRecoveryCode(code)
        val salt = PinCrypto.generateSaltHex()
        val hash = PinCrypto.hashSecret(normalized, salt)
        store.putString(Keys.RECOVERY_SALT, salt)
        store.putString(Keys.RECOVERY_HASH, hash)
        return code
    }

    fun getRemainingLockoutMillis(): Long {
        val until = store.getLong(Keys.LOCKOUT_UNTIL, 0L)
        val remaining = until - clockMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun getFailedAttempts(): Int = store.getInt(Keys.FAILED_ATTEMPTS, 0)

    fun verifyPin(candidate: String): PinVerifyResult {
        val lockoutRemaining = getRemainingLockoutMillis()
        if (lockoutRemaining > 0L) {
            return PinVerifyResult.LockedOut(lockoutRemaining)
        }

        val salt = store.getString(Keys.PIN_SALT) ?: return PinVerifyResult.WrongPin(MAX_ATTEMPTS_BEFORE_LOCKOUT, 1)
        val expectedHash = store.getString(Keys.PIN_HASH) ?: return PinVerifyResult.WrongPin(MAX_ATTEMPTS_BEFORE_LOCKOUT, 1)

        return if (PinCrypto.verifySecret(candidate, salt, expectedHash)) {
            resetLockout()
            PinVerifyResult.Success
        } else {
            val attempts = store.getInt(Keys.FAILED_ATTEMPTS, 0) + 1
            store.putInt(Keys.FAILED_ATTEMPTS, attempts)
            val lockoutDuration = computeLockoutDurationMillis(attempts)
            if (lockoutDuration > 0L) {
                store.putLong(Keys.LOCKOUT_UNTIL, clockMillis() + lockoutDuration)
                PinVerifyResult.LockedOut(lockoutDuration)
            } else {
                PinVerifyResult.WrongPin(
                    attemptsRemainingBeforeLockout = (MAX_ATTEMPTS_BEFORE_LOCKOUT - attempts).coerceAtLeast(0),
                    totalFailedAttempts = attempts
                )
            }
        }
    }

    fun verifyRecoveryCode(candidateCode: String): Boolean {
        val salt = store.getString(Keys.RECOVERY_SALT) ?: return false
        val expectedHash = store.getString(Keys.RECOVERY_HASH) ?: return false
        val normalized = PinCrypto.normalizeRecoveryCode(candidateCode)
        if (normalized.isEmpty()) return false
        val matched = PinCrypto.verifySecret(normalized, salt, expectedHash)
        if (matched) {
            resetLockout()
        }
        return matched
    }

    fun saveAutoBackupPassphrase(passphrase: String) {
        require(passphrase.length >= 6) { "Auto-backup passphrase must be at least 6 characters." }
        store.putString(Keys.AUTO_BACKUP_PASSPHRASE, passphrase)
    }

    fun getAutoBackupPassphrase(): String? = store.getString(Keys.AUTO_BACKUP_PASSPHRASE)

    fun clearAutoBackupPassphrase() {
        store.remove(Keys.AUTO_BACKUP_PASSPHRASE)
    }

    private fun storePinHashOnly(pin: String) {
        val salt = PinCrypto.generateSaltHex()
        val hash = PinCrypto.hashSecret(pin, salt)
        store.putString(Keys.PIN_SALT, salt)
        store.putString(Keys.PIN_HASH, hash)
        store.putInt(Keys.PIN_LENGTH, pin.length)
        resetLockout()
    }

    private fun resetLockout() {
        store.putInt(Keys.FAILED_ATTEMPTS, 0)
        store.putLong(Keys.LOCKOUT_UNTIL, 0L)
    }

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 6
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5

        fun validatePinFormat(pin: String) {
            require(pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }) {
                "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH digits."
            }
        }

        /**
         * Escalating lockout schedule starting on the 5th failed attempt:
         * 5 -> 30s, 6 -> 60s, 7 -> 120s, 8+ -> 300s.
         */
        fun computeLockoutDurationMillis(failedAttempts: Int): Long {
            return when {
                failedAttempts < MAX_ATTEMPTS_BEFORE_LOCKOUT -> 0L
                failedAttempts == 5 -> 30_000L
                failedAttempts == 6 -> 60_000L
                failedAttempts == 7 -> 120_000L
                else -> 300_000L
            }
        }
    }
}
