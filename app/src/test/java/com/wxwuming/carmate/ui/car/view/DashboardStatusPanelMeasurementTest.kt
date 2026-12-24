/** 使用 Android 真实测量规则验证双 SIM、未知信号、大字号和主题刷新。 */
package com.wxwuming.carmate.ui.car.view

import android.app.Application
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.car.DashboardPalette
import com.wxwuming.carmate.ui.car.layout.DashboardLayoutPolicy
import com.wxwuming.carmate.ui.car.status.DashboardSimSignal
import com.wxwuming.carmate.ui.car.status.DashboardStatus
import com.wxwuming.carmate.ui.car.testing.DashboardViewTestSurface
import com.wxwuming.carmate.ui.car.testing.descendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 由 JUnit 无参创建的状态面板测量回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DashboardStatusPanelMeasurementTest {
    /** 无SIM/缺权限时也明确显示未知，不把空柱冒充零格；无入参、无返回值。 */
    @Test
    fun missingCellularAndWifiMeasurementsHaveExplicitUnknownState() {
        val surface = DashboardViewTestSurface(1f, night = false)
        val panel = DashboardStatusPanel(surface.context, surface.widgets) { surface.palette }
        for (network in listOf(DashboardStatus.Network.CELLULAR, DashboardStatus.Network.WIFI)) {
            panel.render(DashboardStatus(network, null, 100, charging = false), emptyList())
            surface.measure(panel.root, 82)
            val description = surface.context.getString(R.string.car_network_signal_unknown, surface.context.getString(network.label))
            assertTrue(descendants(panel.root).any { it.contentDescription == description })
            val networkRow = panel.root.getChildAt(0)
            assertEquals(0, descendants(networkRow).filterIsInstance<ImageView>().count())
        }
    }

    /** 日夜主题及字号 1.0/1.3/1.5/2.0 下双卡文字均有足够高度，无入参、无返回值。 */
    @Test
    fun dualSimUnknownAndBatteryFitScaledRail() {
        for (night in listOf(false, true)) {
            for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                val surface = DashboardViewTestSurface(scale, night)
                val panel = DashboardStatusPanel(surface.context, surface.widgets) { surface.palette }
                panel.render(
                    DashboardStatus(DashboardStatus.Network.CELLULAR, 4, 100, charging = true),
                    listOf(DashboardSimSignal(0, 4, "5G"), DashboardSimSignal(1, null, "4G")),
                )
                val rail = DashboardLayoutPolicy.resolve(800, 480, scale)
                surface.measure(panel.root, rail.dockWidthDp - DashboardMetrics.DOCK_PADDING * 2)
                surface.assertTextHeightFits(panel.root)
                val descriptions = descendants(panel.root).mapNotNull { it.contentDescription?.toString() }.toList()
                assertTrue(descriptions.any { it.contains("4") && it.contains("5G") })
                assertTrue(descriptions.contains(surface.context.getString(R.string.car_battery_charging, 100)))
                val unknown =
                    descendants(panel.root).filterIsInstance<TextView>().single {
                        it.text.toString() == surface.context.getString(R.string.car_status_unknown)
                    }
                assertTrue(unknown.width > 0 && unknown.height > 0)
            }
        }
    }

    /** 同一面板从一格到四格再到未知时重绘及无障碍描述都会更新，无入参、无返回值。 */
    @Test
    fun reusedPanelUpdatesSignalAndUnknownState() {
        val surface = DashboardViewTestSurface(1.5f, night = false)
        val panel = DashboardStatusPanel(surface.context, surface.widgets) { surface.palette }
        val state = DashboardStatus(DashboardStatus.Network.CELLULAR, 1, 50, charging = false)
        for (level in listOf(1, 4, null, 0)) {
            panel.render(state, listOf(DashboardSimSignal(0, level, "5G")))
            surface.measure(panel.root, 130)
            surface.assertTextHeightFits(panel.root)
            val label = surface.context.getString(R.string.car_sim_network, 1, "5G")
            val expected =
                level?.let { surface.context.getString(R.string.car_network_with_signal, label, it) }
                    ?: surface.context.getString(R.string.car_network_signal_unknown, label)
            assertEquals(1, descendants(panel.root).count { it.contentDescription?.toString() == expected })
            val network = panel.root.getChildAt(0)
            assertEquals(if (level == null) 0 else 1, descendants(network).filterIsInstance<ImageView>().count())
        }
    }

    /** 被移除的未知节点不参与后续主题刷新，当前节点按新主题重新绘制，无入参、无返回值。 */
    @Test
    fun discardedUnknownNodesAreNotRetainedByThemeBindings() {
        val surface = DashboardViewTestSurface(1.5f, night = false)
        val panel = DashboardStatusPanel(surface.context, surface.widgets) { surface.palette }
        val state = DashboardStatus(DashboardStatus.Network.CELLULAR, null, null, charging = false)
        val sims = listOf(DashboardSimSignal(0, null, null))
        panel.render(state, sims)
        val discarded = unknownLabel(panel.root, surface.context.getString(R.string.car_status_unknown))
        val originalColor = discarded.currentTextColor
        panel.render(state, sims)
        surface.palette = DashboardPalette.DARK
        surface.widgets.applyTheme()
        assertEquals(originalColor, discarded.currentTextColor)
        panel.render(state, sims)
        assertEquals(
            surface.palette.muted,
            unknownLabel(
                panel.root,
                surface.context.getString(R.string.car_status_unknown),
            ).currentTextColor,
        )
    }

    /**
     * 查找未知信号文字，避开同时未知的代际标签。
     * @param root 当前状态面板根视图。
     * @param marker 本地化未知标记。
     * @return 使用无障碍隐藏标记并带默认字体边距的未知信号节点。
     */
    private fun unknownLabel(
        root: View,
        marker: String,
    ): TextView = descendants(root).filterIsInstance<TextView>().first { it.text.toString() == marker && it.includeFontPadding }
}
