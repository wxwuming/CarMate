/** 验证触控结构诊断能观察报告变化、限频并保留标准报告脱敏边界。 */
package com.wxwuming.carmate.input

import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import com.wxwuming.carmate.input.diagnostics.TouchReportDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证诊断复用生产扫描器和固定布局解析，不将首字节或首包误当整轮结论。 */
class TouchReportDiagnosticsTest {
    /** 同长度单槽报告交替ID也须立即可见，避免第二指分包藏在采样间隔；无入参、无返回值。 */
    @Test
    fun everyDeclaredInputIdIsVisibleEvenWhenLengthAndPeakStayTheSame() {
        val logs = mutableListOf<String>()
        val descriptor =
            byteArrayOf(REPORT_ID_ITEM.toByte(), DECLARED_REPORT_ID.toByte(), REPORT_ID_ITEM.toByte(), SECOND_REPORT_ID.toByte()) +
                TouchDescriptorFixtures.audiTouchDescriptor
        val diagnostics = TouchReportDiagnostics(mapOf(DEVICE_KEY to descriptor), logs::add)
        val contacts = listOf(TouchReports.Contact(0, 1, 1, true))
        diagnostics.observe(DEVICE_KEY, byteArrayOf(DECLARED_REPORT_ID.toByte()), contacts)
        diagnostics.observe(DEVICE_KEY, byteArrayOf(SECOND_REPORT_ID.toByte()), contacts)
        assertEquals(2, logs.size)
        assertTrue(logs.last().contains("idCounts=7:1,8:1"))
    }

    /** 无ID的单指首字节不能作为Report ID，坐标和UUID不输出；无入参、无返回值。 */
    @Test
    fun singleTouchKeepsTipByteSeparateFromReportIdAndRedactsIdentity() {
        val logs = mutableListOf<String>()
        val diagnostics = TouchReportDiagnostics(mapOf(DEVICE_KEY to TouchDescriptorFixtures.audiTouchDescriptor), logs::add)
        val report = byteArrayOf(1, 0x34, 0x12, 0x78, 0x56)

        diagnostics.observe(DEVICE_KEY, report, TouchReports.parse(report))

        val line = logs.single()
        assertTrue(line.contains("fixedFormat=single_absolute"))
        assertTrue(line.contains("fingerCollections=1 declaredReportIds=none inputReportId=none"))
        assertTrue(line.contains("reportBytes=5 lengths=5:1"))
        assertTrue(line.contains("decodedSlots=1 active=1 slotPeak=1 activePeak=1 reports=1"))
        assertFalse(line.contains(DEVICE_KEY))
        assertFalse(line.contains("4660"))
        assertFalse(line.contains("22136"))
        assertEquals(line, DiagnosticRedactor().redact(line))
    }

    /** 两品牌描述符与未知输入只依赖结构和实际解码数量；无入参、无返回值。 */
    @Test
    fun inputLengthAndPeakChangesAreVisibleAcrossKnownAndUnknownDescriptors() {
        val descriptors =
            listOf(
                null,
                TouchDescriptorFixtures.audiTouchDescriptor,
                TouchDescriptorFixtures.diplayTouchDescriptor,
            )
        for (descriptor in descriptors) {
            val logs = mutableListOf<String>()
            val diagnostics = TouchReportDiagnostics(descriptor?.let { mapOf(DEVICE_KEY to it) }.orEmpty(), logs::add)
            val single = ByteArray(SINGLE_REPORT_BYTES)
            val multi = ByteArray(MULTI_REPORT_BYTES)
            val first = listOf(TouchReports.Contact(0, 1, 1, true))
            val second = first + TouchReports.Contact(1, 2, 2, true)

            diagnostics.observe(DEVICE_KEY, single, first)
            diagnostics.observe(DEVICE_KEY, multi, second)

            assertTrue(logs.last().contains("lengths=5:1,12:1"))
            assertTrue(logs.last().contains("decodedSlots=2 active=2 slotPeak=2 activePeak=2 reports=2"))
            assertFalse(logs.joinToString().contains(DEVICE_KEY))
        }
    }

    /** 显式Report ID才允许识别编号，不修改原有解析器语义；无入参、无返回值。 */
    @Test
    fun reportIdIsReadOnlyWhenDeclaredAndUnknownPayloadIsNotLogged() {
        val logs = mutableListOf<String>()
        val descriptor = byteArrayOf(REPORT_ID_ITEM.toByte(), DECLARED_REPORT_ID.toByte()) + TouchDescriptorFixtures.audiTouchDescriptor
        val diagnostics = TouchReportDiagnostics(mapOf(DEVICE_KEY to descriptor), logs::add)

        diagnostics.observe(DEVICE_KEY, byteArrayOf(DECLARED_REPORT_ID.toByte()), emptyList())
        diagnostics.observe(DEVICE_KEY, byteArrayOf(UNKNOWN_FIRST_BYTE.toByte()), emptyList())

        assertTrue(logs.first().contains("declaredReportIds=7 inputReportId=7"))
        assertTrue(logs.last().contains("inputReportId=unknown"))
        assertFalse(logs.last().contains(UNKNOWN_FIRST_BYTE.toString()))
        assertTrue(logs.last().contains("decodedSlots=0"))
    }

    /** 稳定单指输入周期汇总，不逐帧输出，解码失败首次可见；无入参、无返回值。 */
    @Test
    fun steadyReportsAreRateLimitedAndUndecodedChangesAreVisible() {
        val logs = mutableListOf<String>()
        val diagnostics = TouchReportDiagnostics(mapOf(DEVICE_KEY to TouchDescriptorFixtures.audiTouchDescriptor), logs::add)
        val report = ByteArray(SINGLE_REPORT_BYTES)
        val contacts = TouchReports.parse(report)
        repeat(STEADY_REPORT_COUNT) { diagnostics.observe(DEVICE_KEY, report, contacts) }

        assertEquals(1 + STEADY_REPORT_COUNT / SUMMARY_INTERVAL, logs.size)
        assertTrue(logs.last().contains("lengths=5:$STEADY_REPORT_COUNT"))
        diagnostics.observe(DEVICE_KEY, report, null)
        assertTrue(logs.last().contains("decodedSlots=0"))
    }

    companion object {
        /** 任意设备索引，专用于断言原值不进入日志。 */
        private const val DEVICE_KEY = "private-touch-device"

        /** 固定单指报告长度，单位字节。 */
        private const val SINGLE_REPORT_BYTES = 5

        /** 固定双槽报告长度，单位字节。 */
        private const val MULTI_REPORT_BYTES = 12

        /** 稳定输入总条数，无单位，覆盖四次周期。 */
        private const val STEADY_REPORT_COUNT = 1000

        /** 诊断汇总间隔，单位报告数，与公开输出频率约定一致。 */
        private const val SUMMARY_INTERVAL = 250

        /** HID全局Report ID短项编码，无单位。 */
        private const val REPORT_ID_ITEM = 0x85

        /** 合成描述符显式声明的报告编号，无单位。 */
        private const val DECLARED_REPORT_ID = 7

        /** 同长度续包用的第二个合法声明编号，无单位。 */
        private const val SECOND_REPORT_ID = 8

        /** 非声明首字节，不应作为编号或原始载荷输出。 */
        private const val UNKNOWN_FIRST_BYTE = 93
    }
}
