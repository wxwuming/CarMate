/** 验证车屏尺寸和大字号下的布局边界，防止控制栏或音乐操作被裁切。 */
package com.wxwuming.carmate.ui.car.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 自绘车屏的响应式布局回归。 */
class DashboardLayoutPolicyTest {
    /** 常见宽屏保留音乐侧栏，窄屏和矮屏采用可滚动主页，无入参、无返回值。 */
    @Test
    fun respondsToAvailableWidthAndHeight() {
        assertEquals(240, DashboardLayoutPolicy.resolve(800, 480, 1f).musicWidthDp)
        assertNull(DashboardLayoutPolicy.resolve(640, 360, 1f).musicWidthDp)
        assertNull(DashboardLayoutPolicy.resolve(1280, 320, 1f).musicWidthDp)
        assertNull(DashboardLayoutPolicy.resolve(755, 480, 1f).musicWidthDp)
        assertEquals(240, DashboardLayoutPolicy.resolve(756, 480, 1f).musicWidthDp)
    }

    /** 大字号不能靠压缩控件保留侧栏，无入参、无返回值。 */
    @Test
    fun reservesSpaceForLargerText() {
        assertNull(DashboardLayoutPolicy.resolve(800, 480, 1.5f).musicWidthDp)
        assertEquals(144, DashboardLayoutPolicy.resolve(800, 480, 1.5f).dockWidthDp)
        assertEquals(312, DashboardLayoutPolicy.resolve(1024, 600, 1.3f).musicWidthDp)
    }

    /** 非法字号应显式失败，无入参、无返回值。 */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidFontScale() {
        DashboardLayoutPolicy.resolve(800, 480, Float.NaN)
    }
}
