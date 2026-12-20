/** 对多指输入只记录触点数量变化与取消结果，避免拖动时逐帧写日志。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

import com.wxwuming.carmate.input.TouchGesture

/** 地图触摸取消诊断允许的固定原因，不接收任意用户文本。 */
internal object DashboardTouchCancelReason {
    /** 本帧包含重复或越界触点槽。 */
    const val INVALID_REPORT = "invalid_report"

    /** 页面代次或输入服务已改变。 */
    const val STALE_CONTEXT = "stale_context"

    /** 页面或输入区域发布了新的归属。 */
    const val REGION_CHANGED = "region_changed"

    /** 让屏、显示释放或主动取消。 */
    const val EXPLICIT_RELEASE = "explicit_release"

    /** 整帧输入没有得到系统确认。 */
    const val REJECTED = "rejected"

    /** 允许写入诊断的原因集合。 */
    val ALL = setOf(INVALID_REPORT, STALE_CONTEXT, REGION_CHANGED, EXPLICIT_RELEASE, REJECTED)
}

/**
 * 一次投影内的输入计数与变化去重，不保存触点坐标、地图应用或手势内容。
 * @constructor 关联现有异步诊断入口。
 * @param log 接收固定字段日志的回调。
 */
internal class DashboardTouchReporter(
    /** 将少量固定事件交给已有后台文件日志。 */
    private val log: (String) -> Unit,
) {
    /** 收到的完整触点帧数，不代表车机界面已响应。 */
    private var frames = 0L

    /** 当前原始输入中仍按下的触点数。 */
    private var observed = 0

    /** 当前投影实际收到的最大同时按下触点数。 */
    private var observedPeak = 0

    /** 最近已输出的路由事实，排除逐帧增长的计数。 */
    private var lastRoute: String? = null

    /**
     * 观察来自HID整帧的活动触点数，仅峰值增加时输出。
     * @param count 尚未按区域过滤的实际按下触点数。
     * @return 无返回值。
     */
    fun observed(count: Int) {
        require(count in 0..TouchGesture.MAX_POINTERS) { "Invalid observed touch count" }
        frames++
        observed = count
        if (count > observedPeak) {
            observedPeak = count
            log("DASHBOARD: TOUCH observedPeak=$observedPeak frames=$frames")
        }
    }

    /**
     * 输出本次路由变化，稳定拖动不重复输出。
     * @param displayId 本会话目标显示屏ID，不是设备身份。
     * @param routed 区域过滤后的活动触点数。
     * @param accepted 整帧调用是否得到系统确认，不代表地图缩放已发生。
     * @return 无返回值。
     */
    fun routed(
        displayId: Int,
        routed: Int,
        accepted: Boolean,
    ) {
        require(displayId > 0 && routed in 0..observed) { "Invalid routed touch facts" }
        val state = "display=$displayId active=$observed routed=$routed accepted=$accepted"
        if (state == lastRoute) return
        lastRoute = state
        log("DASHBOARD: TOUCH $state observedPeak=$observedPeak frames=$frames")
    }

    /**
     * 输出一次实际手势取消结果，不保存位置或指针身份。
     * @param reason 固定取消原因。
     * @param displayId 被取消的本会话显示屏。
     * @param confirmed 系统是否确认取消。
     * @return 无返回值。
     */
    fun cancelled(
        reason: String,
        displayId: Int,
        confirmed: Boolean,
    ) {
        require(reason in DashboardTouchCancelReason.ALL && displayId > 0) { "Invalid touch cancellation facts" }
        log("DASHBOARD: TOUCH cancel reason=$reason display=$displayId confirmed=$confirmed observedPeak=$observedPeak frames=$frames")
        lastRoute = null
    }
}
