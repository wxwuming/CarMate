/** 验证信号诊断可区分系统与展示数据、正确限频且不泄露身份字段。 */
package com.wxwuming.carmate.ui.car.status.diagnostics

import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 信号事实诊断的纯 JVM 回归，不使用设备、运营商或用户订阅信息。 */
class DashboardSignalReporterTest {
    /** 旧系统快照与已仲裁的新显示值同时保留，无入参、无返回值。 */
    @Test
    fun distinguishesSystemSampleFromDisplayedLevelAndRadioComponents() {
        val lines = mutableListOf<String>()
        val reporter = DashboardSignalReporter(lines::add)
        reporter.report(sample(displayedLevel = 4), 1_250L)
        assertEquals(1, lines.size)
        assertTrue(lines.single().contains("slot=1 systemLevel=1 displayedLevel=4"))
        assertTrue(lines.single().contains("lteLevels=1 nrLevels=4"))
        assertTrue(lines.single().contains("source=poll sampleAgeMs=250"))
    }

    /** 稳定测量每分钟保留一次心跳，来源和分量顺序变化不刷屏，无入参、无返回值。 */
    @Test
    fun limitsStableSamplesButKeepsMeasurementAgeHeartbeat() {
        val lines = mutableListOf<String>()
        val reporter = DashboardSignalReporter(lines::add)
        assertTrue(reporter.report(sample(lteLevels = listOf(1, 2)), 1_000L))
        assertFalse(reporter.report(sample(lteLevels = listOf(2, 1), fromCallback = true), 1_100L))
        assertFalse(reporter.report(sample(lteLevels = listOf(1, 2)), 60_999L))
        assertTrue(reporter.report(sample(lteLevels = listOf(1, 2)), 61_000L))
        assertTrue(lines.last().contains("sampleAgeMs=60000"))
    }

    /** 格数或监听事实变化立即输出，不必等心跳，无入参、无返回值。 */
    @Test
    fun recordsChangesImmediatelyAndKeepsSlotsIndependent() {
        val lines = mutableListOf<String>()
        val reporter = DashboardSignalReporter(lines::add)
        reporter.report(sample(), 1_000L)
        assertTrue(reporter.report(sample(signalRegistered = false), 1_001L))
        assertTrue(reporter.report(sample(displayedLevel = 3), 1_002L))
        val otherSlot = DashboardSignalReporter(lines::add)
        assertTrue(otherSlot.report(sample(slot = 1), 1_003L))
        assertTrue(lines.last().contains("slot=2"))
    }

    /** 无测量和未来测量的年龄保持未知，不补造零年龄，无入参、无返回值。 */
    @Test
    fun reportsUnknownMeasurementsExplicitly() {
        val lines = mutableListOf<String>()
        val reporter = DashboardSignalReporter(lines::add)
        reporter.report(sample(systemLevel = null, displayedLevel = null, measuredAtMillis = null), 1_000L)
        assertTrue(lines.last().contains("systemLevel=unknown displayedLevel=unknown"))
        assertTrue(lines.last().contains("sampleAgeMs=unknown"))
        reporter.report(sample(), 999L)
        assertTrue(lines.last().contains("sampleAgeMs=unknown"))
    }

    /** 固定诊断字段可保留，附带的设备名和蓝牙地址仍由现有脱敏器移除，无入参、无返回值。 */
    @Test
    fun fixedMeasurementFieldsSurviveExistingReportRedaction() {
        val lines = mutableListOf<String>()
        DashboardSignalReporter(lines::add).report(sample(), 1_250L)
        val measurement = "DASHBOARD: SIM ${lines.single()}"
        val safe = DiagnosticRedactor().redact("$measurement\n目标「Family Car」 address=AA:BB:CC:DD:EE:FF")
        assertTrue(safe.contains(measurement))
        assertFalse(safe.contains("Family Car"))
        assertFalse(safe.contains("AA:BB:CC:DD:EE:FF"))
    }

    /** 非法格数显式报错，不将错误诊断写成正常测量，无入参、无返回值。 */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidSignalLevels() {
        sample(systemLevel = 5)
    }

    /**
     * 创建可调整的非身份采样 fixture。
     * @param slot 卡槽序号，从零开始。
     * @param systemLevel 系统整体格数。
     * @param displayedLevel 时间仲裁后的展示格数。
     * @param measuredAtMillis 系统测量时间，单位毫秒。
     * @param signalRegistered 信号监听是否注册成功。
     * @param fromCallback 是否来自系统回调。
     * @param lteLevels LTE 分量格数列表。
     * @return 供诊断测试使用的固定采样。
     */
    private fun sample(
        slot: Int = 0,
        systemLevel: Int? = 1,
        displayedLevel: Int? = 1,
        measuredAtMillis: Long? = 1_000L,
        signalRegistered: Boolean = true,
        fromCallback: Boolean = false,
        lteLevels: List<Int> = listOf(1),
    ): DashboardSignalSample =
        DashboardSignalSample(
            slot,
            systemLevel,
            displayedLevel,
            measuredAtMillis,
            signalRegistered,
            displayRegistered = true,
            fromCallback,
            lteLevels,
            nrLevels = listOf(4),
        )
}
