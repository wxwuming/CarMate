/** 按页面身份原子发布与清理共享值，供输入区域和主题监听复用，避免旧页面污染新页面。 */
package com.wxwuming.carmate.ui.car.projection

import java.util.concurrent.atomic.AtomicReference

/**
 * 一个投影中最近页面拥有的共享值，不等待同步输入的显示锁。
 * @constructor 创建没有页面所有者的共享槽，无入参。
 */
internal class DashboardPageOwnership<T : Any> {
    /**
     * 同时发布所有者与值的不可变快照。
     * @constructor 保存单次发布的归属。
     * @param owner 页面唯一身份，按引用比较。
     * @param value 该页面发布的值，未知或暂停时为空。
     */
    private class Entry<T>(
        /** 页面唯一身份。 */
        val owner: Any,
        /** 页面当前发布的值。 */
        val value: T?,
    )

    /** 当前页面及其共享值的原子快照。 */
    private val current = AtomicReference<Entry<T>?>(null)

    /** 当前有效页面的值；没有所有者或暂停时为空。 */
    val value: T? get() = current.get()?.value

    /**
     * 由新页面明确接管共享槽。
     * @param owner 新页面的唯一身份。
     * @param value 接管时发布的初始值。
     * @return 无返回值。
     */
    fun claim(
        owner: Any,
        value: T? = null,
    ) = current.set(Entry(owner, value))

    /**
     * 核对调用方是否仍拥有当前页面状态。
     * @param owner 需要核对的页面身份。
     * @return 是否匹配当前所有者。
     */
    fun owns(owner: Any): Boolean = current.get()?.owner === owner

    /**
     * 仅在调用页面仍为所有者时更新值。
     * @param owner 发出更新的页面身份。
     * @param value 新值，暂停输入时可为空。
     * @return 是否完成更新；迟到的旧页面返回 false。
     */
    fun update(
        owner: Any,
        value: T?,
    ): Boolean {
        while (true) {
            val previous = current.get() ?: return false
            if (previous.owner !== owner) return false
            if (current.compareAndSet(previous, Entry(owner, value))) return true
        }
    }

    /**
     * 仅由当前页面释放共享槽。
     * @param owner 准备退出的页面身份。
     * @return 是否完成释放；旧页面不能释放新页面。
     */
    fun release(owner: Any): Boolean {
        while (true) {
            val previous = current.get() ?: return false
            if (previous.owner !== owner) return false
            if (current.compareAndSet(previous, null)) return true
        }
    }

    /** 在投影终结时清空共享状态，无入参、无返回值。 */
    fun clear() = current.set(null)
}
