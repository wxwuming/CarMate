/** 测量车屏音乐面板在大字号下的控件尺寸、文字空间和真实点击分派。 */
package com.wxwuming.carmate.ui.car.view

import android.app.Application
import android.graphics.Rect
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.ImageButton
import com.wxwuming.carmate.media.MediaSessionsState
import com.wxwuming.carmate.ui.car.testing.DashboardViewTestSurface
import com.wxwuming.carmate.ui.car.testing.descendants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 由 JUnit 无参创建的音乐面板测量回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DashboardMusicPanelMeasurementTest {
    /** 清除本测试的媒体 fixture，无入参、无返回值。 */
    @After
    fun clearMedia() = MediaSessionsState.publish(null)

    /** 展开面板在大字号、长曲名下仍有可点击的完整媒体按钮，无入参、无返回值。 */
    @Test
    fun expandedPanelKeepsAllControlsInsideAvailableBounds() {
        for (night in listOf(false, true)) {
            val surface = DashboardViewTestSurface(1.5f, night)
            val panel = DashboardMusicPanel(surface.context, surface.widgets, { surface.palette }, true, {}, {})
            MediaSessionsState.publish(
                MediaSessionsState.NowPlaying(
                    title = "用于回归验证的很长曲目名称，用于检查两行标题与控件空间",
                    artist = "用于回归验证的演唱者名称",
                    playing = true,
                    durationMs = 240_000L,
                    positionMs = 90_000L,
                ),
            )
            panel.render()
            surface.measure(panel.root, 360, 520)
            surface.assertTextHeightFits(panel.root)
            val root = panel.root as ViewGroup
            val buttons = descendants(root).filterIsInstance<ImageButton>().toList()
            assertEquals(3, buttons.size)
            for (button in buttons) {
                val minimum = surface.widgets.dp(DashboardMetrics.TOUCH_TARGET)
                assertTrue("Media button is too small", button.width >= minimum && button.height >= minimum)
                val bounds = Rect(0, 0, button.width, button.height)
                root.offsetDescendantRectToMyCoords(button, bounds)
                assertTrue(
                    "Media button is clipped",
                    bounds.left >= 0 && bounds.top >= 0 && bounds.right <= root.width && bounds.bottom <= root.height,
                )
            }
        }
    }

    /** 紧凑布局的媒体键和播放操作仍发送给页面提供的操作回调，无入参、无返回值。 */
    @Test
    fun compactPanelDispatchesEachMediaControl() {
        val surface = DashboardViewTestSurface(1.5f, night = true)
        val keys = mutableListOf<Int>()
        var toggles = 0
        val panel = DashboardMusicPanel(surface.context, surface.widgets, { surface.palette }, false, { toggles++ }, keys::add)
        panel.render()
        surface.measure(panel.root, 400)
        surface.assertTextHeightFits(panel.root)
        val buttons = descendants(panel.root).filterIsInstance<ImageButton>().toList()
        buttons.forEach { assertTrue(it.performClick()) }
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_NEXT), keys)
        assertEquals(1, toggles)
    }
}
