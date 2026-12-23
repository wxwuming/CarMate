/** 验证相同五字节长度的填充/接触ID可由描述符区分，且诊断不改变触点解码。 */
package com.wxwuming.carmate.input

import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import com.wxwuming.carmate.input.types.TouchInputStatus
import com.wxwuming.carmate.input.types.TouchInputUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 仅验证有界位结构，不假设无Count/Scan报告具有完整多指快照语义。 */
class TouchInputStructureTest {
    /** 相同长度的单指Padding与packed Contact ID应有不同结构；无入参、无返回值。 */
    @Test
    fun fiveBytePaddingAndContactIdAreDistinguishableWithoutReadingCoordinates() {
        val base = TouchDescriptorFixtures.audiTouchDescriptor
        // 原夹具的7bit常量填充：Report Size7、Report Count1、Input Constant。
        val padding = byteArrayOf(0x75, 0x07, 0x95.toByte(), 0x01, 0x81.toByte(), 0x01)
        val at = base.toList().windowed(padding.size).indexOf(padding.toList())
        assertTrue(at >= 0)
        // 将该项声明成Contact Identifier并改为Variable，仍然只占首字节中的7bit。
        val idItem = byteArrayOf(0x09, 0x51) + padding.copyOf().apply { this[lastIndex] = 0x02 }
        val packed = base.copyOfRange(0, at) + idItem + base.copyOfRange(at + padding.size, base.size)
        val plainSummary = TouchReports.inspectDescriptor(base)
        val idSummary = TouchReports.inspectDescriptor(packed)

        assertEquals(mapOf(0 to SINGLE_REPORT_BITS), plainSummary.inputBits)
        assertEquals(plainSummary.inputBits, idSummary.inputBits)
        assertFalse(plainSummary.inputItems.any { !it.constant && TouchInputUsage.CONTACT_ID in it.usages })
        val contactId = idSummary.inputItems.single { TouchInputUsage.CONTACT_ID in it.usages }
        assertEquals(1L, contactId.offsetBits)
        assertEquals(7, contactId.fieldBits)
        assertEquals(1, contactId.fieldCount)
        assertFalse(contactId.constant)
        assertEquals(TouchInputStatus.READY, idSummary.inputStatus)
        assertEquals(plainSummary.range, idSummary.range)
        assertEquals(plainSummary.format, idSummary.format)
        assertEquals(1, TouchReports.parse(ByteArray(SINGLE_REPORT_BYTES), idSummary.format)!!.size)
        assertEquals(idSummary.describeInputs(), DiagnosticRedactor().redact(idSummary.describeInputs()))
    }

    /** Push/Pop恢复Report Count且各Report ID独立累计编号前缀；无入参、无返回值。 */
    @Test
    fun reportCountAndNumberedOffsetsAreRestoredAcrossGlobalStack() {
        val base = TouchDescriptorFixtures.audiTouchDescriptor
        // 在X Usage Page前插入Push、Count2常量项、Pop、恢复后的Count1常量项。
        val marker = byteArrayOf(0x05, 0x01, 0x09, 0x30)
        val at = base.toList().windowed(marker.size).indexOf(marker.toList())
        assertTrue(at >= 0)
        val stackItems = byteArrayOf(0xa4.toByte(), 0x95.toByte(), 0x02, 0x81.toByte(), 0x01, 0xb4.toByte(), 0x81.toByte(), 0x01)
        val descriptor =
            byteArrayOf(0x85.toByte(), REPORT_ID.toByte()) + base.copyOfRange(0, at) + stackItems + base.copyOfRange(at, base.size)
        val summary = TouchReports.inspectDescriptor(descriptor)

        assertEquals(TouchInputStatus.READY, summary.inputStatus)
        assertEquals(69L, summary.inputBits[REPORT_ID])
        assertEquals(listOf(1, 1, 2, 1, 1, 1), summary.inputItems.map { it.fieldCount })
        assertEquals(8L, summary.inputItems.first().offsetBits)
    }

    /** 不同报告的位偏移不能累加到彼此，常量也必须占位；无入参、无返回值。 */
    @Test
    fun multipleInputReportsKeepIndependentBitBoundaries() {
        val descriptor =
            byteArrayOf(0x85.toByte(), REPORT_ID.toByte()) + TouchDescriptorFixtures.audiTouchDescriptor +
                byteArrayOf(0x85.toByte(), OTHER_REPORT_ID.toByte()) + TouchDescriptorFixtures.audiTouchDescriptor
        val summary = TouchReports.inspectDescriptor(descriptor)

        assertEquals(mapOf(REPORT_ID to NUMBERED_REPORT_BITS, OTHER_REPORT_ID to NUMBERED_REPORT_BITS), summary.inputBits)
        assertTrue(
            summary.inputItems
                .groupBy { it.reportId }
                .values
                .all { it.first().offsetBits == 8L },
        )
    }

