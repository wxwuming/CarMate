/** 限频记录触控输入的结构与解码数量，定位第二指在区域路由前是否已丢失。 */
package com.wxwuming.carmate.input.diagnostics

import com.wxwuming.carmate.input.TouchReports
import com.wxwuming.carmate.input.types.TouchDescriptorSummary

/** 单条事件通道最多跟踪的输入设备数，无单位，限制异常UUID的内存占用。 */
private const val MAX_DEVICES = 16

/** 每台设备最多保存的报告长度种类数，无单位，超出部分只累计总数。 */
private const val MAX_LENGTH_VARIANTS = 8

/** 稳定输入每隔多少条报告输出累计分布，无单位，避免逐帧写日志。 */
private const val SUMMARY_REPORT_INTERVAL = 250L

/** HID编号的合法非零字节范围，无单位，不把任意载荷首字节当编号。 */
private val VALID_REPORT_IDS = 1..UNSIGNED_BYTE_MASK

/** 输入报告首字节的无符号掩码，无单位。 */
private const val UNSIGNED_BYTE_MASK = 0xFF

/**
 * 一条事件通道内的结构计数，不保存报告载荷或坐标，不改变触控解析和路由。
 * @constructor 绑定本通道声明的描述符及现有异步日志入口。
 * @param descriptors 本次SETUP的HID描述符，仅在首次触控时扫描。
 * @param log 接收固定结构字段的日志回调。
 */
