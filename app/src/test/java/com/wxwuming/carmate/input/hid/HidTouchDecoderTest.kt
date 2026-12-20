/** 合成 HID 报告回归：位布局、并行/续包、稳定 ID 和非法输入，不依赖车辆私有捕获。 */
package com.wxwuming.carmate.input.hid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 公开 HID 布局的确定性回归；默认构造无入参。 */
class HidTouchDecoderTest {
    /** 包含 ID8、Tip1、Padding7、X16、Y16 的单 Finger 声明。 */
    private val finger = hex("05 0d 09 22 a1 02 09 51 15 00 26 ff 00 75 08 95 01 81 02 09 42 25 01 75 01 81 02 75 07 81 03 05 01 09 30 26 e8 03 75 10 81 02 09 31 81 02 c0")

    /** 构造描述符；@param slots 报告内触点容量；@param numbered 是否使用 ID；@return 描述符。 */
    private fun descriptor(slots: Int = 2, numbered: Boolean = true): ByteArray =
        hex("05 0d 09 04 a1 01") + (if (numbered) hex("85 07") else byteArrayOf()) +
            (0 until slots).fold(byteArrayOf()) { bytes, _ -> bytes + finger } +
            hex("05 0d 09 54 15 00 25 20 75 08 95 01 81 02 09 56 26 ff 7f 75 10 81 02 c0")

    /** 编码一条触点；@param id 设备ID；@param down 按下；@param x 横坐标；@param y 纵坐标；@return 六字节记录。 */
    private fun contact(id: Int, down: Boolean = true, x: Int = 100, y: Int = 200): ByteArray =
        byteArrayOf(id.toByte(), if (down) 1 else 0, x.toByte(), (x ushr 8).toByte(), y.toByte(), (y ushr 8).toByte())

    /** 组装编号报告；@param records 并行记录；@param count 有效记录数；@param scan 扫描时间；@return 完整输入报告。 */
    private fun report(records: ByteArray, count: Int = 2, scan: Int = 1): ByteArray =
        byteArrayOf(7) + records + byteArrayOf(count.toByte(), scan.toByte(), (scan ushr 8).toByte())

    /** 十六进制测试输入转换；@param value 空格分隔字节；@return 输入字节。 */
    private fun hex(value: String): ByteArray = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    /** 不同通道设备引用都按能力解析，未知与其他品牌不受身份限制；无入参、无返回值。 */
    @Test
    fun parallelContactsReachStablePointersForUnknownAndOtherReceivers() {
        for (device in listOf("unknown", "Audi", "Mercedes")) {
            val logs = mutableListOf<String>()
            val input = HidTouchInput(descriptor(), device, logs::add)
            val frame = input.parse(report(contact(128) + contact(200, x = 800)))!!
            assertEquals(device, listOf(0, 1), frame.filter { it.down }.map { it.slot })
            assertEquals(listOf(100, 800), frame.map { it.xPixels })
            val swapped = input.parse(report(contact(200, x = 700) + contact(128, x = 200), scan = 2))!!
            assertEquals(listOf(1, 0), swapped.filter { it.down }.map { it.slot })
            assertTrue(logs.any { it.contains("peak=2") })
            assertFalse(logs.any { it.contains("800") || it.contains("700") })
        }
    }

    /** 单 Collection 的 hybrid 首包不能导致一指手势提前提交；无入参、无返回值。 */
    @Test
    fun hybridWaitsForSameScanAndEmitsCompleteFrame() {
        val decoder = HidTouchDecoder(HidTouchDescriptor(descriptor(slots = 1)).compile())
        val first = decoder.decode(report(contact(128), count = 2, scan = 10))
        assertNull(first.contacts)
        assertEquals("awaiting_continuation", first.status)
        val complete = decoder.decode(report(contact(200), count = 0, scan = 10))
        assertEquals(2, complete.contacts!!.count { it.down })
        assertEquals(listOf(0, 1), complete.contacts.map { it.slot })
    }

    /** 丢包、跨扫描、重复ID与未知续包不伪造全抬帧；无入参、无返回值。 */
    @Test
    fun incompleteAndDuplicateHybridFramesAreExplicitFailures() {
        val decoder = HidTouchDecoder(HidTouchDescriptor(descriptor(slots = 1)).compile())
        decoder.decode(report(contact(1), count = 2))
        assertEquals("incomplete_scan_discarded", decoder.decode(report(contact(2), count = 0, scan = 2)).status)
        assertEquals("unmatched_continuation", decoder.decode(report(contact(2), count = 0, scan = 2)).status)
        decoder.decode(report(contact(1), count = 2, scan = 3))
        assertEquals("duplicate_contact_id", decoder.decode(report(contact(1), count = 0, scan = 3)).status)
        assertNotNull(decoder.decode(report(contact(1), count = 1, scan = 4)).contacts)
    }

