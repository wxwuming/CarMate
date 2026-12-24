/** 为车机 View 测量回归提供真实主题、字号和布局调度，不创建投影或连接会话。 */
package com.wxwuming.carmate.ui.car.testing

import android.content.Context
import android.content.res.Configuration
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.car.DashboardPalette
import com.wxwuming.carmate.ui.car.view.DashboardWidgets
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment

/**
 * 单次测量使用的车机表面与共享控件工厂。
 * @constructor 创建指定字号和日夜主题的 Android 上下文。
 * @param fontScale 系统字号倍率。
 * @param night 是否使用夜间主题。
 */
internal class DashboardViewTestSurface(
    fontScale: Float,
    night: Boolean,
) {
    /** 当前用于刷新控件的调色板。 */
    var palette = if (night) DashboardPalette.DARK else DashboardPalette.LIGHT

    /** 使用项目真实车机主题及资源的 Android 上下文。 */
    val context: Context

    /** 当前表面共用的控件工厂。 */
    val widgets: DashboardWidgets

    init {
        val app = RuntimeEnvironment.getApplication()
        val configuration =
            Configuration(app.resources.configuration).apply {
                this.fontScale = fontScale
                densityDpi = DisplayMetrics.DENSITY_DEFAULT
                uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
        context = ContextThemeWrapper(app.createConfigurationContext(configuration), R.style.Theme_CarDashboard)
        widgets = DashboardWidgets(context) { palette }
    }

    /**
     * 以实际 dp 尺寸执行 View 测量与布局，第二遍用于处理封面尺寸变化。
     * @param root 待测量的真实根 View。
     * @param widthDp 允许的根视图宽度，单位 dp。
     * @param heightDp 允许的根视图高度，单位 dp；null 表示按内容测量高度。
     * @return 无返回值。
     */
    fun measure(
        root: View,
        widthDp: Int,
        heightDp: Int? = null,
    ) {
        val width = View.MeasureSpec.makeMeasureSpec(widgets.dp(widthDp), View.MeasureSpec.EXACTLY)
        val height =
            if (heightDp == null) {
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            } else {
                View.MeasureSpec.makeMeasureSpec(widgets.dp(heightDp), View.MeasureSpec.EXACTLY)
            }
        repeat(MEASURE_PASSES) {
            root.measure(width, height)
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        }
    }

    /**
     * 检查文字实际布局没有被固定高度裁切，允许控件明确声明的省略号。
     * @param root 已完成测量布局的根 View。
     * @return 无返回值；任意文字布局被裁切会使回归失败。
     */
    fun assertTextHeightFits(root: View) {
        descendants(root).filterIsInstance<TextView>().filter { it.text.isNotEmpty() }.forEach { text ->
            val layout = checkNotNull(text.layout) { "Text must have a measured layout" }
            val required = layout.height + text.compoundPaddingTop + text.compoundPaddingBottom
            assertTrue("Text height clipped: ${text.text}; required=$required height=${text.height}", required <= text.height)
        }
    }

    private companion object {
        /** 触发自适应封面尺寸调整后再次布局所需的总测量遍数。 */
        const val MEASURE_PASSES = 2
    }
}

/**
 * 遍历真实 View 层级，供状态栏和媒体控件的回归共用。
 * @param root 根 View，自身包含在结果中。
 * @return 按界面层级先序排列的 View 序列。
 */
internal fun descendants(root: View): Sequence<View> =
    sequence {
        yield(root)
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) yieldAll(descendants(root.getChildAt(index)))
        }
    }
