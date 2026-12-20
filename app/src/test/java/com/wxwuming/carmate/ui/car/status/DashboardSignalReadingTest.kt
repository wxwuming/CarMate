/** 验证系统信号读数新鲜度及未知状态，不使用设备或伪造增强信号。 */
package com.wxwuming.carmate.ui.car.status

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 信号格数状态回归。 */
class DashboardSignalReadingTest {
    /** 快照不可读时清除展示，但迟到旧回调不能复活旧格数，无入参、无返回值。 */
    @Test
    fun clearingDisplayPreservesMeasurementWatermark() {
        val reading = DashboardSignalReading()
        reading.update(4, 200L)
        reading.clear()
        reading.update(1, 150L)
        assertNull(reading.level)
        reading.update(3, 300L)
        assertEquals(3, reading.level)
    }

    /** 新轮询可以更新卡住的一格，迟到回调不能回退，无入参、无返回值。 */
    @Test
    fun newerSnapshotWinsOverDelayedCallback() {
        val reading = DashboardSignalReading()
        reading.update(1, 100L)
        reading.update(4, 200L)
        reading.update(1, 150L)
        assertEquals(4, reading.level)
        reading.update(0, 300L)
        assertEquals(0, reading.level)
    }

    /** 无读数或非法值保持未知；有效读数不被抬高，无入参、无返回值。 */
    @Test
    fun neverInventsBarsForUnknownOrInvalidData() {
        val reading = DashboardSignalReading()
        assertNull(reading.level)
        for (level in 0..4) {
            reading.update(level, level.toLong())
            assertEquals(level, reading.level)
        }
        reading.update(5, 10L)
        assertNull(reading.level)
        reading.update(-1, 11L)
        assertNull(reading.level)
        reading.update(null, 12L)
        assertNull(reading.level)
    }
}
