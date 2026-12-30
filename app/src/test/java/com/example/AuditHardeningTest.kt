package com.example

import com.example.backup.AesGcmBackupCrypto
import com.example.backup.BackupDecryptionException
import com.example.backup.BackupPayload
import com.example.backup.BackupService
import com.example.backup.BackupValidationException
import com.example.backup.BackupValidator
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonEntity
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.SplitEntity
import com.example.data.db.TransactionEntity
import com.example.security.InMemorySecretStore
import com.example.security.PinManager
import com.example.security.RecoveryVerifyResult
import com.example.security.VaultHealthState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AuditHardeningTest {

    @Test
    fun `backup v2 uses compact Base64 smaller than legacy v1 hex and enforces 10 char min on encrypt`() {
        val samplePayload = "{\"hello\":\"" + "rupee-ledger-".repeat(40) + "\"}"
        val v2 = AesGcmBackupCrypto.encrypt(samplePayload, "StrongPass#2026")
        val v1 = AesGcmBackupCrypto.encryptLegacyV1ForTest(samplePayload, "OldPwd1")

        assertTrue("v2 envelope should be compact Base64", v2.contains("\"formatVersion\":2"))
        assertTrue("v2 Base64 should be smaller than v1 hex", v2.length < v1.length)
        assertEquals(samplePayload, AesGcmBackupCrypto.decrypt(v2, "StrongPass#2026"))
        assertEquals(samplePayload, AesGcmBackupCrypto.decrypt(v1, "OldPwd1"))

        try {
            AesGcmBackupCrypto.encrypt(samplePayload, "short9999")
            fail("Expected encrypt to reject < 10 char password")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun `backup decrypt rejects out-of-bounds KDF iterations to prevent DoS`() {
        val tooLow = """
            {"formatVersion":2,"algorithm":"AES/GCM/NoPadding","kdf":"PBKDF2WithHmacSHA256","iterations":100,"saltB64":"AAAAAAAAAAAAAAAAAAAAAA==","ivB64":"AAAAAAAAAAAAAAAA","ciphertextB64":"AAAA"}
        """.trimIndent()
        val tooHigh = """
            {"formatVersion":2,"algorithm":"AES/GCM/NoPadding","kdf":"PBKDF2WithHmacSHA256","iterations":5000000,"saltB64":"AAAAAAAAAAAAAAAAAAAAAA==","ivB64":"AAAAAAAAAAAAAAAA","ciphertextB64":"AAAA"}
        """.trimIndent()

        for (bad in listOf(tooLow, tooHigh)) {
            try {
                AesGcmBackupCrypto.decrypt(bad, "StrongPass#2026")
                fail("Expected BackupDecryptionException for out-of-bounds iteration count")
            } catch (e: BackupDecryptionException) {
                assertTrue(e.message.orEmpty().contains("safe bounds"))
            }
        }
    }

    @Test
    fun `backup decrypt rejects unsupported algorithm or format version`() {
        val badAlg = """
            {"formatVersion":2,"algorithm":"AES/ECB/PKCS5Padding","kdf":"PBKDF2WithHmacSHA256","iterations":120000,"saltB64":"AAAA","ivB64":"AAAA","ciphertextB64":"AAAA"}
        """.trimIndent()
        val badFmt = """
            {"formatVersion":99,"algorithm":"AES/GCM/NoPadding","kdf":"PBKDF2WithHmacSHA256","iterations":120000,"saltB64":"AAAA","ivB64":"AAAA","ciphertextB64":"AAAA"}
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true }
        assertTrue(json.parseToJsonElement(badAlg).toString().isNotEmpty())

        try {
            AesGcmBackupCrypto.decrypt(badAlg, "StrongPass#2026")
            fail("Expected algorithm rejection")
        } catch (_: BackupDecryptionException) {
            // Expected
        }
        try {
            AesGcmBackupCrypto.decrypt(badFmt, "StrongPass#2026")
            fail("Expected formatVersion rejection")
        } catch (_: BackupDecryptionException) {
            // Expected
        }
    }

    @Test
    fun `backup validator returns accurate summary and rejects invalid semantics`() {
        val valid = validPayload()
        val summary = BackupValidator.validateAndSummarize(valid)
        assertEquals(2, summary.schemaVersion)
        assertEquals(1, summary.categoryCount)
        assertEquals(1, summary.peopleCount)
        assertEquals(1, summary.transactionCount)
        assertEquals(1, summary.activeTransactionCount)
        assertEquals(1, summary.splitCount)
        assertEquals(1, summary.ledgerEntryCount)
        assertEquals(1, summary.budgetCount)
        assertEquals(1, summary.moneyReceivedCount)
        assertEquals(1, summary.recurringRuleCount)
        assertEquals(1_700_000_000_000L, summary.earliestActivityMillis)
        assertEquals(1_700_000_086_400_000L, summary.latestActivityMillis)

        // Unsupported schema version
        assertInvalid(valid.copy(schemaVersion = 4))
        // Duplicate category name case-insensitive
        assertInvalid(
            valid.copy(
                categories = valid.categories + valid.categories.first().copy(id = 2L, name = "food")
            )
        )
        // Broken category FK
        assertInvalid(
            valid.copy(
                transactions = listOf(valid.transactions.first().copy(categoryId = 99L))
            )
        )
        // Non-positive transaction amount
        assertInvalid(
            valid.copy(
                transactions = listOf(valid.transactions.first().copy(totalAmountPaise = 0L, mySharePaise = 0L))
            )
        )
        // Invalid split mode enum
        assertInvalid(
            valid.copy(
                splits = listOf(valid.splits.first().copy(splitMode = "BOGUS"))
            )
        )
        // Duplicate overall monthly budget
        assertInvalid(
            valid.copy(
                budgets = valid.budgets + BudgetEntity(id = 2L, yearMonth = "2026-12", categoryId = null, limitPaise = 900_000L)
            )
        )
    }

    @Test
    fun `csv escape neutralizes formula injection and escapes commas and quotes`() {
        assertEquals("'=SUM(A1:A2)", BackupService.escapeCsvField("=SUM(A1:A2)"))
        assertEquals("'+1+2", BackupService.escapeCsvField("+1+2"))
        assertEquals("'-500", BackupService.escapeCsvField("-500"))
        assertEquals("'@cmd", BackupService.escapeCsvField("@cmd"))
        assertEquals("\"Lunch, \"\"special\"\"\"", BackupService.escapeCsvField("Lunch, \"special\""))
        assertEquals("Metro ticket", BackupService.escapeCsvField("Metro ticket"))
        assertEquals("'\tfoo", BackupService.escapeCsvField("\tfoo"))
        assertEquals("\"'\rfoo\"", BackupService.escapeCsvField("\rfoo"))
    }

    @Test
    fun `degraded vault refuses unencrypted credential and passphrase writes`() {
        val store = InMemorySecretStore(health = VaultHealthState.Degraded("Keystore error"))
        val manager = PinManager(store)

        assertFalse(manager.isVaultHealthy)
        assertFalse(manager.isPinConfigured())
        assertNull(manager.getAutoBackupPassphrase())

        try {
            manager.setupPinAndGenerateRecovery("2580")
            fail("Expected degraded vault to refuse PIN setup")
        } catch (_: IllegalStateException) {
            // Expected
        }
        try {
            manager.saveAutoBackupPassphrase("StrongBackup#2026")
            fail("Expected degraded vault to refuse saving auto-backup passphrase")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun `auto backup passphrase enforces 10 char minimum`() {
        val manager = PinManager(InMemorySecretStore())
        try {
            manager.saveAutoBackupPassphrase("short99")
            fail("Expected short auto-backup passphrase to fail")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
        manager.saveAutoBackupPassphrase("SafeBackup#2026")
        assertEquals("SafeBackup#2026", manager.getAutoBackupPassphrase())
    }

    @Test
    fun `recovery code verification enforces escalating lockout`() {
        var now = 5_000_000L
        val manager = PinManager(InMemorySecretStore(), clockMillis = { now })
        val recoveryCode = manager.setupPinAndGenerateRecovery("4826")

        for (attempt in 1..4) {
            val res = manager.verifyRecoveryCodeWithThrottle("RL-AAAA-BBBB-CCCC")
            assertTrue(res is RecoveryVerifyResult.InvalidCode)
            assertEquals(5 - attempt, (res as RecoveryVerifyResult.InvalidCode).attemptsRemainingBeforeLockout)
        }

        val fifth = manager.verifyRecoveryCodeWithThrottle("RL-AAAA-BBBB-CCCC")
        assertTrue(fifth is RecoveryVerifyResult.LockedOut)
        assertEquals(30_000L, (fifth as RecoveryVerifyResult.LockedOut).remainingMillis)

        // Valid code blocked while locked out
        now += 10_000L
        assertTrue(manager.verifyRecoveryCodeWithThrottle(recoveryCode) is RecoveryVerifyResult.LockedOut)

        // Advance past 30s, 6th failure -> 60s lockout
        now += 25_000L
        val sixth = manager.verifyRecoveryCodeWithThrottle("RL-AAAA-BBBB-CCCC")
        assertTrue(sixth is RecoveryVerifyResult.LockedOut)
        assertEquals(60_000L, (sixth as RecoveryVerifyResult.LockedOut).remainingMillis)

        // Advance past 60s, valid recovery code succeeds and clears lockout
        now += 61_000L
        assertEquals(RecoveryVerifyResult.Success, manager.verifyRecoveryCodeWithThrottle(recoveryCode))
        assertEquals(0L, manager.getRemainingRecoveryLockoutMillis())
    }

    private fun assertInvalid(payload: BackupPayload) {
        try {
            BackupValidator.validateAndSummarize(payload)
            fail("Expected BackupValidationException")
        } catch (_: BackupValidationException) {
            // Expected
        }
    }

    private fun validPayload(): BackupPayload = BackupPayload(
        schemaVersion = 2,
        exportedAtMillis = 1_700_000_100_000L,
        categories = listOf(
            CategoryEntity(id = 1L, name = "Food", iconKey = "food", colorArgb = 0xFF0A7B52L)
        ),
        people = listOf(
            PersonEntity(id = 1L, name = "Rohan")
        ),
        transactions = listOf(
            TransactionEntity(
                id = 1L,
                totalAmountPaise = 20_000L,
                mySharePaise = 10_000L,
                categoryId = 1L,
                timestampMillis = 1_700_000_000_000L,
                note = "Lunch",
                paymentMethod = "UPI",
                isShared = true
            )
        ),
        splits = listOf(
            SplitEntity(
                id = 1L,
                transactionId = 1L,
                personId = 1L,
                sharePaise = 10_000L,
                splitMode = "EQUAL"
            )
        ),
        ledgerEntries = listOf(
            LedgerEntryEntity(
                id = 1L,
                personId = 1L,
                amountPaise = 10_000L,
                entryType = "SHARED_EXPENSE",
                sourceTransactionId = 1L,
                timestampMillis = 1_700_000_000_000L
            )
        ),
        budgets = listOf(
            BudgetEntity(id = 1L, yearMonth = "2026-12", categoryId = null, limitPaise = 1_000_000L)
        ),
        moneyReceived = listOf(
            MoneyReceivedEntity(
                id = 1L,
                amountPaise = 500_000L,
                source = "PARENTS",
                paymentMethod = "UPI",
                timestampMillis = 1_700_000_086_400_000L
            )
        ),
        recurringRules = listOf(
            RecurringRuleEntity(
                id = 1L,
                ruleType = "EXPENSE",
                title = "Hostel Rent",
                amountPaise = 600_000L,
                categoryId = 1L,
                nextDueMillis = 1_700_086_400_000L
            )
        )
    )
}
