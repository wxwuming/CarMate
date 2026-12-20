/** 提供不延长对象生命周期的引用身份去重集合；调用方负责串行访问。 */
package com.wxwuming.carmate.util

import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference

/**
 * 按对象引用身份去重，已回收对象不会留下强引用墓碑。
 * @constructor 创建空集合，无入参。
 */
internal class WeakIdentitySet<T : Any> {
    /**
     * 以对象身份哈希索引的弱引用。
     * @constructor 创建存储或查询使用的弱引用。
     * @param value 要按引用身份核对的对象。
     * @param queue 回收队列；临时查询引用为空。
     */
    private class IdentityReference<T : Any>(
        value: T,
        queue: ReferenceQueue<T>?,
    ) : WeakReference<T>(value, queue) {
        /** 对象被回收后仍保持不变的身份哈希。 */
        private val identityHash = System.identityHashCode(value)

        /** 返回稳定身份哈希，无入参，返回整数哈希。 */
        override fun hashCode(): Int = identityHash

        /**
         * 比较仍存活的引用身份，两个已清除引用不互认。
         * @param other 需要比较的集合键。
         * @return 同一引用键或同一存活对象时为 true。
         */
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is IdentityReference<*>) return false
            val value = get() ?: return false
            return value === other.get()
        }
    }

    /** 收集已回收引用，避免索引本身持续积累。 */
    private val queue = ReferenceQueue<T>()

    /** 只持有弱引用，不持有被去重对象。 */
    private val entries = mutableSetOf<IdentityReference<T>>()

    /**
     * 增加尚未记录的存活对象。
     * @param value 需要去重的对象。
     * @return 首次加入时为 true。
     */
    fun add(value: T): Boolean {
        drain()
        return entries.add(IdentityReference(value, queue))
    }

    /**
     * 查询当前对象是否已经记录。
     * @param value 需要核对的对象。
     * @return 同一存活对象已记录时为 true。
     */
    operator fun contains(value: T): Boolean {
        drain()
        return entries.contains(IdentityReference(value, null))
    }

    /** 处理回收队列，不保留已经失效的引用键，无入参、无返回值。 */
    private fun drain() {
        while (true) {
            val removed = queue.poll() ?: return
            entries.removeAll { it === removed }
        }
    }
}
