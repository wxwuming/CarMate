/** 保存现有固定布局扫描器可确认的触控结构，不包含描述符原文或设备身份。 */
package com.wxwuming.carmate.input.types

import com.wxwuming.carmate.input.TouchReports

/**
 * 固定布局判定与结构诊断共用的描述符摘要，不代表完整HID位布局解码能力。
 * @constructor 保存一次描述符扫描结果。
 * @param format 当前扫描器推断的固定报告格式。
 * @param range 首个有效绝对坐标范围。
 * @param descriptorBytes 原始描述符长度，单位字节。
 * @param fingerCollections Finger集合数量，不等于实际同时触点数。
 * @param reportIds 描述符显式声明的Report ID，不从输入载荷猜测。
 * @param inputItems 触控集合中有界的Input主项结构。
 * @param inputBits 各输入报告的累计位数，包含编号前缀，单位bit。
 * @param inputStatus 结构是否完整及固定错误原因。
 */
internal class TouchDescriptorSummary(
    /** 当前固定布局判据的格式；未知时为空。 */
    val format: TouchReports.Format?,
    /** 描述符的首个有效坐标范围，不写入结构诊断。 */
    val range: TouchReports.CoordinateRange?,
    /** 原始描述符长度，单位字节。 */
    val descriptorBytes: Int,
    /** 扫描到的Finger集合数量，不是活动触点数。 */
    val fingerCollections: Int,
    /** 仅包含描述符显式声明的报告编号，不含载荷。 */
    val reportIds: Set<Int>,
    /** 只含位结构的Input项，不含触点值。 */
    val inputItems: List<TouchInputItem>,
    /** 报告编号到总位数的映射，单位bit。 */
    val inputBits: Map<Int, Long>,
    /** 结构摘要的完整性状态。 */
    val inputStatus: String,
) {
    /** 描述输入位结构；无入参，返回不含载荷、坐标或设备名的文本。 */
    fun describeInputs(): String =
        "status=$inputStatus bits=${inputBits.entries.joinToString(",") { "${it.key}:${it.value}" }} " +
            "items=${inputItems.joinToString(";") { it.describe() }}"
}
