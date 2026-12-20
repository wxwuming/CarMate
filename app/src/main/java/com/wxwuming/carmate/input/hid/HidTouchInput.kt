/** 连接内单个 HID 设备的解码与脱敏结构诊断；不记录触点坐标或原始报文。 */
package com.wxwuming.carmate.input.hid

import com.wxwuming.carmate.input.TouchReports

/**
 * 缓存编译结果、聚合状态和低频诊断。
 * @constructor 编译一次描述符并输出结构摘要。
 * @param descriptor HID 描述符。
 * @param deviceKey 事件通道内的设备引用。
 * @param log 本地诊断出口。
 */
internal class HidTouchInput(
    descriptor: ByteArray,
    /** 通道内设备引用，不使用蓝牙地址。 */
    private val deviceKey: String,
    /** 本地诊断出口。 */
    private val log: (String) -> Unit,
) {
    /** 已编译的描述符布局。 */
    val layout = HidTouchDescriptor(descriptor).compile()

    /** 本设备的完整帧解码状态。 */
    private val decoder = HidTouchDecoder(layout)

    /** 本设备已经输出的固定状态；hybrid首包与续包切换不逐帧刷屏。 */
    private val reportedStatuses = mutableSetOf<String>()

    /** 已成功解码的触点峰值。 */
    private var peak = 0

    init {
        log("HID-SHAPE: device=$deviceKey ${layout.describe()}")
    }

    /** 解码并仅记录状态变化及新多指峰值；@param report 完整报告；@return 可路由整帧或空。 */
    fun parse(report: ByteArray): List<TouchReports.Contact>? {
        val result = decoder.decode(report)
        val active = result.contacts?.count { it.down } ?: 0
        if (reportedStatuses.add(result.status) || active > peak) {
            peak = maxOf(peak, active)
            val reportId = if (layout.numbered) report.firstOrNull()?.toInt()?.and(UByte.MAX_VALUE.toInt()) else 0
            log("HID-INPUT: device=$deviceKey report=$reportId bytes=${report.size} status=${result.status} active=$active peak=$peak")
        }
        return result.contacts
    }
}
