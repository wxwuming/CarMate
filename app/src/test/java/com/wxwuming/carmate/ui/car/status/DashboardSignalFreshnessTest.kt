/** 验证信号陈旧失效、状态栏当前值解析与多卡隔离，不使用真实用户订阅。 */
package com.wxwuming.carmate.ui.car.status

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 信号来源与有效期回归。 */
class DashboardSignalFreshnessTest {
    /** 反复读取相同时间戳不会让19分钟前的两格重新变新；无入参、无返回值。 */
    @Test
    fun repeatedCachedMeasurementsExpireAndNewOnesRecover() {
        val reading = DashboardSignalReading()
        reading.update(2, MEASURED_AT)
        reading.update(2, MEASURED_AT)
        assertEquals(2, reading.currentLevel(MEASURED_AT + DashboardSignalReading.MAX_SAMPLE_AGE_MILLIS))
        assertNull(reading.currentLevel(MEASURED_AT + STALE_AGE_MILLIS))
        reading.update(4, MEASURED_AT + STALE_AGE_MILLIS)
        assertEquals(4, reading.currentLevel(MEASURED_AT + STALE_AGE_MILLIS))
        assertNull(reading.currentLevel(MEASURED_AT))
    }

    /** 仅解析匹配卡的当前状态，不借用Wi-Fi或历史满格；无入参、无返回值。 */
    @Test
    fun usesOnlyCurrentMobileStateForTheMatchingSubscription() {
        val dump =
            """
            - NetworkController.MobileSignalController(1) -----
            Current State: connected=true,enabled=true,level=2,networkName=private
            Previous State(1): connected=true,enabled=true,level=4
            - MobileSignalController(2) -----
            Current State: connected=true,enabled=true,level=4
            - WifiSignalController -----
            Current State: connected=true,enabled=true,level=1
            """.trimIndent()
        assertEquals(mapOf(1 to 2, 2 to 4), DashboardSystemSignalParser.parse(dump, setOf(1, 2)))
        assertEquals(mapOf(2 to 4), DashboardSystemSignalParser.parse(dump, setOf(2)))
        assertTrue(DashboardSystemSignalParser.parse(dump, setOf(3)).isEmpty())
    }

    /** 重复控制器、越界、缺失当前状态与无服务都返回未知；无入参、无返回值。 */
    @Test
    fun rejectsAmbiguousUnsupportedAndDisconnectedStates() {
        val header = "- MobileSignalController(1) -----\n"
        val valid = header + "Current State: connected=true,enabled=true,level=4\n"
        val cases =
            listOf(
                valid + valid,
                header + "Previous State(1): connected=true,enabled=true,level=4",
                header + "Current State: connected=true,enabled=true,level=9",
                header + "Current State: connected=false,enabled=true,level=4",
                header + "Current State: connected=true,enabled=true,level=4,level=2",
                "unknown vendor format level=4",
            )
        cases.forEach { assertTrue(DashboardSystemSignalParser.parse(it, setOf(1)).isEmpty()) }
    }

    companion object {
        /** 合成调制解调器测量的单调时间，单位毫秒。 */
        private const val MEASURED_AT = 1_000L

        /** 与日志接近的19分钟旧测量年龄，单位毫秒。 */
        private const val STALE_AGE_MILLIS = 1_140_000L
    }
}
