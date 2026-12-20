/** HID 触摸布局的只读模型与位字段读取；不参与车机识别或 Android 事件注入。 */
package com.wxwuming.carmate.input.hid

import com.wxwuming.carmate.input.TouchReports

/**
 * 描述符中的一个小端位字段。
 * @constructor 保存字段位置和有符号范围。
 * @param offset 字段起始位，包含 Report ID 占用的位。
 * @param size 字段宽度，单位 bit。
 * @param minimum 逻辑最小值，负数代表有符号字段。
 * @param maximum 逻辑最大值。
 */
internal data class HidTouchField(
    /** 输入报文中的位偏移。 */
    val offset: Int,
    /** 字段宽度，单位 bit。 */
    val size: Int,
    /** 声明的逻辑下界。 */
    val minimum: Int,
    /** 声明的逻辑上界。 */
    val maximum: Int,
) {
    /** 读取完整且经过长度校验的报文；@param report 输入报文；@return 按逻辑范围还原的字段值。 */
    fun read(report: ByteArray): Int {
        require(size in 1..Int.SIZE_BITS && offset >= 0 && offset + size <= report.size * Byte.SIZE_BITS)
        var value = 0
        repeat(size) { bit ->
            val position = offset + bit
            value = value or (((report[position / Byte.SIZE_BITS].toInt() ushr (position % Byte.SIZE_BITS)) and 1) shl bit)
        }
        return if (minimum < 0 && size < Int.SIZE_BITS) (value shl (Int.SIZE_BITS - size)) shr (Int.SIZE_BITS - size) else value
    }
}

/**
 * 同一个 Finger Collection 的一条并行触点记录。
 * @constructor 保存已验证的触点字段。
 * @param tip 按下状态。
 * @param x 水平绝对坐标。
 * @param y 垂直绝对坐标。
 * @param id 可选 Contact Identifier。
 */
internal class HidTouchContactLayout(
    /** 按下状态字段。 */
    val tip: HidTouchField,
    /** 水平坐标字段。 */
    val x: HidTouchField,
    /** 垂直坐标字段。 */
    val y: HidTouchField,
    /** 设备内接触标识，不直接充当 Android 指针 ID。 */
    val id: HidTouchField?,
)

/**
 * 一种 Report ID 对应的触摸输入布局。
 * @constructor 保存报告边界和触点布局。
 * @param reportId 报告 ID，零表示无 ID 前缀。
 * @param bits 完整输入报告长度，单位 bit。
 * @param contacts 报文中并行携带的触点。
 * @param count 可选 Contact Count。
 * @param scanTime 可选 Scan Time，用于有界聚合 hybrid 续包。
 */
internal class HidTouchReportLayout(
    /** 报告 ID。 */
    val reportId: Int,
    /** 完整报告位数，含常量填充和非触摸字段。 */
    val bits: Int,
    /** 并行触点布局。 */
    val contacts: List<HidTouchContactLayout>,
    /** 该扫描帧有效触点记录数。 */
    val count: HidTouchField?,
    /** 同一扫描帧标识。 */
    val scanTime: HidTouchField?,
)

/**
 * 单个 HID 设备的编译结果，含可安全导出的结构信息。
 * @constructor 保存解析结论，不保存报告坐标。
 * @param reports 可解码输入报告。
 * @param numbered 是否使用 Report ID。
 * @param fingers 声明的 Finger Collection 数。
 * @param range 已声明的第一组绝对坐标范围。
 * @param hasAbsoluteXy 是否存在触摸绝对坐标字段。
 * @param error 描述符结构错误或不支持原因。
 */
internal class HidTouchLayout(
    /** 各输入报告的布局。 */
    val reports: Map<Int, HidTouchReportLayout>,
    /** 是否存在 Report ID 前缀。 */
    val numbered: Boolean,
    /** 描述符中的 Finger Collection 数。 */
    val fingers: Int,
    /** 有效的首组坐标范围。 */
    val range: TouchReports.CoordinateRange?,
    /** 是否识别出触摸绝对坐标。 */
    val hasAbsoluteXy: Boolean,
    /** 固定错误原因，无设备名称或原始字节。 */
    val error: String?,
) {
    /** 导出不含坐标和原始描述符的能力摘要；无入参；@return 固定结构与数值。 */
    fun describe(): String =
        "numbered=$numbered fingers=$fingers reports=" +
            reports.values.joinToString(";") {
                "${it.reportId}/${(it.bits + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS}B/slots=${it.contacts.size}" +
                    "/ids=${it.contacts.all { contact -> contact.id != null }}/count=${it.count != null}/scan=${it.scanTime != null}" +
                    "/fields=" +
                    it.contacts.joinToString(",") { contact ->
                        "tip:${contact.tip.offset}+${contact.tip.size}:x:${contact.x.offset}+${contact.x.size}" +
                            ":y:${contact.y.offset}+${contact.y.size}"
                    }
            } + " status=${error ?: if (reports.isEmpty()) "unsupported_layout" else "ready"}"
}
