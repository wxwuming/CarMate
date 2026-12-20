/** 验证双指观测保留接收与路由数量，稳定MOVE不刷日志且不记录坐标。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 投影触摸事实的纯JVM回归。 */
class DashboardTouchReporterTest {
    /** 双指报告、区域过滤与系统接受状态可分开判断；无入参、无返回值。 */
    @Test
    fun distinguishesReceivedFingersFromRoutedFingers() {
        val lines = mutableListOf<String>()
        val reporter = DashboardTouchReporter(lines::add)
        reporter.observed(TWO_CONTACTS)
        reporter.routed(APP_DISPLAY, ONE_CONTACT, true)
        assertTrue(lines.first().contains("observedPeak=2"))
        assertTrue(lines.last().contains("display=7 active=2 routed=1 accepted=true"))
        val privateFields = Regex("(?:^|\\s)(?:x|y|package)=")
        assertFalse(lines.any(privateFields::containsMatchIn))
        assertEquals(lines.joinToString("\n"), DiagnosticRedactor().redact(lines.joinToString("\n")))
    }

    /** 重复拖动只增加内存帧数，触点数或结果变化才写日志；无入参、无返回值。 */
    @Test
    fun stableMovesDoNotFloodTheLog() {
        val lines = mutableListOf<String>()
        val reporter = DashboardTouchReporter(lines::add)
        repeat(REPEATED_FRAMES) {
            reporter.observed(TWO_CONTACTS)
            reporter.routed(APP_DISPLAY, TWO_CONTACTS, true)
        }
        assertEquals(TWO_LINES, lines.size)
        reporter.observed(ONE_CONTACT)
        reporter.routed(APP_DISPLAY, ONE_CONTACT, false)
        assertTrue(lines.last().contains("active=1 routed=1 accepted=false"))
        reporter.cancelled(DashboardTouchCancelReason.REJECTED, APP_DISPLAY, false)
        assertTrue(lines.last().contains("cancel reason=rejected display=7 confirmed=false"))
    }

    /** 非法数量明确拒绝，不补造车机双指能力；无入参、无返回值。 */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsImpossibleRoutedCount() {
        val reporter = DashboardTouchReporter {}
        reporter.observed(ONE_CONTACT)
        reporter.routed(APP_DISPLAY, TWO_CONTACTS, true)
    }

    companion object {
        /** 单指活动数量，单位触点。 */
        private const val ONE_CONTACT = 1

        /** 双指活动数量，单位触点。 */
        private const val TWO_CONTACTS = 2

        /** 重复MOVE的模拟帧数，单位帧。 */
        private const val REPEATED_FRAMES = 100

        /** 首次能力和路由事件各一条，单位条。 */
        private const val TWO_LINES = 2

        /** 合成地图显示屏ID，不对应用户身份。 */
        private const val APP_DISPLAY = 7
    }
}
