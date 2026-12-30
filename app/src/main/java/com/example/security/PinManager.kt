package com.example.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

sealed interface VaultHealthState {
    data object Healthy : VaultHealthState
    data class Degraded(val reason: String) : VaultHealthState
}

interface SecretStore {
    val health: VaultHealthState
        get() = VaultHealthState.Healthy

    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, defaultValue: Int = 0): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, defaultValue: Long = 0L): Long
    fun putLong(key: String, value: Long)
    fun remove(key: String)
}

/**
 * Hardware/Keystore-backed EncryptedSharedPreferences store.
 * Never silently wipes the vault and never falls back to plaintext SharedPreferences.
 * If Android Keystore / Tink initialization fails, reports [VaultHealthState.Degraded]
 * and blocks credential writes until the user resolves or explicitly resets storage.
 */
class EncryptedSharedPreferencesSecretStore(context: Context) : SecretStore {
    private val appContext: Context = context.applicationContext
    private var prefs: SharedPreferences? = null
    private var currentHealth: VaultHealthState = VaultHealthState.Healthy

    override val health: VaultHealthState
        get() = currentHealth

    init {
        openEncryptedVault()
    }

    private fun openEncryptedVault() {
        runCatching { buildEncryptedPrefs(appContext) }
            .onSuccess {
                prefs = it
                currentHealth = VaultHealthState.Healthy
            }
            .onFailure { err ->
                prefs = null
                currentHealth = VaultHealthState.Degraded(
                    reason = err.message?.takeIf { it.isNotBlank() }
                        ?: "Encrypted credential storage (Android Keystore) could not be opened."
                )
            }
    }

    /**
     * Explicit user-initiated recovery only. Deletes the unreadable vault file and attempts
     * to recreate a fresh EncryptedSharedPreferences vault. Never called automatically.
     */
    fun resetAndReinitializeVault(): VaultHealthState {
        appContext.deleteSharedPreferences(VAULT_NAME)
        openEncryptedVault()
        return currentHealth
    }

    override fun getString(key: String): String? = prefs?.getString(key, null)

    override fun putString(key: String, value: String) {
        val securePrefs = prefs
            ?: throw IllegalStateException("Secure credential vault is unavailable; refusing unencrypted write.")
        securePrefs.edit().putString(key, value).apply()
    }

    override fun getInt(key: String, defaultValue: Int): Int = prefs?.getInt(key, defaultValue) ?: defaultValue

    override fun putInt(key: String, value: Int) {
        val securePrefs = prefs
            ?: throw IllegalStateException("Secure credential vault is unavailable; refusing unencrypted write.")
        securePrefs.edit().putInt(key, value).apply()
    }

    override fun getLong(key: String, defaultValue: Long): Long = prefs?.getLong(key, defaultValue) ?: defaultValue

    override fun putLong(key: String, value: Long) {
        val securePrefs = prefs
            ?: throw IllegalStateException("Secure credential vault is unavailable; refusing unencrypted write.")
        securePrefs.edit().putLong(key, value).apply()
    }

    override fun remove(key: String) {
        prefs?.edit()?.remove(key)?.apply()
    }

