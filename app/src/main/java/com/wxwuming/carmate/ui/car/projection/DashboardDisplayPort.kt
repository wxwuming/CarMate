/** 隔离应用屏生命周期与具体 Android Surface/Binder 操作，支持真实状态机的离线回归。 */
package com.wxwuming.carmate.ui.car.projection

/** 应用显示屏的资源操作端口；T 是具体显示目标，不承担页面状态或任务启动。 */
internal interface DashboardDisplayPort<T : Any> {
    /**
     * 创建最终移除时销毁内容的会话专属显示屏。
     * @param target 初次绑定的显示目标。
     * @param size 初始屏幕配置。
     * @return 正数显示屏 ID；失败可返回非正数或抛出异常。
     */
    fun create(
        target: T,
        size: DashboardDisplaySize,
    ): Int

    /**
     * 原地调整显示屏及当前目标缓冲区。
     * @param id 已有显示屏 ID。
     * @param target 当前目标；临时解绑时为空。
     * @param size 要应用的完整屏幕配置。
     * @return 是否成功；失败应保留原屏幕和原配置。
     */
    fun resize(
        id: Int,
        target: T?,
        size: DashboardDisplaySize,
    ): Boolean

    /**
     * 替换或临时解绑显示目标，不移除显示屏及其任务。
     * @param id 已有显示屏 ID。
     * @param target 新目标；为空表示临时解绑。
     * @param size 当前已生效的屏幕配置。
     * @return 是否成功；失败保留原绑定。
     */
    fun bind(
        id: Int,
        target: T?,
        size: DashboardDisplaySize,
    ): Boolean

    /**
     * 最终销毁本会话的显示屏及其内容。
     * @param id 本会话拥有的显示屏 ID。
     * @return 是否成功释放。
     */
    fun release(id: Int): Boolean

    /**
     * 释放已由视图移交、且显示屏不再使用的目标。
     * @param target 可以最终释放的目标。
     * @return 无返回值。
     */
    fun disposeTarget(target: T)
}
