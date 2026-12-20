/** 验证资源去重使用弱身份记录，既不混淆值相等对象，也不强持有已释放资源。 */
package com.wxwuming.carmate.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

/** 弱身份集合回归。 */
class WeakIdentitySetTest {
    /** 值相同但引用不同的对象仍分别登记，活着的重复引用不重复登记，无入参、无返回值。 */
    @Test
    fun valueEqualityDoesNotMergeIndependentResources() {
        val first = String(charArrayOf('a'))
        val second = String(charArrayOf('a'))
        val entries = WeakIdentitySet<String>()
        assertTrue(first == second && first !== second)
        assertTrue(entries.add(first))
        assertTrue(entries.add(second))
        assertFalse(entries.add(first))
        assertTrue(first in entries && second in entries)
    }

    /** 模拟虚拟机清除弱引用并进入队列，索引随后被移除，不依赖不确定的 System.gc，无入参、无返回值。 */
    @Test
    fun collectedResourceKeysArePrunedWithoutStrongTombstones() {
        val target = Any()
        val entries = WeakIdentitySet<Any>()
        entries.add(target)
        val field = WeakIdentitySet::class.java.getDeclaredField("entries").apply { isAccessible = true }
        val keys = field.get(entries) as Set<*>
        val reference = keys.single() as WeakReference<*>
        assertTrue(reference.get() === target)
        reference.clear()
        reference.enqueue()
        assertFalse(target in entries)
        assertTrue(keys.isEmpty())
        assertTrue(entries.add(target))
    }
}
