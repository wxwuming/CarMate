/** 合并排队中的相同任务观察并限制生命周期事件采样频率，避免诊断挤占应用工作队列。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

/**
 * 页面事件触发的轻量诊断入口门控，不影响启动/返回所需的可见性核对。
 * @constructor 关联单调时钟。
 * @param nowMillis 当前开机后的毫秒数，测试可注入确定性时钟。
 */
internal class DashboardTaskProbeGate(
    /** 用于限制相同触发原因的提交频率，不记录绝对时间。 */
    private val nowMillis: () -> Long,
) {
    /** 尚在排队或执行中的固定观察原因。 */
    private val pending = mutableSetOf<String>()

    /** 各个固定原因最近一次提交时刻，单位毫秒。 */
    private val submittedAt = mutableMapOf<String, Long>()

    /**
     * 核对是否可提交一次自然页面事件观察。
     * @param reason 固定触发原因。
     * @return 没有同类在途观察且限频窗口已过时为 true。
     */
    @Synchronized
    fun request(reason: String): Boolean {
        require(reason in DashboardTaskProbeReason.ALL) { "Unknown dashboard task probe reason" }
        if (reason in pending) return false
        val now = nowMillis()
        val previous = submittedAt[reason]
        if (previous != null && now >= previous && now - previous < MIN_INTERVAL_MS) return false
        pending += reason
        submittedAt[reason] = now
        return true
    }

    /**
     * 释放在途观察标记，包括执行失败与队列拒绝。
     * @param reason 已提交的固定触发原因。
     * @return 无返回值。
     */
    @Synchronized
    fun complete(reason: String) {
        pending.remove(reason)
    }

    private companion object {
        /** 同一生命周期触发原因最短采样间隔，单位毫秒。 */
        const val MIN_INTERVAL_MS = 1_000L
    }
}
