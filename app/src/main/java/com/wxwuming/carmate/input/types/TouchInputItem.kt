/** 定义脱敏HID输入项的位结构，不保存报告载荷或触点坐标。 */
package com.wxwuming.carmate.input.types

/** 输入项用途的固定诊断值，来自描述符Usage而非载荷首字节。 */
internal object TouchInputUsage {
    /** 按下或接触开关。 */
    const val TIP = "tip"

    /** 设备声明的接触标识。 */
    const val CONTACT_ID = "contact_id"

    /** 本次扫描的接触数量。 */
    const val CONTACT_COUNT = "contact_count"

    /** 扫描时间或序号。 */
    const val SCAN_TIME = "scan_time"

    /** 横向坐标字段用途，不包含坐标值。 */
    const val X = "x"

    /** 纵向坐标字段用途，不包含坐标值。 */
    const val Y = "y"
}

/** 描述符结构诊断的固定状态，不改变既有触控解析结果。 */
internal object TouchInputStatus {
    /** 输入项扫描完整。 */
    const val READY = "ready"

    /** 描述符在一个项中间结束。 */
    const val TRUNCATED = "truncated_item"

    /** 项字段宽度、数量或编号不合法。 */
    const val INVALID = "invalid_item"

    /** 结构超过诊断容量，摘要不完整。 */
    const val LIMITED = "limited"
}

/**
 * 单个Input主项的结构事实，不把多字段项误写成一个触点。
 * @constructor 保存有界结构摘要。
 * @param reportId 描述符声明的报告编号，零表示无编号前缀。
 * @param offsetBits 本主项的起始位偏移，包含编号前缀，单位bit。
 * @param fieldBits 每个字段的宽度，单位bit。
 * @param fieldCount 本主项的Report Count，无单位。
 * @param constant 是否为常量填充。
 * @param variable 是否为Variable而非Array。
 * @param relative 是否为相对坐标。
 * @param usages 通过描述符识别的固定用途名称，不包含原始Usage或字段值。
 */
internal class TouchInputItem(
    /** 合法报告编号，零表示未编号。 */
    val reportId: Int,
    /** 项起始偏移，单位bit。 */
    val offsetBits: Long,
    /** 单字段宽度，单位bit。 */
    val fieldBits: Int,
    /** 字段数量，不等于同时按下的触点数量。 */
    val fieldCount: Int,
    /** 是否只定义常量填充。 */
    val constant: Boolean,
    /** 是否逐字段表示Variable。 */
    val variable: Boolean,
    /** 是否使用相对坐标。 */
    val relative: Boolean,
    /** 描述符确认的用途标签。 */
    val usages: List<String>,
) {
    /** 输出位结构；无入参，返回不含载荷和坐标值的固定格式文本。 */
    fun describe(): String =
        "$reportId@$offsetBits+${fieldBits}x$fieldCount:" +
            "${if (constant) "padding" else usages.joinToString(",").ifEmpty { "other" }}" +
            "/variable=$variable/relative=$relative"
}
