/** 车机侧栏的 SIM、网络和电池展示，与电话服务采集和页面生命周期解耦。 */
package com.wxwuming.carmate.ui.car.view

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.car.DashboardPalette
import com.wxwuming.carmate.ui.car.status.DashboardSimSignal
import com.wxwuming.carmate.ui.car.status.DashboardStatus
import com.wxwuming.carmate.ui.car.status.batteryIcon
import com.wxwuming.carmate.ui.car.status.networkIcon

/**
 * 在固定侧栏中显示真实系统状态，未知信号保留未知显示。
 * @constructor 创建网络与电池状态区域。
 * @param context 本显示屏上下文。
 * @param widgets 页面共用的控件工厂。
 * @param paletteProvider 当前调色板提供器。
 */
internal class DashboardStatusPanel(
    /** 本显示屏上下文。 */
    private val context: Context,
    /** 共用控件和主题绑定。 */
    private val widgets: DashboardWidgets,
    /** 当前调色板提供器。 */
    private val paletteProvider: () -> DashboardPalette,
) {
    /** 当前主题。 */
    private val palette: DashboardPalette get() = paletteProvider()

    /** 网络与各 SIM 的展示行。 */
    private val networkStatus = LinearLayout(context).apply { gravity = Gravity.CENTER }

    /** 电池的图标与百分比。 */
    private val batteryIndicator =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }

    /** 电量和充电图标。 */
    private val batteryStatusIcon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }

    /** 电量文字。 */
    private val batteryStatus = widgets.label("", BATTERY_TEXT_SP).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }

    /** 侧栏使用的状态根视图。 */
    val root =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            networkStatus.minimumHeight = widgets.dp(DashboardMetrics.NETWORK_ROW_HEIGHT)
            addView(networkStatus, LinearLayout.LayoutParams(-1, -2))
            batteryIndicator.addView(
                batteryStatusIcon,
                LinearLayout.LayoutParams(
                    widgets.dp(DashboardMetrics.STATUS_ICON_WIDTH),
                    widgets.dp(DashboardMetrics.STATUS_ICON_HEIGHT),
                ),
            )
            batteryIndicator.addView(
                batteryStatus,
                LinearLayout
                    .LayoutParams(
                        -2,
                        -2,
                    ).apply { marginStart = widgets.dp(DashboardMetrics.GAP_MICRO) },
            )
            addView(batteryIndicator, LinearLayout.LayoutParams(-1, -2).apply { topMargin = widgets.dp(DashboardMetrics.GAP_MICRO) })
        }

    /**
     * 同步最新系统或媒体状态到本面板。
     * @param state 最新不可变状态快照。
     * @param sims 按卡槽排序的活动 SIM 快照。
     * @return 无返回值。
     */
    fun render(
        state: DashboardStatus,
        sims: List<DashboardSimSignal>,
    ) {
        renderNetworkStatus(state, sims)
        batteryStatusIcon.setImageDrawable(
            batteryIcon(state, if (state.charging) palette.charging else palette.accent, palette.text, palette.dock),
        )
        batteryStatus.text = state.battery?.let { context.getString(R.string.car_battery_percent, it) }
            ?: context.getString(R.string.car_status_unknown)
        batteryIndicator.contentDescription =
            when {
                state.battery == null -> context.getString(R.string.car_battery_unknown)
                state.charging -> context.getString(R.string.car_battery_charging, state.battery)
                else -> context.getString(R.string.car_battery, state.battery)
            }
    }

    /**
     * 更新默认网络或各张 SIM 的真实信号展示。
     * @param state 最新不可变状态快照。
     * @param simStatuses 活动 SIM 的最新状态。
     * @return 无返回值。
     */
    private fun renderNetworkStatus(
        state: DashboardStatus,
        simStatuses: List<DashboardSimSignal>,
    ) {
        networkStatus.removeAllViews()
        if (simStatuses.isEmpty()) {
            val network = context.getString(state.network.label)
            if (state.signal == null &&
                (state.network == DashboardStatus.Network.CELLULAR || state.network == DashboardStatus.Network.WIFI)
            ) {
                networkStatus.addView(
                    TextView(context).apply {
                        text = context.getString(R.string.car_status_unknown)
                        textSize = UNKNOWN_TEXT_SP
                        gravity = Gravity.CENTER
                        setTextColor(palette.muted)
                        contentDescription = context.getString(R.string.car_network_signal_unknown, network)
                    },
                    LinearLayout.LayoutParams(-1, -2),
                )
                return
            }
            val statusIcon =
                ImageView(context).apply {
                    setImageDrawable(networkIcon(state.network, state.signal, palette.text, palette.track))
                    contentDescription = state.signal?.let { context.getString(R.string.car_network_with_signal, network, it) } ?: network
                }
            networkStatus.addView(
                statusIcon,
                LinearLayout.LayoutParams(
                    widgets.dp(DashboardMetrics.STATUS_ICON_WIDTH),
                    widgets.dp(DashboardMetrics.STATUS_ICON_HEIGHT),
                ),
            )
            return
        }
        simStatuses.forEach { sim ->
            val generation = sim.generation
            val badge =
                TextView(context).apply {
                    text = generation ?: context.getString(R.string.car_status_unknown)
                    textSize = GENERATION_TEXT_SP
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(if (generation == null) palette.muted else palette.text)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            val signal: View =
                if (sim.level == null) {
                    TextView(context).apply {
                        text = context.getString(R.string.car_status_unknown)
                        textSize = UNKNOWN_TEXT_SP
                        setTextColor(palette.muted)
                        gravity = Gravity.CENTER
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                } else {
                    ImageView(context).apply {
                        setImageDrawable(networkIcon(DashboardStatus.Network.CELLULAR, sim.level, palette.text, palette.track))
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                }
            val column =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    val label =
                        context.getString(
                            R.string.car_sim_network,
                            sim.slot + 1,
                            generation ?: context.getString(R.string.car_network_cell),
                        )
                    contentDescription = sim.level?.let { context.getString(R.string.car_network_with_signal, label, it) }
                        ?: context.getString(R.string.car_network_signal_unknown, label)
                    addView(badge, LinearLayout.LayoutParams(-2, -2))
                    val signalHeight = if (sim.level == null) -2 else widgets.dp(DashboardMetrics.SIGNAL_HEIGHT)
                    addView(signal, LinearLayout.LayoutParams(widgets.dp(DashboardMetrics.SIGNAL_WIDTH), signalHeight))
                }
            networkStatus.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private companion object {
        /** 紧凑侧栏的网络代际文字尺寸，单位 sp，随系统字号缩放。 */
        const val GENERATION_TEXT_SP = 13f

        /** 信号未知标记文字尺寸，单位 sp。 */
        const val UNKNOWN_TEXT_SP = 14f

        /** 电量百分比字号，单位sp，保证一眼可读并保留100%的宽度。 */
        const val BATTERY_TEXT_SP = 14
    }
}