    /** 截断和容量限制明确暴露，不把部分结构误记为完整；无入参、无返回值。 */
    @Test
    fun malformedAndOversizedStructuresHaveExplicitStatuses() {
        val truncated = TouchDescriptorFixtures.audiTouchDescriptor + byteArrayOf(0x75)
        assertEquals(TouchInputStatus.TRUNCATED, TouchReports.inspectDescriptor(truncated).inputStatus)
        // 在最后两个End Collection之前插入大量一字段常量Input，测试诊断的容量限制。
        val base = TouchDescriptorFixtures.audiTouchDescriptor
        val position = base.size - COLLECTION_END_BYTES
        val repeated = ByteArray(EXTRA_INPUT_ITEMS * INPUT_ITEM_BYTES) { if (it % INPUT_ITEM_BYTES == 0) 0x81.toByte() else 0x01 }
        val oversized = base.copyOfRange(0, position) + repeated + base.copyOfRange(position, base.size)
        val limited = TouchReports.inspectDescriptor(oversized)
        assertEquals(TouchInputStatus.LIMITED, limited.inputStatus)
        assertTrue(limited.inputItems.size < EXTRA_INPUT_ITEMS)
    }

    /** 多声明而未被Count消费的用途不能假装存在接触ID字段；无入参、无返回值。 */
    @Test
    fun unconsumedUsageAndRangeTailDoNotBecomeContactFields() {
        val base = TouchDescriptorFixtures.audiTouchDescriptor
        val tipUsage = byteArrayOf(0x09, 0x33)
        val after = base.toList().windowed(tipUsage.size).indexOf(tipUsage.toList()) + tipUsage.size
        assertTrue(after >= tipUsage.size)
        val descriptor = base.copyOfRange(0, after) + byteArrayOf(0x09, 0x51) + base.copyOfRange(after, base.size)
        val summary = TouchReports.inspectDescriptor(descriptor)
        assertFalse(summary.inputItems.any { TouchInputUsage.CONTACT_ID in it.usages })

        // Digitizer范围0x51..0x56只消费一个8bit Variable字段，未消费的Count/Scan不算已声明字段。
        val ranged =
            byteArrayOf(
                0x05,
                0x0d,
                0x09,
                0x04,
                0xa1.toByte(),
                0x01,
                0x19,
                0x51,
                0x29,
                0x56,
                0x15,
                0x00,
                0x25,
                0x7f,
                0x75,
                0x08,
                0x95.toByte(),
                0x01,
                0x81.toByte(),
                0x02,
                0xc0.toByte(),
            )
        val item = TouchReports.inspectDescriptor(ranged).inputItems.single()
        assertEquals(listOf(TouchInputUsage.CONTACT_ID), item.usages)
    }

    /** 集合未闭合、额外结束项和空栈Pop明确记为非法，但不改旧坐标容错；无入参、无返回值。 */
    @Test
    fun unbalancedCollectionsAndGlobalPopAreNotReady() {
        val base = TouchDescriptorFixtures.audiTouchDescriptor
        for (descriptor in listOf(base.copyOf(base.size - 1), base + byteArrayOf(0xc0.toByte()), base + byteArrayOf(0xb4.toByte()))) {
            val summary = TouchReports.inspectDescriptor(descriptor)
            assertEquals(TouchInputStatus.INVALID, summary.inputStatus)
            assertEquals(TouchReports.coordinateRange(base), summary.range)
            assertEquals(TouchReports.formatFromDescriptor(base), summary.format)
        }
    }

    companion object {
        /** 固定单指报告长度，单位字节。 */
        private const val SINGLE_REPORT_BYTES = 5

        /** 固定单指报告长度，单位bit。 */
        private const val SINGLE_REPORT_BITS = 40L

        /** 含Report ID前缀的报告长度，单位bit。 */
        private const val NUMBERED_REPORT_BITS = 48L

        /** 第一个合成报告编号，无单位。 */
        private const val REPORT_ID = 7

        /** 第二个合成报告编号，无单位。 */
        private const val OTHER_REPORT_ID = 9

        /** 夹具末尾的End Collection数量，单位字节。 */
        private const val COLLECTION_END_BYTES = 2

        /** 用于触发诊断容量上限的额外Input项数量，无单位。 */
        private const val EXTRA_INPUT_ITEMS = 64

        /** 合成Input Constant短项长度，单位字节。 */
        private const val INPUT_ITEM_BYTES = 2
    }
}