internal class TouchReportDiagnostics(
    /** 本次连接的描述符，UUID仅用作内存索引，绝不输出。 */
    private val descriptors: Map<String, ByteArray>,
    /** 将限频结构文本交给现有后台诊断日志。 */
    private val log: (String) -> Unit,
) {
    /**
     * 一台输入设备的有界统计。
     * @constructor 初始化局部设备编号和描述符摘要。
     * @param index 本通道内编号，不是车机身份。
     * @param descriptor 现有固定格式扫描器的摘要；未声明描述符时为空。
     */
    private class DeviceState(
        /** 通道内的设备序号，不含身份。 */
        val index: Int,
        /** 固定格式扫描结果，不含原始描述符。 */
        val descriptor: TouchDescriptorSummary?,
    ) {
        /** 收到的报告数，无单位。 */
        var reports = 0L

        /** 先到的报告长度分布，键为字节数，值为报告数。 */
        val lengths = linkedMapOf<Int, Long>()

        /** 未保存的新长度报告数，无单位。 */
        var otherLengths = 0L

        /** 解码后的最大槽数，无单位，不是活动指针数。 */
        var slotPeak = 0

        /** 解码后同时按下的最大触点数，无单位。 */
        var activePeak = 0

        /** 是否已记录过无法解码的报告。 */
        var loggedUndecoded = false

        /** 是否已记录过与声明不符的报告编号。 */
        var loggedUnknownId = false

        /** 合法声明编号及固定none/unknown的出现次数，键空间至多为全部单字节ID加两个固定值。 */
        val ids = linkedMapOf<String, Long>()
    }

    /** UUID到通道局部状态的映射，随router销毁，不跨连接保留。 */
    private val devices = linkedMapOf<String, DeviceState>()

    /** 设备数量异常只提示一次。 */
    private var loggedDeviceLimit = false

    /**
     * 在区域过滤前观察一次触控解码，新增结构和峰值立即输出，稳定报告周期汇总。
     * @param uuid 通道声明的设备索引，仅用于内部关联。
     * @param report 原始报告，仅读取长度和明确声明的Report ID，不保存或输出载荷。
     * @param contacts 既有解析器返回的完整触点列表；null表示未识别。
     * @return 无返回值。
     */
    fun observe(
        uuid: String?,
        report: ByteArray,
        contacts: List<TouchReports.Contact>?,
    ) {
        val key = uuid.orEmpty()
        val existing = devices[key]
        if (existing == null && devices.size >= MAX_DEVICES) {
            if (!loggedDeviceLimit) log("HID-TOUCH schema=1 deviceLimit=$MAX_DEVICES tracking=limited")
            loggedDeviceLimit = true
            return
        }
        val state = existing ?: DeviceState(devices.size + 1, descriptors[key]?.let(TouchReports::inspectDescriptor))
        // 未知非触控设备继续走原有HID诊断，不把它误记成触控输入。
        if (contacts == null && (state.descriptor?.fingerCollections ?: 0) == 0 && state.descriptor?.format == null) return
        devices[key] = state
        state.reports++
        val newLength = report.size !in state.lengths
        if (!newLength || state.lengths.size < MAX_LENGTH_VARIANTS) {
            state.lengths[report.size] = (state.lengths[report.size] ?: 0L) + 1L
        } else {
            state.otherLengths++
        }
        val slots = contacts?.size ?: 0
        val active = contacts?.count { it.down } ?: 0
        val newPeak = slots > state.slotPeak || active > state.activePeak
        state.slotPeak = maxOf(state.slotPeak, slots)
        state.activePeak = maxOf(state.activePeak, active)
        val reportId = reportId(state.descriptor, report)
        val firstId = reportId !in state.ids
        state.ids[reportId] = (state.ids[reportId] ?: 0L) + 1L
        val undecoded = contacts == null || contacts.isEmpty()
        val firstUndecoded = undecoded && !state.loggedUndecoded
        val firstUnknownId = reportId == "unknown" && !state.loggedUnknownId
        state.loggedUndecoded = state.loggedUndecoded || undecoded
        state.loggedUnknownId = state.loggedUnknownId || reportId == "unknown"
        if (!(newLength && state.otherLengths == 0L) && !newPeak && !firstId && !firstUndecoded && !firstUnknownId &&
            state.reports % SUMMARY_REPORT_INTERVAL != 0L
        ) {
            return
        }
        val descriptor = state.descriptor
        val fixedFormat =
            when (descriptor?.format) {
                TouchReports.Format.SingleAbsolute -> "single_absolute"
                TouchReports.Format.MultiSlot -> "multi_slot"
                null -> "unknown"
            }
        val declaredIds =
            descriptor
                ?.reportIds
                ?.filter { it in VALID_REPORT_IDS }
                ?.joinToString(",")
                ?.ifEmpty { "none" } ?: "unknown"
        val lengths = state.lengths.entries.joinToString(",") { "${it.key}:${it.value}" }
        val idCounts = state.ids.entries.joinToString(",") { "${it.key}:${it.value}" }
        log(
            "HID-TOUCH schema=1 device=${state.index} descriptorBytes=${descriptor?.descriptorBytes ?: 0} " +
                "fixedFormat=$fixedFormat fingerCollections=${descriptor?.fingerCollections ?: 0} declaredReportIds=$declaredIds " +
                "inputReportId=$reportId reportBytes=${report.size} lengths=$lengths " +
                "otherLengths=${state.otherLengths} idCounts=$idCounts " +
                "decodedSlots=$slots active=$active slotPeak=${state.slotPeak} activePeak=${state.activePeak} reports=${state.reports} " +
                "layout=[${descriptor?.describeInputs() ?: "unknown"}]",
        )
    }

    /**
     * 仅在描述符明确声明编号时识别首字节。
     * @param descriptor 当前输入设备的结构摘要。
     * @param report 本次输入报告，不保存载荷。
     * @return 合法声明的编号、无编号none或无法确认的unknown。
     */
    private fun reportId(
        descriptor: TouchDescriptorSummary?,
        report: ByteArray,
    ): String {
        if (descriptor == null) return "unknown"
        if (descriptor.reportIds.isEmpty()) return "none"
        val id = report.firstOrNull()?.toInt()?.and(UNSIGNED_BYTE_MASK)
        return if (id != null && id in VALID_REPORT_IDS && id in descriptor.reportIds) id.toString() else "unknown"
    }
}
