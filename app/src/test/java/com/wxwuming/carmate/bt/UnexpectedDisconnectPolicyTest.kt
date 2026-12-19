package com.wxwuming.carmate.bt

import com.wxwuming.carmate.diagnostics.DiagnosticCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnexpectedDisconnectPolicyTest {
    @Test
    fun manualAndExpectedDisconnectsDoNotTriggerReconnect() {
        val policy = UnexpectedDisconnectPolicy(maxAttempts = 2, windowMs = 60_000L, baseDelayMs = 3_000L)
        for (code in listOf(DiagnosticCode.USER_STOP, DiagnosticCode.BT_LINK_CLOSED, DiagnosticCode.SUPERSEDED)) {
            val d = policy.onDisconnected(code, wasConnected = true, autoEnabled = true, manualStopCoolingDown = false, nowMs = 1_000L)
            assertFalse("code=$code", d.showReconnectAction)
            assertNull("code=$code", d.autoReconnectDelayMs)
        }
    }

    @Test
    fun neverConnectedOrCoolingDownDoesNotTriggerReconnect() {
        val policy = UnexpectedDisconnectPolicy()
        val notConnected = policy.onDisconnected(DiagnosticCode.WIFI_LOST, false, true, false, 1_000L)
        assertFalse(notConnected.showReconnectAction)
        assertNull(notConnected.autoReconnectDelayMs)

        val cooling = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, true, true, 1_000L)
        assertFalse(cooling.showReconnectAction)
        assertNull(cooling.autoReconnectDelayMs)
    }

    @Test
    fun autoDisabledShowsManualReconnectOnly() {
        val policy = UnexpectedDisconnectPolicy()
        val d = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, false, false, 1_000L)
        assertTrue(d.showReconnectAction)
        assertNull(d.autoReconnectDelayMs)
    }

    @Test
    fun autoEnabledRetriesUpToLimitThenResetsAfterWindow() {
        val policy = UnexpectedDisconnectPolicy(maxAttempts = 2, windowMs = 60_000L, baseDelayMs = 3_000L)
        val first = policy.onDisconnected(DiagnosticCode.VIDEO_CLOSED, true, true, false, 10_000L)
        assertTrue(first.showReconnectAction)
        assertEquals(3_000L, first.autoReconnectDelayMs)
        assertEquals(1, first.attemptNumber)

        val second = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, true, false, 20_000L)
        assertTrue(second.showReconnectAction)
        assertEquals(6_000L, second.autoReconnectDelayMs)
        assertEquals(2, second.attemptNumber)

        val exhausted = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, true, false, 30_000L)
        assertTrue(exhausted.showReconnectAction)
        assertNull(exhausted.autoReconnectDelayMs)

        val afterWindow = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, true, false, 75_000L)
        assertTrue(afterWindow.showReconnectAction)
        assertEquals(3_000L, afterWindow.autoReconnectDelayMs)
        assertEquals(1, afterWindow.attemptNumber)

        policy.reset()
        val afterReset = policy.onDisconnected(DiagnosticCode.WIFI_LOST, true, true, false, 76_000L)
        assertEquals(1, afterReset.attemptNumber)
    }
}
