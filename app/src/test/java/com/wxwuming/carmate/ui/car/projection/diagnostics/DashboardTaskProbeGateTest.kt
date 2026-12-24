/** 验证自然页面事件观察在提交端合并，避免仅日志去重而继续高频 Shell I/O。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 诊断采样门控回归。 */
class DashboardTaskProbeGateTest {
    /** 同一原因只允许一个在途任务，完成后仍受最短间隔约束，无入参、无返回值。 */
    @Test
    fun duplicateFocusEventsDoNotEnqueueRepeatedShellReads() {
        var now = 0L
        val gate = DashboardTaskProbeGate { now }
        assertTrue(gate.request(DashboardTaskProbeReason.FOCUS_LOST))
        now = ELAPSED_INTERVAL_MS
        assertFalse(gate.request(DashboardTaskProbeReason.FOCUS_LOST))
        gate.complete(DashboardTaskProbeReason.FOCUS_LOST)
        assertTrue(gate.request(DashboardTaskProbeReason.FOCUS_LOST))
        gate.complete(DashboardTaskProbeReason.FOCUS_LOST)
        assertFalse(gate.request(DashboardTaskProbeReason.FOCUS_LOST))
    }

    /** 页面停止与失焦是独立原因，不因已有观察而漏掉停止事件，无入参、无返回值。 */
    @Test
    fun differentLifecycleReasonsAreIndependentlyObservable() {
        val gate = DashboardTaskProbeGate { 0L }
        assertTrue(gate.request(DashboardTaskProbeReason.FOCUS_LOST))
        assertTrue(gate.request(DashboardTaskProbeReason.PAGE_STOPPED))
    }

    private companion object {
        /** 超过提交最短间隔的测试时间，单位毫秒。 */
        const val ELAPSED_INTERVAL_MS = 1_001L
    }
}