    companion object {
        private const val VAULT_NAME = "rupee_ledger_secure_vault"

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

class InMemorySecretStore(
    override var health: VaultHealthState = VaultHealthState.Healthy
) : SecretStore {
    private val strings = mutableMapOf<String, String>()
    private val ints = mutableMapOf<String, Int>()
    private val longs = mutableMapOf<String, Long>()

    override fun getString(key: String): String? =
        if (health is VaultHealthState.Healthy) strings[key] else null

    override fun putString(key: String, value: String) {
        check(health is VaultHealthState.Healthy) { "Secure credential vault is unavailable." }
        strings[key] = value
    }

    override fun getInt(key: String, defaultValue: Int): Int =
        if (health is VaultHealthState.Healthy) ints[key] ?: defaultValue else defaultValue

    override fun putInt(key: String, value: Int) {
        check(health is VaultHealthState.Healthy) { "Secure credential vault is unavailable." }
        ints[key] = value
    }

    override fun getLong(key: String, defaultValue: Long): Long =
        if (health is VaultHealthState.Healthy) longs[key] ?: defaultValue else defaultValue

    override fun putLong(key: String, value: Long) {
        check(health is VaultHealthState.Healthy) { "Secure credential vault is unavailable." }
        longs[key] = value
    }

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

sealed interface RecoveryVerifyResult {
    data object Success : RecoveryVerifyResult
    data class InvalidCode(val attemptsRemainingBeforeLockout: Int, val totalFailedAttempts: Int) : RecoveryVerifyResult
    data class LockedOut(val remainingMillis: Long) : RecoveryVerifyResult
}

/**
 * Manages salted PBKDF2 PIN hashing, one-time recovery code hashing,
 * escalating lockout after 5 wrong attempts (30s -> 60s -> 120s -> 300s)
 * for BOTH PIN and recovery-code verification, and encrypted auto-backup passphrase storage.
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
        const val RECOVERY_FAILED_ATTEMPTS = "recovery_failed_attempts"
        const val RECOVERY_LOCKOUT_UNTIL = "recovery_lockout_until_millis"
        const val AUTO_BACKUP_PASSPHRASE = "auto_backup_passphrase"
    }

    val vaultHealth: VaultHealthState
        get() = store.health

    val isVaultHealthy: Boolean
        get() = store.health is VaultHealthState.Healthy

    fun isPinConfigured(): Boolean {
        if (!isVaultHealthy) return false
        return !store.getString(Keys.PIN_HASH).isNullOrEmpty() &&
            !store.getString(Keys.PIN_SALT).isNullOrEmpty()
    }

    fun getPinLength(): Int = store.getInt(Keys.PIN_LENGTH, 4).coerceIn(4, 6)

    /**
     * Saves a new 4–6 digit PIN as a salted PBKDF2 hash and generates a fresh one-time
     * recovery code (storing only its salted hash). Returns the plaintext recovery code once.
     */
    fun setupPinAndGenerateRecovery(pin: String): String {
        check(isVaultHealthy) { "Secure credential vault is unavailable. Cannot store PIN safely." }
        validatePinFormat(pin)
        storePinHashOnly(pin)
        return regenerateRecoveryCode()
    }

    fun updatePin(newPin: String) {
        check(isVaultHealthy) { "Secure credential vault is unavailable. Cannot update PIN safely." }
        validatePinFormat(newPin)
        storePinHashOnly(newPin)
    }

    fun regenerateRecoveryCode(): String {
        check(isVaultHealthy) { "Secure credential vault is unavailable. Cannot store recovery code safely." }
        val code = PinCrypto.generateRecoveryCode()
        val normalized = PinCrypto.normalizeRecoveryCode(code)
        val salt = PinCrypto.generateSaltHex()
        val hash = PinCrypto.hashSecret(normalized, salt)
        store.putString(Keys.RECOVERY_SALT, salt)
        store.putString(Keys.RECOVERY_HASH, hash)
        resetRecoveryLockout()
        return code
    }

    fun getRemainingLockoutMillis(): Long {
        val until = store.getLong(Keys.LOCKOUT_UNTIL, 0L)
        val remaining = until - clockMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun getRemainingRecoveryLockoutMillis(): Long {
        val until = store.getLong(Keys.RECOVERY_LOCKOUT_UNTIL, 0L)
        val remaining = until - clockMillis()
        return if (remaining > 0L) remaining else 0L
    }

    fun getFailedAttempts(): Int = store.getInt(Keys.FAILED_ATTEMPTS, 0)

    fun verifyPin(candidate: String): PinVerifyResult {
        if (!isVaultHealthy) {
            return PinVerifyResult.WrongPin(0, 0)
        }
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

    fun verifyRecoveryCodeWithThrottle(candidateCode: String): RecoveryVerifyResult {
        if (!isVaultHealthy) {
            return RecoveryVerifyResult.InvalidCode(0, 0)
        }
        val lockoutRemaining = getRemainingRecoveryLockoutMillis()
        if (lockoutRemaining > 0L) {
            return RecoveryVerifyResult.LockedOut(lockoutRemaining)
        }

        val salt = store.getString(Keys.RECOVERY_SALT)
            ?: return RecoveryVerifyResult.InvalidCode(MAX_ATTEMPTS_BEFORE_LOCKOUT, 1)
        val expectedHash = store.getString(Keys.RECOVERY_HASH)
            ?: return RecoveryVerifyResult.InvalidCode(MAX_ATTEMPTS_BEFORE_LOCKOUT, 1)
        val normalized = PinCrypto.normalizeRecoveryCode(candidateCode)
        if (normalized.isEmpty()) {
            return RecoveryVerifyResult.InvalidCode(MAX_ATTEMPTS_BEFORE_LOCKOUT, 0)
        }

        return if (PinCrypto.verifySecret(normalized, salt, expectedHash)) {
            resetLockout()
            resetRecoveryLockout()
            RecoveryVerifyResult.Success
        } else {
            val attempts = store.getInt(Keys.RECOVERY_FAILED_ATTEMPTS, 0) + 1
            store.putInt(Keys.RECOVERY_FAILED_ATTEMPTS, attempts)
            val lockoutDuration = computeLockoutDurationMillis(attempts)
            if (lockoutDuration > 0L) {
                store.putLong(Keys.RECOVERY_LOCKOUT_UNTIL, clockMillis() + lockoutDuration)
                RecoveryVerifyResult.LockedOut(lockoutDuration)
            } else {
                RecoveryVerifyResult.InvalidCode(
                    attemptsRemainingBeforeLockout = (MAX_ATTEMPTS_BEFORE_LOCKOUT - attempts).coerceAtLeast(0),
                    totalFailedAttempts = attempts
                )
            }
        }
    }

    fun verifyRecoveryCode(candidateCode: String): Boolean {
        return verifyRecoveryCodeWithThrottle(candidateCode) is RecoveryVerifyResult.Success
    }

    fun saveAutoBackupPassphrase(passphrase: String) {
        check(isVaultHealthy) {
            "Secure credential vault is unavailable. Refusing to store auto-backup passphrase unencrypted."
        }
        require(passphrase.length >= MIN_AUTO_BACKUP_PASSPHRASE_LENGTH) {
            "Auto-backup passphrase must be at least $MIN_AUTO_BACKUP_PASSPHRASE_LENGTH characters."
        }
        store.putString(Keys.AUTO_BACKUP_PASSPHRASE, passphrase)
    }

    fun getAutoBackupPassphrase(): String? {
        if (!isVaultHealthy) return null
        return store.getString(Keys.AUTO_BACKUP_PASSPHRASE)
    }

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

    private fun resetRecoveryLockout() {
        store.putInt(Keys.RECOVERY_FAILED_ATTEMPTS, 0)
        store.putLong(Keys.RECOVERY_LOCKOUT_UNTIL, 0L)
    }

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 6
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        const val MIN_AUTO_BACKUP_PASSPHRASE_LENGTH = 10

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
