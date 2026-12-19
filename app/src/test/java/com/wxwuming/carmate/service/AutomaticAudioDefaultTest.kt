package com.wxwuming.carmate.service

import com.wxwuming.carmate.shizuku.ShizukuGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * issue #55：会话仍在运行时，车机蓝牙 ACL 回连触发的自动连接不得改写本次会话的音频选择。
 *
 * 车主已选「仅视频」，自动连接曾把 `audioEnabledForSession` 重新置为 true，车机随后发起的
 * AirPlay 会话又带音频并被拆链。这里锁定「运行中会话沿用原选择、也不申请投屏授权」。
 */
class AutomaticAudioDefaultTest {
    @Test
    fun runningSessionKeepsItsOwnAudioSelectionAndSkipsProjectionRequest() {
        var defaultEvaluated = false
        val value =
            automaticAudioDefault(sessionRunning = true) {
                defaultEvaluated = true
                true
            }
        assertNull("运行中的会话不得被自动连接改写音频选择", value)
        assertFalse("运行中的会话不应为默认值申请投屏授权", defaultEvaluated)
    }

    @Test
    fun newSessionUsesTheAutomaticDefault() {
        assertEquals(true, automaticAudioDefault(sessionRunning = false) { true })
        assertEquals(false, automaticAudioDefault(sessionRunning = false) { false })
    }

    @Test
    fun dashboardAutoStartWaitsBrieflyForColdStartShizukuBinder() {
        var now = 0L
        var calls = 0
        val ready =
            awaitDashboardShizukuReady(
                stateProvider = {
                    calls++
                    if (calls < 3) ShizukuGate.State.NOT_RUNNING else ShizukuGate.State.READY
                },
                stillAllowed = { true },
                nowMs = { now },
                sleepMs = { now += it },
                timeoutMs = 1_500L,
                stepMs = 100L,
            )
        assertTrue(ready)
        assertEquals(3, calls)
        assertEquals(200L, now)
    }

    @Test
    fun dashboardAutoStartFailsFastWhenShizukuMissingOrUnauthorizedOrCancelled() {
        var slept = 0L
        assertFalse(
            awaitDashboardShizukuReady(
                stateProvider = { ShizukuGate.State.NOT_INSTALLED },
                stillAllowed = { true },
                sleepMs = { slept += it },
            ),
        )
        assertFalse(
            awaitDashboardShizukuReady(
                stateProvider = { ShizukuGate.State.UNAUTHORIZED },
                stillAllowed = { true },
                sleepMs = { slept += it },
            ),
        )
        assertEquals(0L, slept)

        var now = 0L
        assertFalse(
            awaitDashboardShizukuReady(
                stateProvider = { ShizukuGate.State.NOT_RUNNING },
                stillAllowed = { now < 200L },
                nowMs = { now },
                sleepMs = { now += it },
                timeoutMs = 1_500L,
                stepMs = 100L,
            ),
        )
        assertEquals(200L, now)
    }
}
