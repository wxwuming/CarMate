/** 使用 Robolectric 原生图形验证真实目标尺寸下信号格数，不能替代车机截图或实车验收。 */
package com.wxwuming.carmate.ui.car.status

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 由 JUnit 无参创建的信号矢量绘图回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardSignalIconRenderTest {
    /** 实际 22×15 状态栏和较大尺寸均能区分零至四格，无入参、无返回值。 */
    @Test
    fun cellularPixelRunsMatchEveryReportedLevel() {
        for (level in 0..4) {
            val icon = networkIcon(DashboardStatus.Network.CELLULAR, level, Color.GREEN, Color.RED)
            assertEquals("Compact signal level=$level", level, activeRuns(render(icon, 22, 15)))
            assertEquals("Larger signal level=$level", level, activeRuns(render(icon, 52, 52)))
        }
    }

    /** 未知蜂窝和 Wi-Fi 信号都不能绘制出一格有效信号，无入参、无返回值。 */
    @Test
    fun unknownMeasurementsNeverPaintActiveSignalPixels() {
        for (network in listOf(DashboardStatus.Network.CELLULAR, DashboardStatus.Network.WIFI)) {
            assertEquals(0, activeRuns(render(networkIcon(network, null, Color.GREEN, Color.RED), 26, 26)))
        }
    }

    /**
     * 在真实 Bitmap/Canvas 上执行产品 Drawable 的绘图。
     * @param drawable 产品使用的状态矢量。
     * @param width Bitmap 宽度，单位像素。
     * @param height Bitmap 高度，单位像素。
     * @return 产品 Drawable 实际绘制后的像素图。
     */
    private fun render(
        drawable: Drawable,
        width: Int,
        height: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * 计算有效信号像素在横向投影中的独立连续段，不依赖产品矢量的具体坐标。
     * @param bitmap 已绘制的信号图。
     * @return 由绿色有效像素形成的独立信号柱数量。
     */
    private fun activeRuns(bitmap: Bitmap): Int {
        var previous = false
        var runs = 0
        for (x in 0 until bitmap.width) {
            val active =
                (0 until bitmap.height).any { y ->
                    val pixel = bitmap.getPixel(x, y)
                    Color.alpha(pixel) >= MIN_ACTIVE_CHANNEL &&
                        Color.green(pixel) >= MIN_ACTIVE_CHANNEL &&
                        Color.green(pixel) > Color.red(pixel)
                }
            if (active && !previous) runs++
            previous = active
        }
        return runs
    }

    private companion object {
        /** 判定有效像素的绿色通道阈值，范围 0–255，用于忽略抗锯齿边缘。 */
        const val MIN_ACTIVE_CHANNEL = 128
    }
}
