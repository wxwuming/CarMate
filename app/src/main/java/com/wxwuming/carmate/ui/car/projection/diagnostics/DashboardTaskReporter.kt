/** 对归属事实去重输出，不输出原始任务列表、应用包名或任意用户内容。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

/**
 * 应用工作队列内的脱敏归属诊断。
 * @constructor 关联当前会话日志入口。
 * @param log 接收固定字段日志的回调。
 */
internal class DashboardTaskReporter(
    /** 当前会话异步日志入口。 */
    private val log: (String) -> Unit,
) {
    /** 最近一次已输出事实，防止稳定焦点/返回事件重复刷屏。 */
    private var lastState: String? = null

    /**
     * 记录首次或变化的显示归属。
     * @param sample 从任务快照提取的非身份事实。
     * @return 是否实际写入一条诊断。
     */
    fun report(sample: DashboardTaskSample): Boolean {
        val state =
            "reason=${sample.reason} dashboardDisplay=${sample.dashboardDisplayId} appDisplay=${sample.appDisplayId ?: NONE} " +
                "readOk=${sample.readSucceeded} dashboardVisible=${sample.dashboardVisible ?: UNKNOWN} " +
                "appOnTarget=${sample.appOnTarget ?: UNKNOWN} appOnDashboard=${sample.appOnDashboard ?: UNKNOWN} " +
                "appOnPhone=${sample.appOnPhone ?: UNKNOWN}"
        if (state == lastState) return false
        lastState = state
        log("DASHBOARD: TASK $state")
        return true
    }

    private companion object {
        /** 应用屏尚不存在的固定标记。 */
        const val NONE = "none"

        /** 无法从系统输出确定可见性时的固定标记。 */
        const val UNKNOWN = "unknown"
    }
}
