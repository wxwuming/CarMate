/** 对地图启动的排队副作用和完成回调统一核对有效性，避免过期请求继续改变页面。 */
package com.wxwuming.carmate.ui.car.projection

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 一次后台应用操作及其最多一次完成通知。
 * @constructor 关联当前页面的线程安全有效性检查。
 * @param canRun 会话未关闭且页面请求尚未失效时返回 true。
 * @param completed 最终结果回调，可能在工作线程或关闭路径调用。
 */
internal class DashboardAppOperation(
    /** 当前请求的有效性，不读取或修改 Activity UI。 */
    private val canRun: () -> Boolean,
    /** 由调用方切回 UI 线程的完成通知。 */
    private val completed: (Boolean) -> Unit,
) {
    /** 已发出最终通知后，任何迟到检查均不得再次继续。 */
    private val finished = AtomicBoolean(false)

    /**
     * 在创建显示屏、停止地图或启动页面等副作用前核对有效性。
     * 无入参。
     * @return 当前操作是否可以继续；取消时以 false 结束一次。
     */
    fun proceed(): Boolean {
        if (finished.get()) return false
        if (canRun()) return true
        complete(false)
        return false
    }

    /**
     * 最多一次交付结果，过期成功会改为取消结果。
     * @param success 底层操作报告的成功状态。
     * @return 无返回值。
     */
    fun complete(success: Boolean) {
        if (finished.compareAndSet(false, true)) completed(success && canRun())
    }
}