    /** 局部抬起保留其余触点 ID，整帧释放结束当前手势；无入参、无返回值。 */
    @Test
    fun partialReleasePreservesRemainingPointer() {
        val decoder = HidTouchDecoder(HidTouchDescriptor(descriptor()).compile())
        decoder.decode(report(contact(128) + contact(200)))
        val partial = decoder.decode(report(contact(200, x = 400) + contact(128, down = false), count = 1, scan = 2)).contacts!!
        assertEquals(0, partial.single { !it.down }.slot)
        assertEquals(1, partial.single { it.down }.slot)
        val release = decoder.decode(report(contact(0, down = false) + contact(0, down = false), count = 0, scan = 3)).contacts!!
        assertEquals(1, release.single().slot)
        assertFalse(release.single().down)
    }

    /** 单指与无ID报告继续可用，陌生长度不回退五字节猜测；无入参、无返回值。 */
    @Test
    fun singleTouchWithoutReportIdAndWrongLengthsHaveDistinctResults() {
        val decoder = HidTouchDecoder(HidTouchDescriptor(descriptor(slots = 1, numbered = false)).compile())
        val bytes = report(contact(9), count = 1).drop(1).toByteArray()
        assertEquals(1, decoder.decode(bytes).contacts!!.count { it.down })
        assertEquals("report_length_mismatch", decoder.decode(ByteArray(5)).status)
        val numbered = HidTouchDecoder(HidTouchDescriptor(descriptor()).compile())
        assertEquals("unsupported_report", numbered.decode(byteArrayOf(9)).status)
    }

    /** 所有 Input（含非触摸与填充）推进偏移，Push/Pop恢复count与ID；无入参、无返回值。 */
    @Test
    fun unrelatedInputsAndGlobalsDoNotShiftTouchFields() {
        val leading = hex("85 07 05 01 09 02 a1 01 75 08 95 02 81 03 c0 a4 85 09 75 01 95 01 b4")
        val layout = HidTouchDescriptor(leading + descriptor(slots = 1)).compile()
        assertNull(layout.error)
        val bytes = byteArrayOf(7, 99, 88) + contact(10) + byteArrayOf(1, 1, 0)
        val frame = HidTouchDecoder(layout).decode(bytes).contacts!!
        assertEquals(100, frame.single().xPixels)
        assertEquals(200, frame.single().yPixels)
    }

    /** 非字节对齐XY必须按位读取而非固定偏移；无入参、无返回值。 */
    @Test
    fun packedCoordinatesFollowBitOffsets() {
        val descriptor = hex("05 0d 09 04 a1 01 09 42 15 00 25 01 75 01 95 01 81 02 05 01 09 30 09 31 26 ff 0f 75 0c 95 02 81 02 75 07 95 01 81 03 c0")
        val packed = 1L or (100L shl 1) or (200L shl 13)
        val bytes = ByteArray(4) { (packed ushr (it * 8)).toByte() }
        val frame = HidTouchDecoder(HidTouchDescriptor(descriptor).compile()).decode(bytes).contacts!!
        assertTrue(frame.single().down)
        assertEquals(100, frame.single().xPixels)
        assertEquals(200, frame.single().yPixels)
    }

    /** 不支持的相对设备和截断描述符不猜测为触摸；无入参、无返回值。 */
    @Test
    fun malformedAndNonTouchDescriptorsDoNotEnableFallback() {
        assertEquals("truncated_item", HidTouchDescriptor(hex("05")).compile().error)
        val mouse = HidTouchDescriptor(hex("05 01 09 02 a1 01 09 30 09 31 75 10 95 02 81 06 c0")).compile()
        assertFalse(mouse.hasAbsoluteXy)
        assertEquals("unsupported_report", HidTouchDecoder(mouse).decode(ByteArray(5)).status)
        val wrong = HidTouchDescriptor(descriptor().dropLast(1).toByteArray()).compile()
        assertEquals("unclosed_collection", wrong.error)
        assertTrue(wrong.reports.isEmpty())
    }
}
