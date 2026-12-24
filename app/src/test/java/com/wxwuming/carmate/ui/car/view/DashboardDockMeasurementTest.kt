/** Android 原生 View 的侧栏测量与渲染回归；测试状态不代表用户手机当前数值。 */
package com.wxwuming.carmate.ui.car.view

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.widget.ScrollView
import android.widget.TextClock
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.car.layout.DashboardLayoutPolicy
import com.wxwuming.carmate.ui.car.status.DashboardSimSignal
import com.wxwuming.carmate.ui.car.status.DashboardStatus
import com.wxwuming.carmate.ui.car.testing.DashboardViewTestSurface
import com.wxwuming.carmate.ui.car.testing.descendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 测量实际产品侧栏，默认无参创建。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardDockMeasurementTest {
    /** 时间与状态始终置顶，矮屏仅操作区滚动，大字号不裁字；无入参、无返回值。 */
    @Test
    fun headerStaysAtTopAndActionsScrollAcrossFontSizes() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            for (night in listOf(false, true)) {
                for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                    for (height in listOf(240, 360, 480)) {
                        val surface = DashboardViewTestSurface(scale, night)
                        val controls =
                            listOf(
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
                        activity.get().setContentView(dock.root)
                        shadowOf(Looper.getMainLooper()).idle()
                        surface.measure(dock.root, width, height)
                        // 手动改变测试宽度后补齐真实窗口pre-draw，使居中单行文本按新宽度更新滚动位置。
                        dock.root.viewTreeObserver.dispatchOnPreDraw()
                        val clock = descendants(dock.root).filterIsInstance<TextClock>().single()
                        assertTrue(clock.isAttachedToWindow)
                        assertTrue("Attached TextClock must initialize its real time", clock.text.matches(Regex("\\d{1,2}:\\d{2}")))
                        assertTrue(clock.layout.getLineWidth(0) > 0)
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
        } finally {
            activity.pause().stop().destroy()
        }
    }

    /** 将已测量的真实原生View绘制为本地审查图片；@param dock 产品侧栏；@param name 文件名；@return 无返回值。 */
    private fun export(
        dock: DashboardDock,
        name: String,
    ) {
        val root = dock.root
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val folder = File("build/reports/dashboard-ui")
        check(folder.isDirectory || folder.mkdirs())
        File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val clock = descendants(root).filterIsInstance<TextClock>().single()
        File(folder, "$name-clock.txt").writeText(
            "text=${clock.text} layoutText=${clock.layout.text} color=${clock.currentTextColor} paintAlpha=${clock.paint.alpha}" +
                " alpha=${clock.alpha} shown=${clock.isShown} visibility=${clock.visibility}" +
                " bounds=${clock.left},${clock.top},${clock.right},${clock.bottom} baseline=${clock.baseline}" +
                " layoutWidth=${clock.layout.width} lineWidth=${clock.layout.getLineWidth(0)}" +
                " lineLeft=${clock.layout.getLineLeft(0)} scroll=${clock.scrollX},${clock.scrollY}",
        )
        val clockBitmap = Bitmap.createBitmap(bitmap, clock.left, clock.top, clock.width, clock.height)
        File(folder, "$name-clock.png").outputStream().use { check(clockBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        clockBitmap.recycle()
        val background = bitmap.getPixel(clock.left, clock.top)
        val painted =
            (clock.left until clock.right).any { x ->
                (clock.top until clock.bottom).any { y -> bitmap.getPixel(x, y) != background }
            }
        assertTrue("Clock must paint visible pixels in its measured bounds", painted)
        bitmap.recycle()
    }
}
