/** 将 HID 描述符编译为逐报告的触摸位布局；所有 Input 字段均参与偏移累计。 */
package com.wxwuming.carmate.input.hid

import com.wxwuming.carmate.input.TouchReports
import com.wxwuming.carmate.input.hid.HidTouchUsage as Hid

/**
 * 有界、单次使用的 HID 触摸描述符编译器。
 * @constructor 只保存本设备描述符，不持有连接状态。
 * @param descriptor USB HID 短项或长项序列。
 */
internal class HidTouchDescriptor(
    /** 本次编译的原始描述符，仅驻留内存。 */
    private val descriptor: ByteArray,
) {
    /** 当前全局项；Push/Pop 使用独立副本。 */
    private var globals = Globals()

    /** 全局项栈。 */
    private val stack = ArrayDeque<Globals>()

    /** 当前 Main 项的局部 Usage 列表。 */
    private val usages = mutableListOf<Int>()

    /** 当前 Usage 区间下界。 */
    private var usageMinimum: Int? = null

    /** 当前 Usage 区间上界。 */
    private var usageMaximum: Int? = null

    /** Collection 栈，隔离复合设备内的鼠标坐标。 */
    private val collections = ArrayDeque<Collection>()

    /** 各 Report ID 的输入布局。 */
    private val reports = linkedMapOf<Int, Report>()

    /** 已遇到的 Finger Collection 数。 */
    private var fingers = 0

    /** 是否声明了 Report ID。 */
    private var numbered = false

    /** 是否识别出 Digitizer 的绝对 X/Y。 */
    private var absoluteXy = false

    /** 首个水平字段，用于既有坐标映射。 */
    private var firstX: HidTouchField? = null

    /** 首个垂直字段，用于既有坐标映射。 */
    private var firstY: HidTouchField? = null

    /** 固定错误码；异常描述符不得返回半份可执行布局。 */
    private var error: String? = null

    /**
     * HID 全局状态。
     * @constructor 创建默认全局状态或 Push 副本。
     * @param page 当前 Usage Page。
     * @param minimum 有符号 Logical Minimum。
     * @param maximum Logical Maximum。
     * @param size Report Size，单位 bit。
     * @param count Report Count，单位字段。
     * @param id Report ID。
     */
    private data class Globals(
        /** Usage Page。 */
        var page: Int = 0,
        /** 逻辑下界。 */
        var minimum: Int = 0,
        /** 逻辑上界。 */
        var maximum: Int = 0,
        /** 单字段位数。 */
        var size: Int = 0,
        /** 当前 Main 项字段数。 */
        var count: Int = 0,
        /** 报告 ID。 */
        var id: Int = 0,
    )

    /**
     * Collection 作用域。
     * @constructor 保存继承后的触摸作用域。
     * @param digitizer 是否处于数字化仪集合内。
     * @param finger 当前 Finger 分组编号。
     */
    private class Collection(
        /** 是否处于 Digitizer。 */
        val digitizer: Boolean,
        /** Finger 分组编号。 */
        val finger: Int,
    )

    /**
     * 可变报告构建状态。
     * @constructor 按 Report ID 初始化输入偏移。
     * @param id 报告 ID。
     */
    private class Report(
        id: Int,
    ) {
        /** 累计位数，ID 字节只计一次。 */
        var bits = if (id == 0) 0 else Byte.SIZE_BITS

        /** Finger 与重复字段序号对应的 Usage 字段。 */
        val contacts = linkedMapOf<Pair<Int, Int>, MutableMap<Int, HidTouchField>>()

        /** 可选 Contact Count。 */
        var count: HidTouchField? = null

        /** 可选 Scan Time。 */
        var scan: HidTouchField? = null
    }

    /** 编译完整描述符；无入参；@return 能力、可执行布局与固定失败原因。 */
    fun compile(): HidTouchLayout {
        var offset = 0
        while (offset < descriptor.size && error == null) {
            val prefix = descriptor[offset].toInt() and UByte.MAX_VALUE.toInt()
            if (prefix == Hid.LONG_ITEM) {
                if (offset + Hid.LONG_HEADER > descriptor.size) {
                    error = "truncated_long_item"
                    break
                }
                offset += Hid.LONG_HEADER + (descriptor[offset + 1].toInt() and UByte.MAX_VALUE.toInt())
                if (offset > descriptor.size) error = "truncated_long_item"
                continue
            }
            val encodedSize = prefix and Hid.SIZE_MASK
            val bytes = if (encodedSize == Hid.SIZE_MASK) Int.SIZE_BYTES else encodedSize
            if (offset + 1 + bytes > descriptor.size) {
                error = "truncated_item"
                break
            }
            var value = 0
            repeat(bytes) { value = value or ((descriptor[offset + 1 + it].toInt() and UByte.MAX_VALUE.toInt()) shl (Byte.SIZE_BITS * it)) }
            offset += 1 + bytes
            val type = (prefix shr Hid.TYPE_SHIFT) and Hid.SIZE_MASK
            val tag = (prefix shr Hid.TAG_SHIFT) and Hid.TAG_MASK
            when (type) {
                Hid.GLOBAL -> global(tag, value, bytes)
                Hid.LOCAL -> local(tag, value, bytes)
                Hid.MAIN -> {
                    main(tag, value)
                    usages.clear()
                    usageMinimum = null
                    usageMaximum = null
                }
            }
        }
        if (collections.isNotEmpty()) error = error ?: "unclosed_collection"
        val range = coordinateRange()
        val layouts =
            if (error ==
                null
            ) {
                reports.mapNotNull { (id, report) -> layout(id, report, range)?.let { id to it } }.toMap()
            } else {
                emptyMap()
            }
        return HidTouchLayout(layouts, numbered, fingers, range, absoluteXy, error)
    }

    /** 处理全局项；@param tag 标签；@param value 原始值；@param bytes 原始宽度；@return 无返回值。 */
    private fun global(
        tag: Int,
        value: Int,
        bytes: Int,
    ) {
        when (tag) {
            Hid.PAGE -> globals.page = value and Hid.USAGE_MASK
            Hid.MINIMUM -> globals.minimum = signed(value, bytes)
            Hid.MAXIMUM -> globals.maximum = if (globals.minimum < 0) signed(value, bytes) else value
            Hid.REPORT_SIZE -> globals.size = value
            Hid.REPORT_COUNT -> globals.count = value
            Hid.REPORT_ID -> {
                if (value !in 1..UByte.MAX_VALUE.toInt()) error = "invalid_report_id"
                globals.id = value
                numbered = true
            }
            Hid.PUSH -> stack.addLast(globals.copy())
            Hid.POP -> if (stack.isNotEmpty()) globals = stack.removeLast()
        }
    }

    /** 处理局部 Usage；@param tag 标签；@param value 原始值；@param bytes 原始宽度；@return 无返回值。 */
    private fun local(
        tag: Int,
        value: Int,
        bytes: Int,
    ) {
        val usage = if (bytes == Int.SIZE_BYTES) value else (globals.page shl Hid.PAGE_SHIFT) or (value and Hid.USAGE_MASK)
        when (tag) {
            Hid.USAGE -> usages += usage
            Hid.USAGE_MIN -> usageMinimum = usage
            Hid.USAGE_MAX -> usageMaximum = usage
        }
    }

    /** 处理主项并由调用者清理局部项；@param tag 标签；@param value 主项标志；@return 无返回值。 */
    private fun main(
        tag: Int,
        value: Int,
    ) {
        when (tag) {
            Hid.COLLECTION -> {
                val parent = collections.lastOrNull()
                val digitizer = parent?.digitizer == true || usages.any { it ushr Hid.PAGE_SHIFT == Hid.DIGITIZER }
                val finger = digitizer && usage(Hid.DIGITIZER, Hid.FINGER) in usages
                collections.addLast(Collection(digitizer, if (finger) ++fingers else parent?.finger ?: 0))
            }
            Hid.END_COLLECTION -> if (collections.isNotEmpty()) collections.removeLast() else error = "unmatched_collection"
            Hid.INPUT -> input(value)
        }
    }

    /** 编译 Input，常量和非触摸字段也推进偏移；@param flags Input 标志；@return 无返回值。 */
    private fun input(flags: Int) {
        val g = globals
        if (g.size !in 1..Int.SIZE_BITS || g.count !in 1..Hid.MAX_FIELDS) {
            error = "invalid_field_dimensions"
            return
        }
        val report = reports.getOrPut(g.id) { Report(g.id) }
        if (report.bits + g.size * g.count > Hid.MAX_REPORT_BITS) {
            error = "report_too_large"
            return
        }
        val absolute = flags and (Hid.CONSTANT or Hid.RELATIVE) == 0 && flags and Hid.VARIABLE != 0
        if (collections.lastOrNull()?.digitizer == true && absolute) {
            val occurrences = mutableMapOf<Int, Int>()
            repeat(g.count) { index ->
                val usage = usageAt(index) ?: return@repeat
                val lane = occurrences.getOrDefault(usage, 0)
                occurrences[usage] = lane + 1
                val field = HidTouchField(report.bits + index * g.size, g.size, g.minimum, g.maximum)
                when (usage) {
                    usage(Hid.DIGITIZER, Hid.CONTACT_COUNT) -> report.count = field
                    usage(Hid.DIGITIZER, Hid.SCAN_TIME) -> report.scan = field
                    else -> {
                        val fields = report.contacts.getOrPut((collections.lastOrNull()?.finger ?: 0) to lane) { linkedMapOf() }
                        if (fields.put(usage, field) != null) error = "duplicate_contact_field"
                        when (usage) {
                            usage(Hid.DESKTOP, Hid.X) -> {
                                firstX = firstX ?: field
                                absoluteXy = true
                            }
                            usage(Hid.DESKTOP, Hid.Y) -> {
                                firstY = firstY ?: field
                                absoluteXy = true
                            }
                        }
                    }
                }
            }
        }
        report.bits += g.size * g.count
    }

    /** 展开当前 Usage 列表或区间；@param index Variable 字段序号；@return 对应 Usage，无声明时为空。 */
    private fun usageAt(index: Int): Int? {
        if (usages.isNotEmpty()) return usages[index.coerceAtMost(usages.lastIndex)]
        val start = usageMinimum ?: return null
        val end = usageMaximum ?: return null
        return if (end >= start && end - start < Hid.MAX_FIELDS) start + index.coerceAtMost(end - start) else null
    }

    /** 得到有效首组坐标范围；无入参；@return 范围缺失或无效时为空。 */
    private fun coordinateRange(): TouchReports.CoordinateRange? {
        val x = firstX ?: return null
        val y = firstY ?: return null
        return TouchReports.CoordinateRange(x.minimum, x.maximum, y.minimum, y.maximum).takeIf { it.isValid }
    }

    /**
     * 只启用完整且坐标空间一致的触摸报告。
     * @param id 报告 ID。
     * @param report 可变构建结果。
     * @param range 公共映射使用的坐标空间。
     * @return 完整布局；缺字段或空间不一致时为空，不猜测固定长度。
     */
    private fun layout(
        id: Int,
        report: Report,
        range: TouchReports.CoordinateRange?,
    ): HidTouchReportLayout? {
        val contacts = mutableListOf<HidTouchContactLayout>()
        for (fields in report.contacts.values) {
            val x = fields[usage(Hid.DESKTOP, Hid.X)]
            val y = fields[usage(Hid.DESKTOP, Hid.Y)]
            val tip = fields[usage(Hid.DIGITIZER, Hid.TIP)] ?: fields[usage(Hid.DIGITIZER, Hid.TOUCH)]
            val contactId = fields[usage(Hid.DIGITIZER, Hid.CONTACT_ID)] ?: fields[usage(Hid.DIGITIZER, Hid.TRANSDUCER)]
            if (x == null && y == null && tip == null && contactId == null) continue
            if (x == null || y == null || tip == null) {
                error = "incomplete_contact_layout"
                return null
            }
            if (range != null &&
                listOf(x.minimum, x.maximum, y.minimum, y.maximum) != listOf(range.minX, range.maxX, range.minY, range.maxY)
            ) {
                error = "different_coordinate_spaces"
                return null
            }
            contacts += HidTouchContactLayout(tip, x, y, contactId)
        }
        if (contacts.isEmpty()) return null
        return HidTouchReportLayout(id, report.bits, contacts, report.count, report.scan)
    }

    /** 合成带页号的 Usage；@param page 页号；@param id Usage 编号；@return 完整 Usage。 */
    private fun usage(
        page: Int,
        id: Int,
    ): Int = (page shl Hid.PAGE_SHIFT) or id

    /** 按短项宽度恢复符号；@param value 原始值；@param bytes 宽度；@return 有符号数。 */
    private fun signed(
        value: Int,
        bytes: Int,
    ): Int =
        when (bytes) {
            Byte.SIZE_BYTES -> value.toByte().toInt()
            Short.SIZE_BYTES -> value.toShort().toInt()
            else -> value
        }
}
