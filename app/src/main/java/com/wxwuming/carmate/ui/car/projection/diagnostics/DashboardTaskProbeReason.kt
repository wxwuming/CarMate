/** 固定的自绘页面归属观察触发点，不接收用户文本作为诊断原因。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

/** 后台任务归属观察的固定触发原因。 */
internal object DashboardTaskProbeReason {
    /** 地图启动或同屏复用后的可见性观察。 */
    const val MAP_CHECK = "map_check"

    /** 地图返回后的可见性观察。 */
    const val BACK_CHECK = "back_check"

    /** 自绘页面进入可见生命周期。 */
    const val PAGE_STARTED = "page_started"

    /** 自绘页面停止，可能被其他任务覆盖。 */
    const val PAGE_STOPPED = "page_stopped"

    /** 自绘窗口失去焦点，用于捕获后续地图页面覆盖的自然事件。 */
    const val FOCUS_LOST = "focus_lost"

    /** 全部允许输出的固定原因，阻止调用方误传用户文本。 */
    val ALL = setOf(MAP_CHECK, BACK_CHECK, PAGE_STARTED, PAGE_STOPPED, FOCUS_LOST)
}
