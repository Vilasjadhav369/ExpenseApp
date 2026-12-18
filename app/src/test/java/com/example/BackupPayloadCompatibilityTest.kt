package com.example

import com.example.backup.AesGcmBackupCrypto
import com.example.backup.BackupPayload
import com.example.data.db.CategoryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.RecurringRuleEntity
import com.example.domain.MoneyReceivedSource
import com.example.domain.RecurringCadence
import com.example.domain.RecurringRuleType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPayloadCompatibilityTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `legacy schemaVersion 1 backup json decodes with empty moneyReceived and recurringRules`() {
        val v1RawJson = """
            {
              "schemaVersion": 1,
              "exportedAtMillis": 1730000000000,
              "categories": [
                {"id": 1, "name": "Food", "iconKey": "food", "colorArgb": 4278939215, "isDefault": true, "isArchived": false, "lastUsedAt": 0, "sortOrder": 1}
              ],
              "people": [],
              "transactions": [],
              "splits": [],
              "ledgerEntries": [],
              "budgets": []
            }
        """.trimIndent()

        val encrypted = AesGcmBackupCrypto.encrypt(v1RawJson, "LegacyPass#1")
        val decrypted = AesGcmBackupCrypto.decrypt(encrypted, "LegacyPass#1")
        val payload = json.decodeFromString<BackupPayload>(decrypted)

        assertEquals(1, payload.schemaVersion)
        assertEquals(1, payload.categories.size)
        assertTrue(payload.moneyReceived.isEmpty())
        assertTrue(payload.recurringRules.isEmpty())
    }

    @Test
    fun `schemaVersion 2 backup payload round trips moneyReceived and recurringRules`() {
        val original = BackupPayload(
            schemaVersion = 2,
            exportedAtMillis = 1762000000000L,
            categories = listOf(
                CategoryEntity(id = 1L, name = "Rent", iconKey = "rent", colorArgb = 0xFF0B6E4FL, isDefault = true)
            ),
            people = emptyList(),
            transactions = emptyList(),
            splits = emptyList(),
            ledgerEntries = emptyList(),
            budgets = emptyList(),
            moneyReceived = listOf(
                MoneyReceivedEntity(
                    id = 10L,
                    amountPaise = 1_200_000L,
                    source = MoneyReceivedSource.PARENTS.name,
                    paymentMethod = "UPI",
                    timestampMillis = 1762000000000L,
                    note = "Papa monthly UPI"
                )
            ),
            recurringRules = listOf(
                RecurringRuleEntity(
                    id = 20L,
                    ruleType = RecurringRuleType.MONEY_RECEIVED.name,
                    title = "Parents Allowance",
                    amountPaise = 1_000_000L,
                    incomeSource = MoneyReceivedSource.PARENTS.name,
                    paymentMethod = "UPI",
                    cadence = RecurringCadence.MONTHLY.name,
                    dayOfMonth = 5,
                    nextDueMillis = 1762300000000L
                )
            )
        )

        val encrypted = AesGcmBackupCrypto.encrypt(json.encodeToString(original), "V2Pass#2026")
        val decrypted = AesGcmBackupCrypto.decrypt(encrypted, "V2Pass#2026")
        val decoded = json.decodeFromString<BackupPayload>(decrypted)

        assertEquals(original, decoded)
    }
}
