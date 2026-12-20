/** 车屏常驻侧栏：顶部固定时间与真实系统状态，下方操作独立滚动。 */
package com.wxwuming.carmate.ui.car.view

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import com.wxwuming.carmate.ui.car.DashboardPalette

/**
 * 时间、状态与操作具有独立层级的原生侧栏。
 * @constructor 装配状态头和控制列表。
 * @param context 当前显示屏上下文。
 * @param widgets 当前页面共用的控件工厂。
 * @param paletteProvider 当前日夜调色板。
 * @param controls 已绑定操作与无障碍描述的按钮，保持调用者顺序。
 */
internal class DashboardDock(
    context: Context,
    widgets: DashboardWidgets,
    paletteProvider: () -> DashboardPalette,
    controls: List<View>,
) {
    /** 独立系统状态视图，由页面生命周期更新数据。 */
    val status = DashboardStatusPanel(context, widgets, paletteProvider)

    /** 始终位于左上角的系统时间，遵守手机12/24小时设置。 */
    private val clock =
        TextClock(context)
            .apply {
                format12Hour = "h:mm"
                format24Hour = "HH:mm"
                textSize = CLOCK_TEXT_SP
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                fontFeatureSettings = "tnum"
                includeFontPadding = false
                isSingleLine = true
                gravity = Gravity.CENTER
            }.themed(widgets) { setTextColor(paletteProvider().text) }

    /** 供Activity直接加入车屏的侧栏根视图。 */
    val root =
        LinearLayout(context)
            .apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    widgets.dp(DashboardMetrics.DOCK_PADDING),
                    widgets.dp(DashboardMetrics.GAP_MEDIUM),
                    widgets.dp(DashboardMetrics.DOCK_PADDING),
                    widgets.dp(DashboardMetrics.GAP_SMALL),
                )
                addView(clock, LinearLayout.LayoutParams(-1, -2))
                addView(
                    status.root,
                    LinearLayout.LayoutParams(-1, -2).apply {
                        topMargin = widgets.dp(DashboardMetrics.GAP_SMALL)
                        bottomMargin = widgets.dp(DashboardMetrics.GAP_LARGE)
                    },
                )
                val actions =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        controls.forEachIndexed { index, control ->
                            addView(
                                control,
                                LinearLayout
                                    .LayoutParams(
                                        widgets.dp(DashboardMetrics.DOCK_CONTROL_WIDTH),
                                        widgets.dp(DashboardMetrics.TOUCH_TARGET),
                                    ).apply {
                                        topMargin =
                                            if (index == SECONDARY_ACTION_INDEX) {
                                                widgets.dp(DashboardMetrics.GAP_LARGE)
                                            } else {
                                                widgets.dp(DashboardMetrics.GAP_TIGHT)
                                            }
                                        bottomMargin = widgets.dp(DashboardMetrics.GAP_TIGHT)
                                    },
                            )
                        }
                    }
                addView(
                    ScrollView(context).apply {
                        isFillViewport = true
                        isVerticalScrollBarEnabled = false
                        addView(actions, FrameLayout.LayoutParams(-1, -2))
                    },
                    LinearLayout.LayoutParams(-1, 0, 1f),
                )
            }.themed(widgets) { background = widgets.rounded(paletteProvider().dock, DOCK_RADIUS_DP, bordered = true) }

    private companion object {
        /** 系统时间字号，单位sp，随系统字号缩放。 */
        const val CLOCK_TEXT_SP = 20f

        /** 保持既有侧栏圆角，单位dp。 */
        const val DOCK_RADIUS_DP = 10

        /** 设置和应用入口开始的下标，与常用地图/播放/返回分组。 */
        const val SECONDARY_ACTION_INDEX = 3
    }
}
