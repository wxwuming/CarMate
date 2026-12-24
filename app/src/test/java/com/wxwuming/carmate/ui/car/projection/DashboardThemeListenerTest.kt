/** 验证页面主题监听按身份替换与清理，旧页面不得解绑新页面。 */
package com.wxwuming.carmate.ui.car.projection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 主题监听生命周期回归。 */
class DashboardThemeListenerTest {
    /** 旧页面销毁后替换页面仍可刷新主题，无入参、无返回值。 */
    @Test
    fun destroyingTheOldPageCannotClearItsReplacement() {
        val listener = DashboardThemeListener()
        val updates = mutableListOf<String>()
        val old: () -> Unit = { updates += "old" }
        val replacement: () -> Unit = { updates += "replacement" }
        listener.set(old)
        listener.set(replacement)
        assertFalse(listener.clear(old))
        listener.refresh()
        assertEquals(listOf("replacement"), updates)
    }

    /** 当前页面可明确解绑自己，之后刷新不再触发，无入参、无返回值。 */
    @Test
    fun theCurrentPageCanRemoveItsOwnListener() {
        val listener = DashboardThemeListener()
        var updates = 0
        val current: () -> Unit = { updates++ }
        listener.set(current)
        assertTrue(listener.clear(current))
        listener.refresh()
        assertEquals(0, updates)
    }

    /** 最终关闭清除页面引用，重复关闭安全，无入参、无返回值。 */
    @Test
    fun closingTheProjectionClearsAllPageReferences() {
        val listener = DashboardThemeListener()
        var updates = 0
        listener.set { updates++ }
        listener.close()
        listener.close()
        listener.refresh()
        assertEquals(0, updates)
    }
}
