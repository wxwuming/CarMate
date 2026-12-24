/** 保存一次地图返回后的有界可见性观察，不承担按键注入。 */
package com.wxwuming.carmate.ui.car.projection

/**
 * 返回操作及其剩余观察次数。
 * @constructor 创建当前显示屏的返回观察。
 * @param display 返回操作所属的应用显示屏。
 * @param onEmpty 地图已退出后通知页面的回调。
 * @param canAct 本次返回请求是否仍属于当前页面操作。
 * @param remaining 剩余观察次数，必须为正。
 */
internal data class DashboardBackProbe(
    /** 当前返回操作的显示屏身份。 */
    val display: DashboardDisplayState,
    /** 地图退出后的页面回调。 */
    val onEmpty: () -> Unit,
    /** 线程安全的返回有效性检查，不在工作线程操作页面。 */
    val canAct: () -> Boolean,
    /** 尚可执行的观察次数。 */
    val remaining: Int = DEFAULT_ATTEMPTS,
) {
    init {
        require(remaining > 0) { "Dashboard back probes must have a positive attempt count" }
    }

    private companion object {
        /** 返回键之后最多观察两次，避免不断查询或强制关闭地图。 */
        const val DEFAULT_ATTEMPTS = 2
    }
}
