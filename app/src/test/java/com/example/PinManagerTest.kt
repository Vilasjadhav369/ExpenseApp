package com.example

import com.example.security.InMemorySecretStore
import com.example.security.PinManager
import com.example.security.PinVerifyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinManagerTest {

    @Test
    fun `pin is salted PBKDF2 hashed never stored in plain text and verifies accurately`() {
        val store = InMemorySecretStore()
        val manager = PinManager(store)

        val recoveryCode = manager.setupPinAndGenerateRecovery("2580")
        assertTrue(manager.isPinConfigured())
        assertTrue(recoveryCode.startsWith("RL-"))

        // Plaintext PIN & recovery code must never be stored
        assertNotEquals("2580", store.getString("pin_hash"))
        assertNotEquals(recoveryCode, store.getString("recovery_hash"))

        assertEquals(PinVerifyResult.Success, manager.verifyPin("2580"))
        assertTrue(manager.verifyPin("0000") is PinVerifyResult.WrongPin)
    }

    @Test
    fun `lockout triggers after 5 wrong attempts and escalates 30s 60s 120s 300s`() {
        var now = 1_000_000L
        val store = InMemorySecretStore()
        val manager = PinManager(store, clockMillis = { now })
        val recoveryCode = manager.setupPinAndGenerateRecovery("13579")

        // Attempts 1..4 -> WrongPin with decreasing remaining count
        for (attempt in 1..4) {
            val res = manager.verifyPin("99999")
            assertTrue(res is PinVerifyResult.WrongPin)
            assertEquals(5 - attempt, (res as PinVerifyResult.WrongPin).attemptsRemainingBeforeLockout)
        }

        // 5th wrong attempt -> 30s lockout
        val fifth = manager.verifyPin("99999")
        assertTrue(fifth is PinVerifyResult.LockedOut)
        assertEquals(30_000L, (fifth as PinVerifyResult.LockedOut).remainingMillis)

        // Still locked even with correct PIN during cooldown
        now += 10_000L
        val duringLockout = manager.verifyPin("13579")
        assertTrue(duringLockout is PinVerifyResult.LockedOut)
        assertEquals(20_000L, (duringLockout as PinVerifyResult.LockedOut).remainingMillis)

        // Advance past 30s cooldown, 6th failure -> 60s lockout
        now += 25_000L
        val sixth = manager.verifyPin("99999")
        assertTrue(sixth is PinVerifyResult.LockedOut)
        assertEquals(60_000L, (sixth as PinVerifyResult.LockedOut).remainingMillis)

        // Advance past 60s, 7th failure -> 120s lockout
        now += 61_000L
        val seventh = manager.verifyPin("99999")
        assertTrue(seventh is PinVerifyResult.LockedOut)
        assertEquals(120_000L, (seventh as PinVerifyResult.LockedOut).remainingMillis)

        // Advance past 120s, 8th failure -> 300s lockout
        now += 121_000L
        val eighth = manager.verifyPin("99999")
        assertTrue(eighth is PinVerifyResult.LockedOut)
        assertEquals(300_000L, (eighth as PinVerifyResult.LockedOut).remainingMillis)

        // Valid recovery code works case/dash-insensitively and clears lockout
        assertFalse(manager.verifyRecoveryCode("RL-AAAA-BBBB-CCCC"))
        assertTrue(manager.verifyRecoveryCode(recoveryCode.lowercase().replace("-", "")))
        assertEquals(0L, manager.getRemainingLockoutMillis())
    }
}
