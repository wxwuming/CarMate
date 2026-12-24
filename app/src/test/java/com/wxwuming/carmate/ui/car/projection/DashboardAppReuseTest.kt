/** 回归未知可见性只允许复用已实际启动的应用，空显示屏不得被假报为已打开地图。 */
package com.wxwuming.carmate.ui.car.projection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 应用屏复用记忆边界回归。 */
class DashboardAppReuseTest {
    /** 创建显示屏后取消、尚未启动地图，恢复查询失败时仍需启动，无入参、无返回值。 */
    @Test
    fun anEmptyDisplayIsNotReusableWhenVisibilityIsUnknown() {
        val reuse = DashboardAppReuse()
        assertFalse(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
    }

    /** 正常已启动地图遇到查询失败时不破坏导航状态，无入参、无返回值。 */
    @Test
    fun anAlreadyStartedMapCanBeConservativelyReusedOnTheSameDisplay() {
        val reuse = DashboardAppReuse()
        reuse.started(APP_DISPLAY, MAP_PACKAGE)
        assertTrue(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
        assertFalse(reuse.canReuse(OTHER_DISPLAY, MAP_PACKAGE, null))
        assertFalse(reuse.canReuse(APP_DISPLAY, "com.autonavi.minimap", null))
    }

    /** 明确已退出后不能继续沿用旧启动记忆，无入参、无返回值。 */
    @Test
    fun explicitAbsenceInvalidatesTheRememberedLaunch() {
        val reuse = DashboardAppReuse()
        reuse.started(APP_DISPLAY, MAP_PACKAGE)
        assertFalse(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, false))
        assertFalse(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
    }

    /** 系统明确可见时可以接管复用记录，无入参、无返回值。 */
    @Test
    fun explicitVisibilityCanEstablishAReuseRecord() {
        val reuse = DashboardAppReuse()
        assertTrue(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, true))
        assertTrue(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
    }

    /** 返回确认无任务后，页面重建遇到 unknown 必须重新启动，无入参、无返回值。 */
    @Test
    fun returningToHomeInvalidatesReuseBeforeARecreatedPageQueriesVisibility() {
        val reuse = DashboardAppReuse()
        reuse.started(APP_DISPLAY, MAP_PACKAGE)
        reuse.forget(APP_DISPLAY)
        assertFalse(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
        reuse.started(APP_DISPLAY, MAP_PACKAGE)
        reuse.forget(APP_DISPLAY, MAP_PACKAGE)
        assertFalse(reuse.canReuse(APP_DISPLAY, MAP_PACKAGE, null))
    }

    private companion object {
        /** 测试中应用屏的有效 ID。 */
        const val APP_DISPLAY = 72

        /** 另一显示屏的 ID，用于防止跨屏复用。 */
        const val OTHER_DISPLAY = 74

        /** 用户确认出现全屏的目标地图包名。 */
        const val MAP_PACKAGE = "com.baidu.BaiduMap"
    }
}
