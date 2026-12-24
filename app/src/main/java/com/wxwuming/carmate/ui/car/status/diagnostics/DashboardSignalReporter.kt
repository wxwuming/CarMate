/** 对系统与展示格数输出限频诊断，保留变化及周期心跳，避免轮询刷满日志。 */
package com.wxwuming.carmate.ui.car.status.diagnostics

/**
 * 单个订阅观察周期的信号诊断输出器，不访问电话服务或磁盘。
 * @constructor 创建尚未输出采样的诊断器。
 * @param log 接收固定字段诊断行的日志回调。
 */
internal class DashboardSignalReporter(
    /** 将固定字段交给页面的异步日志入口。 */
    private val log: (String) -> Unit,
) {
    /** 上一次采样的状态摘要；不包含年龄和来源，避免相同读数刷屏。 */
    private var lastState: String? = null

    /** 上一次输出时刻，单位为开机后的毫秒。 */
    private var lastReportedAtMillis: Long? = null

    /**
     * 首次、事实变化或心跳到期时输出测量与展示对照。
     * @param sample 本次系统和展示的非身份采样。
     * @param nowMillis 当前开机后的毫秒数，与系统测量采用相同时间基准。
     * @return 本次确实输出日志时为 true；限频跳过时为 false。
     */
    fun report(
        sample: DashboardSignalSample,
        nowMillis: Long,
    ): Boolean {
        require(nowMillis >= 0L) { "Signal diagnostic clock must not be negative" }
        val state =
            "slot=${sample.slot + SLOT_DISPLAY_OFFSET} systemLevel=${sample.systemLevel ?: UNKNOWN} " +
                "displayedLevel=${sample.displayedLevel ?: UNKNOWN} signalRegistered=${sample.signalRegistered} " +
                "displayRegistered=${sample.displayRegistered} " +
                "lteLevels=${levels(sample.lteLevels)} nrLevels=${levels(sample.nrLevels)} systemUiLevel=${sample.systemUiLevel ?: UNKNOWN}"
        val previousAt = lastReportedAtMillis
        val heartbeatDue = previousAt == null || nowMillis < previousAt || nowMillis - previousAt >= HEARTBEAT_MILLIS
        if (state == lastState && !heartbeatDue) return false
        val age = sample.measuredAtMillis?.takeIf { it <= nowMillis }?.let { nowMillis - it }
        val source = if (sample.fromCallback) CALLBACK_SOURCE else POLL_SOURCE
        log("sample $state source=$source sampleAgeMs=${age ?: UNKNOWN}")
        lastState = state
        lastReportedAtMillis = nowMillis
        return true
    }

    /**
     * 格式化数值分量，排序后避免系统返回顺序变化导致重复日志。
     * @param values 当前测量中的同类无线分量格数。
     * @return 逗号分隔的格数；没有分量时为固定 none 标记。
     */
    private fun levels(values: List<Int>): String = values.sorted().joinToString(",").ifEmpty { NONE }

    private companion object {
        /** 稳定状态的诊断心跳间隔，单位毫秒。 */
        const val HEARTBEAT_MILLIS = 60_000L

        /** 系统卡槽从零开始，面向用户的诊断卡槽从一开始。 */
        const val SLOT_DISPLAY_OFFSET = 1

        /** 未知测量或年龄的固定标记。 */
        const val UNKNOWN = "unknown"

        /** 本次系统测量没有相应无线分量的固定标记。 */
        const val NONE = "none"

        /** 系统信号回调的固定来源标签。 */
        const val CALLBACK_SOURCE = "callback"

        /** 周期读取的固定来源标签。 */
        const val POLL_SOURCE = "poll"
    }
}
