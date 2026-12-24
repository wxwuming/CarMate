/** 在独立采集进程保留有界的音量生命周期事实，供应用重开后只读导出。 */
package com.wxwuming.carmate.shizuku.diagnostics

/**
 * 不依赖应用进程存活的内存诊断，不读取或保存媒体内容。
 * @constructor 创建当前独立进程的空记录。
 * @param nowMillis 当前系统uptime，单位毫秒。
 */
internal class MainAudioDiagnostics(
    /** 独立进程的单调时钟，用于区分旧记录与当前导出。 */
    private val nowMillis: () -> Long,
) {
    /** 最近固定事件，进程消失后不假定历史仍然存在。 */
    private val events = ArrayDeque<String>()

    /** 当前独立进程观察到的打开尝试数。 */
    private var attempts = 0L

    /** 已成功静音并启动采集的次数。 */
    private var starts = 0L

    /** 已完成收尾或打开回滚的次数。 */
    private var ends = 0L

    /** 恢复或回读失败次数，不把失败写成成功。 */
    private var restoreFailures = 0L

    /** 最后一次记录对应的uptime，单位毫秒。 */
    private var lastEventAt: Long? = null

    /** 是否有已经开始、尚未收尾的采集。 */
    private var active = false

    /** 记录一次打开尝试，无入参、无返回值。 */
    @Synchronized
    fun opening() {
        attempts++
        append("event=opening attempt=$attempts")
    }

    /**
     * 记录已确认启动时的音量对照。
     * @param volumeBeforeMute 静音前读取的媒体音量索引，不能读取时为null。
     * @param volumeAfterMute 静音成功后读取的媒体音量索引，不能读取时为null。
     * @return 无返回值。
     */
    @Synchronized
    fun started(
        volumeBeforeMute: Int?,
        volumeAfterMute: Int?,
    ) {
        require((volumeBeforeMute == null || volumeBeforeMute >= 0) && (volumeAfterMute == null || volumeAfterMute >= 0)) {
            "Invalid audio diagnostic volume"
        }
        starts++
        active = true
        append("event=started attempt=$attempts volumeBefore=${volumeBeforeMute ?: UNKNOWN} volumeAfter=${volumeAfterMute ?: UNKNOWN}")
    }

    /**
     * 记录实际收尾结果，不改变恢复决策。
     * @param reason 已声明的固定收尾原因。
     * @param restoreOk 租约恢复是否确认成功；没有取得音量租约时为null。
     * @param volumeAfter 收尾后的媒体音量索引；无法读取时为null。
     * @return 无返回值。
     */
    @Synchronized
    fun ended(
        reason: String,
        restoreOk: Boolean?,
        volumeAfter: Int?,
    ) {
        require(reason in MainAudioCloseReason.ALL) { "Unknown main audio close reason" }
        require(volumeAfter == null || volumeAfter >= 0) { "Invalid audio diagnostic volume" }
        ends++
        if (restoreOk == false) restoreFailures++
        active = false
        append("event=ended attempt=$attempts reason=$reason restoreOk=${restoreOk ?: UNKNOWN} volumeAfter=${volumeAfter ?: UNKNOWN}")
    }

    /** 返回当前独立进程的固定字段快照，无入参；不包含设备、应用、媒体或配对身份。 */
    @Synchronized
    fun snapshot(): String {
        val age = lastEventAt?.let { (nowMillis() - it).coerceAtLeast(0L) }
        return "schema=1 scope=current_shell_process active=$active attempts=$attempts starts=$starts ends=$ends " +
            "restoreFailures=$restoreFailures lastEventAgeMs=${age ?: UNKNOWN} events=[${events.joinToString(" | ")}]"
    }

    /**
     * 保留最近的少量固定事件。
     * @param event 由本类构造的固定字段事件。
     * @return 无返回值。
     */
    private fun append(event: String) {
        lastEventAt = nowMillis()
        events.addLast("uptimeMs=$lastEventAt $event")
        while (events.size > HISTORY_LIMIT) events.removeFirst()
    }

    companion object {
        /** 最多保留的生命周期事件数量，单位条，避免报告随运行时长增长。 */
        internal const val HISTORY_LIMIT = 8

        /** 未取得租约、读数或测量时的固定标记。 */
        private const val UNKNOWN = "unknown"
    }
}
