/** 车机原生 View 的共享控件、语义色与主题刷新；不持有连接或应用启动状态。 */
package com.wxwuming.carmate.ui.car.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.wxwuming.carmate.ui.car.DashboardPalette

/**
 * 状态栏、音乐和应用面板共享的视图工厂。
 * @constructor 创建控件工厂与当前页面的主题绑定表。
 * @param context 当前显示屏的本地化上下文。
 * @param paletteProvider 提供当前日间或夜间调色板。
 */
internal class DashboardWidgets(
    /** 本显示屏上下文，用于资源与密度。 */
    private val context: Context,
    /** 当前主题提供器。 */
    private val paletteProvider: () -> DashboardPalette,
) {
    /** 当前生效的调色板，不复制旧主题。 */
    private val palette: DashboardPalette get() = paletteProvider()

    /** 各控件的主题刷新回调，生命周期与本页面一致。 */
    private val themeUpdates = mutableListOf<() -> Unit>()

    /** 刷新已绑定控件的日夜语义色，无入参、无返回值。 */
    fun applyTheme() = themeUpdates.forEach { it() }

    /**
     * 首次应用主题并登记后续刷新。
     * @param view 要绑定的控件。
     * @param update 在该控件上应用当前主题的操作。
     * @return 已绑定的原控件。
     */
    fun <T : View> bindTheme(
        view: T,
        update: T.() -> Unit,
    ): T {
        view.update()
        themeUpdates += { view.update() }
        return view
    }

    /**
     * 创建统一的纵向内容面板。
     * 无入参。
     * @return 已应用当前主题的纵向面板。
     */
    fun column() =
        LinearLayout(context)
            .apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    dp(DashboardMetrics.PANEL_INSET),
                    dp(DashboardMetrics.PANEL_INSET),
                    dp(DashboardMetrics.PANEL_INSET),
                    dp(DashboardMetrics.PANEL_INSET),
                )
            }.themed(this) {
                background = rounded(palette.card, 22)
            }

    /**
     * 创建文字操作按钮。
     * @param label 本地化按钮文字。
     * @param pressed 用户点击后执行的操作。
     * @return 包含点击操作的文字按钮。
     */
    fun button(
        label: String,
        pressed: () -> Unit,
    ) = Button(context)
        .apply {
            text = label
            isAllCaps = false
            textSize = 17f
            isSingleLine = true
            minHeight = dp(DashboardMetrics.MEDIA_CONTROL_HEIGHT)
            setPadding(dp(DashboardMetrics.GAP_MEDIUM), 0, dp(DashboardMetrics.GAP_MEDIUM), 0)
            setOnClickListener { pressed() }
        }.themed(this) {
            setTextColor(palette.text)
            background = actionBackground(palette.control)
        }

    /**
     * 创建带无障碍说明的图标操作按钮。
     * @param description 本地化无障碍描述资源 ID。
     * @param icon 图标资源 ID。
     * @param prominent 是否使用主要操作强调色。
     * @param pressed 用户点击后执行的操作。
     * @return 包含无障碍说明的图标按钮。
     */
    fun iconButton(
        description: Int,
        icon: Int,
        prominent: Boolean = false,
        pressed: () -> Unit,
    ) = ImageButton(context)
        .apply {
            contentDescription = context.getString(description)
            tooltipText = contentDescription
            minimumWidth = dp(DashboardMetrics.TOUCH_TARGET)
            minimumHeight = dp(DashboardMetrics.TOUCH_TARGET)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(
                dp(DashboardMetrics.ICON_HORIZONTAL_INSET),
                dp(DashboardMetrics.FRAME_INSET),
                dp(DashboardMetrics.ICON_HORIZONTAL_INSET),
                dp(DashboardMetrics.FRAME_INSET),
            )
            setImageResource(icon)
            setOnClickListener { pressed() }
        }.themed(this) {
            imageTintList =
                ColorStateList(
                    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                    intArrayOf(palette.track, if (prominent) palette.onAccent else palette.text),
                )
            background = actionBackground(if (prominent) palette.accent else palette.control)
        }

    /**
     * 创建符合当前主题的触控涟漪背景。
     * @param color 表面的 ARGB 颜色。
     * @return 按当前语义色绘制的涟漪 Drawable。
     */
    fun actionBackground(color: Int) =
        RippleDrawable(
            ColorStateList.valueOf(palette.ripple),
            rounded(color, 8, bordered = color != palette.accent),
            rounded(Color.WHITE, 8),
        )

    /**
     * 创建可随系统字号缩放的文字控件。
     * @param text 要显示的本地化文字。
     * @param size 文字尺寸，单位 sp。
     * @param bold 是否使用强调字重。
     * @param muted 是否使用次要文字色。
     * @return 按系统字号缩放的文字控件。
     */
    fun label(
        text: String,
        size: Int,
        bold: Boolean = false,
        muted: Boolean = false,
    ) = TextView(context)
        .apply {
            this.text = text
            textSize = size.toFloat()
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }.themed(this) {
            setTextColor(if (muted) palette.muted else palette.text)
        }

    /**
     * 创建圆角表面或带边框的控件背景。
     * @param color 表面的 ARGB 颜色。
     * @param radius 圆角半径，单位 dp。
     * @param bordered 是否绘制语义边框。
     * @return 指定颜色和圆角的背景 Drawable。
     */
    fun rounded(
        color: Int,
        radius: Int,
        bordered: Boolean = false,
    ) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (bordered) setStroke(dp(DashboardMetrics.BORDER), palette.track)
    }

    /**
     * 将布局尺寸从 dp 换算为当前显示屏像素。
     * @param value 待换算的尺寸，单位 dp。
     * @return 换算后的整数像素值。
     */
    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density + 0.5f).toInt()
}

/**
 * 为不同面板的原生控件接入同一个主题绑定表。
 * @param widgets 本页面共用的控件工厂。
 * @param update 当前控件的主题更新操作。
 * @return 当前控件，便于继续设置布局参数。
 */
internal fun <T : View> T.themed(
    widgets: DashboardWidgets,
    update: T.() -> Unit,
): T = widgets.bindTheme(this, update)
