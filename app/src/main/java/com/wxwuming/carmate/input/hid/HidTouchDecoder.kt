/** 将描述符布局解码为完整触摸帧，聚合同扫描续包并稳定映射设备接触 ID。 */
package com.wxwuming.carmate.input.hid

import com.wxwuming.carmate.input.TouchReports

/**
 * 一次解码的显式结果。
 * @constructor 保存完整帧或固定原因。
 * @param contacts 完整快照；为空表示等待续包、无匹配布局或输入错误。
 * @param status 不含坐标或原始负载的固定状态。
 */
internal class HidTouchDecode(
    /** 可直接路由的整帧触点，包含已结束触点。 */
    val contacts: List<TouchReports.Contact>?,
    /** 解析或聚合状态。 */
    val status: String,
)

/**
 * 一台 HID 设备、一个事件通道的触摸解码状态。
 * @constructor 绑定已编译的设备布局。
 * @param layout 描述符编译结果。
 */
internal class HidTouchDecoder(
    /** 不跨设备或通道复用的布局。 */
    val layout: HidTouchLayout,
) {
    /** 尚未收齐的 hybrid 扫描帧。 */
    private var pending: Pending? = null

    /** 上一完整帧的设备 ID 到 Android 触点快照。 */
    private var active = linkedMapOf<Int, TouchReports.Contact>()

    /**
     * 同一扫描帧的有界聚合状态。
     * @constructor 保存首包声明。
     * @param reportId 首包报告 ID。
     * @param scan 首包扫描时间。
     * @param expected 总有效触点记录数。
     */
    private class Pending(
        /** 本扫描报告 ID。 */
        val reportId: Int,
        /** 扫描时间，仅内存关联。 */
        val scan: Int,
        /** 待收齐记录数。 */
        val expected: Int,
    ) {
        /** 按设备原始 ID 合并，不将续包误认为抬指。 */
        val contacts = linkedMapOf<Int, TouchReports.Contact>()
    }

    /**
     * 解码并按需收齐同一扫描帧，非法输入不改变已接受的手势。
     * @param bytes 本次完整 HID Input 报告。
     * @return 可路由整帧或明确的失败/等待状态。
     */
    fun decode(bytes: ByteArray): HidTouchDecode {
        if (layout.error != null) return result(layout.error)
        if (layout.reports.size > 1) return result("multiple_touch_reports")
        val id = if (layout.numbered) bytes.firstOrNull()?.toInt()?.and(UByte.MAX_VALUE.toInt()) else 0
        val report = layout.reports[id] ?: return result("unsupported_report")
        val length = (report.bits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS
        if (bytes.size != length) return result("report_length_mismatch")
        val count = report.count?.read(bytes)
        if (count != null && count !in 0..MAX_CONTACTS) return result("invalid_contact_count")
        val contacts =
            report.contacts.mapIndexed { index, contact ->
                TouchReports.Contact(
                    slot = contact.id?.read(bytes) ?: index,
                    xPixels = contact.x.read(bytes),
                    yPixels = contact.y.read(bytes),
                    down = contact.tip.read(bytes) != 0,
                )
            }
        val scan = report.scanTime?.read(bytes)
        val previous = pending
        if (count != null && count > contacts.size) {
            if (scan == null || report.contacts.any { it.id == null }) return result("hybrid_requires_scan_and_id")
            pending = Pending(report.reportId, scan, count)
            return append(contacts)
        }
        if (count == 0 && previous != null) {
            if (scan != previous.scan || report.reportId != previous.reportId) {
                pending = null
                return result("incomplete_scan_discarded")
            }
            return append(contacts.take(previous.expected - previous.contacts.size))
        }
        pending = null
        if (count == 0 && contacts.any { it.down }) return result("unmatched_continuation")
        return complete(if (count == null) contacts else contacts.take(count))
    }

    /** 添加同扫描续包；@param contacts 本包有效记录；@return 完整帧或等待/失败状态。 */
    private fun append(contacts: List<TouchReports.Contact>): HidTouchDecode {
        val frame = checkNotNull(pending)
        for (contact in contacts) {
            if (frame.contacts.put(contact.slot, contact) != null) {
                pending = null
                return result("duplicate_contact_id")
            }
        }
        if (frame.contacts.size < frame.expected) return result("awaiting_continuation")
        pending = null
        return complete(frame.contacts.values.toList())
    }

    /**
     * 将任意设备 ID 稳定映射为 Android 0..31，保留局部抬指。
     * @param contacts 一次完整扫描的设备触点。
     * @return Android 可接受的完整快照，或固定输入错误。
     */
    private fun complete(contacts: List<TouchReports.Contact>): HidTouchDecode {
        val pressed = contacts.filter { it.down }
        if (pressed.size > MAX_CONTACTS ||
            pressed.map { it.slot }.distinct().size != pressed.size
        ) {
            return result("duplicate_or_excess_contacts")
        }
        val range = layout.range
        if (range != null && pressed.any { it.xPixels !in range.minX..range.maxX || it.yPixels !in range.minY..range.maxY }) {
            return result("coordinate_out_of_range")
        }
        val reserved = active.values.map { it.slot }.toMutableSet()
        val next = linkedMapOf<Int, TouchReports.Contact>()
        for (contact in pressed) {
            val pointer =
                active[contact.slot]?.slot ?: (0 until MAX_CONTACTS).firstOrNull { it !in reserved }
                    ?: return result("pointer_capacity_exceeded")
            reserved += pointer
            next[contact.slot] = contact.copy(slot = pointer)
        }
        val released = active.filterKeys { it !in next }.values.map { it.copy(down = false) }
        active = next
        val frame = released + next.values
        // 即使尚未向地图注入过按下，全抬快照也必须解除页面切换后的输入屏障。
        return HidTouchDecode(frame.ifEmpty { listOf(TouchReports.Contact(0, 0, 0, false)) }, "complete")
    }

    /** 创建不可路由的结果；@param status 固定原因；@return 未完成或失败结果。 */
    private fun result(status: String): HidTouchDecode = HidTouchDecode(null, status)

    companion object {
        /** Android 指针 ID 位图容量，单位触点；不表示车机具备相同能力。 */
        private const val MAX_CONTACTS = Int.SIZE_BITS
    }
}
