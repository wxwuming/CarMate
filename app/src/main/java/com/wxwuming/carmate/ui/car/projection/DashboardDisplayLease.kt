/** 管理地图显示屏的临时解绑、重绑和最终释放；由投影的显示锁串行调用。 */
package com.wxwuming.carmate.ui.car.projection

import com.wxwuming.carmate.util.WeakIdentitySet
import java.util.Collections
import java.util.IdentityHashMap

/**
 * 一个 CarPlay 会话只创建一个应用显示屏，纹理变化不迁移导航任务。
 * @constructor 创建尚未绑定显示屏的生命周期。
 * @param port 底层显示资源操作，不包含 Activity 或应用启动。
 */
internal class DashboardDisplayLease<T : Any>(
    /** 创建、绑定和释放显示资源的端口。 */
    private val port: DashboardDisplayPort<T>,
) : AutoCloseable {
    /** 当前生效的显示屏快照；允许工作队列读取最新身份。 */
    @Volatile
    var current: DashboardDisplayState? = null
        private set

    /** 当前仍被显示屏使用的目标，临时解绑后为空。 */
    @Volatile
    var target: T? = null
        private set

    /** 已终结的生命周期不得再次创建显示屏。 */
    private var closed = false

    /** 已收到销毁通知但尚未成功解绑的目标，延后到替换或最终关闭时释放。 */
    private val pendingRetirements = Collections.newSetFromMap(IdentityHashMap<T, Boolean>())

    /** 弱身份去重不会将已释放纹理及其旧页面保留到整轮连接结束。 */
    private val disposedTargets = WeakIdentitySet<T>()

    /**
     * 绑定初始或替换目标，保留已有显示屏身份与导航任务。
     * @param nextTarget 当前视图提供的有效目标。
     * @param size 新视图需要的屏幕配置。
     * @return 已生效的显示屏快照；失败显式抛出错误，不悄悄销毁任务重建。
     */
    fun attach(
        nextTarget: T,
        size: DashboardDisplaySize,
    ): DashboardDisplayState {
        check(!closed) { "Dashboard application display already closed" }
        check(nextTarget !in disposedTargets && nextTarget !in pendingRetirements) { "Dashboard target already retired" }
        val previous = current
        if (previous == null) {
            val created = DashboardDisplayState(port.create(nextTarget, size), size)
            current = created
            target = nextTarget
            return created
        }
        if (previous.size != size) resizeCurrent(size)
        val active = checkNotNull(current)
        if (target !== nextTarget) {
            check(port.bind(active.id, nextTarget, active.size)) { "Could not rebind the dashboard application display" }
            target = nextTarget
            disposePendingTargets()
        }
        return active
    }

    /**
     * 调整仍属于当前视图的显示屏，过期通知不会创建或修改其他屏幕。
     * @param expectedTarget 尺寸回调对应的目标。
     * @param size 要应用的屏幕配置。
     * @return 是否属于当前绑定；底层调整失败显式抛错。
     */
    fun resize(
        expectedTarget: T,
        size: DashboardDisplaySize,
    ): Boolean {
        if (closed || target !== expectedTarget || current == null) return false
        if (current?.size != size) resizeCurrent(size)
        return true
    }

    /**
     * 在目标退出视图后临时解绑并释放目标，保持显示屏及导航任务。
     * @param expectedTarget 视图已经移交释放责任的目标。
     * @return 是否解绑了当前绑定；迟到通知只释放其自身目标。
     */
    fun retire(expectedTarget: T): Boolean {
        if (expectedTarget in disposedTargets) return false
        val active = current
        if (!closed && target === expectedTarget && active != null) {
            pendingRetirements += expectedTarget
            check(port.bind(active.id, null, active.size)) { "Could not detach the dashboard application display" }
            target = null
            disposePendingTargets()
            return true
        }
        disposeTarget(expectedTarget)
        return false
    }

    /**
     * 原地调整当前显示屏并在成功后发布新配置。
     * @param size 新的像素尺寸和密度。
     * @return 无返回值；失败保留已有身份与配置。
     */
    private fun resizeCurrent(size: DashboardDisplaySize) {
        val active = checkNotNull(current)
        check(port.resize(active.id, target, size)) { "Could not resize the dashboard application display" }
        current = DashboardDisplayState(active.id, size)
    }

    /** 释放已不再绑定的延后目标，无入参、无返回值。 */
    private fun disposePendingTargets() {
        val ready = pendingRetirements.filter { it !== target }
        for (retired in ready) {
            disposeTarget(retired)
            pendingRetirements.remove(retired)
        }
    }

    /**
     * 最多一次移交目标释放，重复回调不重复操作底层资源。
     * @param retired 已不再使用的显示目标。
     * @return 无返回值。
     */
    private fun disposeTarget(retired: T) {
        if (disposedTargets.add(retired)) port.disposeTarget(retired)
    }

    /** 最终释放会话显示屏和延后目标，无入参、无返回值；重复调用幂等。 */
    override fun close() {
        if (closed) return
        closed = true
        val active = current
        current = null
        target = null
        try {
            if (active != null) check(port.release(active.id)) { "Could not release the dashboard application display" }
        } finally {
            disposePendingTargets()
        }
    }
}
