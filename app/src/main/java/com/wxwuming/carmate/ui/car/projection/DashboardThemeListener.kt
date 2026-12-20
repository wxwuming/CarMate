/** 按监听身份清理当前页面主题回调，避免旧 Activity 销毁影响替换页面。 */
package com.wxwuming.carmate.ui.car.projection

/**
 * 仅保存当前页面的一个主题监听，与同步触摸显示锁无关。
 * @constructor 创建尚无页面监听的发布器，无入参。
 */
internal class DashboardThemeListener {
    /** 当前拥有主题通知的页面回调。 */
    private val current = DashboardPageOwnership<() -> Unit>()

    /**
     * 注册或替换当前页面。
     * @param listener 新页面的监听身份。
     * @return 无返回值。
     */
    fun set(listener: () -> Unit) = current.claim(listener, listener)

    /**
     * 仅移除仍属于调用页面的监听。
     * @param expected 页面之前注册的同一个回调实例。
     * @return 是否移除了当前监听。
     */
    fun clear(expected: () -> Unit): Boolean = current.release(expected)

    /** 连接最终结束时清除所有页面引用，无入参、无返回值。 */
    fun close() = current.clear()

    /** 发布一次主题刷新，无入参、无返回值；具体 UI 调度由监听处理。 */
    fun refresh() {
        current.value?.invoke()
    }
}
