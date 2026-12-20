/** Android 原生 View 的侧栏测量与渲染回归；测试状态不代表用户手机当前数值。 */
package com.wxwuming.carmate.ui.car.view

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.ScrollView
import android.widget.TextClock
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.car.layout.DashboardLayoutPolicy
import com.wxwuming.carmate.ui.car.status.DashboardSimSignal
import com.wxwuming.carmate.ui.car.status.DashboardStatus
import com.wxwuming.carmate.ui.car.testing.DashboardViewTestSurface
import com.wxwuming.carmate.ui.car.testing.descendants
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 测量实际产品侧栏，默认无参创建。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardDockMeasurementTest {
    /** 时间与状态始终置顶，矮屏仅操作区滚动，大字号不裁字；无入参、无返回值。 */
    @Test
    fun headerStaysAtTopAndActionsScrollAcrossFontSizes() {
        for (night in listOf(false, true)) {
            for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                for (height in listOf(240, 360, 480)) {
                    val surface = DashboardViewTestSurface(scale, night)
                    val controls = listOf(
                        surface.widgets.iconButton(R.string.car_navigation, R.drawable.ic_dashboard_map) {},
                        surface.widgets.iconButton(R.string.car_play, R.drawable.ic_play) {},
                        surface.widgets.iconButton(R.string.car_back, R.drawable.ic_chev_left) {},
                        surface.widgets.iconButton(R.string.car_dashboard_settings, R.drawable.ic_tab_settings) {},
                        surface.widgets.iconButton(R.string.car_apps, R.drawable.ic_menu_grid) {},
                    )
                    val dock = DashboardDock(surface.context, surface.widgets, { surface.palette }, controls)
                    dock.status.render(
                        DashboardStatus(DashboardStatus.Network.CELLULAR, 4, 76, charging = true),
                        listOf(DashboardSimSignal(0, 4, "5G"), DashboardSimSignal(1, null, "4G")),
                    )
                    val width = DashboardLayoutPolicy.resolve(800, height, scale).dockWidthDp
                    surface.measure(dock.root, width, height)
                    val clock = descendants(dock.root).filterIsInstance<TextClock>().single()
                    clock.text = "16:37"
                    surface.measure(dock.root, width, height)
                    surface.assertTextHeightFits(dock.root)
                    assertEquals(surface.widgets.dp(DashboardMetrics.GAP_MEDIUM), clock.top)
                    assertTrue(dock.status.root.top > clock.bottom)
                    val scroll = descendants(dock.root).filterIsInstance<ScrollView>().single()
                    assertTrue(scroll.height >= surface.widgets.dp(DashboardMetrics.TOUCH_TARGET))
                    assertTrue(controls.all { it.height >= surface.widgets.dp(DashboardMetrics.TOUCH_TARGET) })
                    val top = clock.top
                    scroll.scrollTo(0, scroll.getChildAt(0).height)
                    assertEquals(top, clock.top)
                    assertTrue(controls.last().bottom - scroll.scrollY <= scroll.height)
                    if (height == 240) assertTrue(scroll.scrollY > 0)
                    scroll.scrollTo(0, 0)
                    if (scale == 1f && height == 480) export(dock, if (night) "dock-night" else "dock-day")
                }
            }
        }
    }

    /** 将已测量的真实原生View绘制为本地审查图片；@param dock 产品侧栏；@param name 文件名；@return 无返回值。 */
    private fun export(dock: DashboardDock, name: String) {
        val root = dock.root
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val folder = File("build/reports/dashboard-ui")
        check(folder.isDirectory || folder.mkdirs())
        File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}
