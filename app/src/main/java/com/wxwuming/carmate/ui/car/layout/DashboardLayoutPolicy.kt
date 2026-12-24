/** 按车屏可用尺寸与系统字号选择导航/音乐双区或紧凑单区，不按车型判断。 */
package com.wxwuming.carmate.ui.car.layout

import kotlin.math.roundToInt

/** 自绘车屏的纯布局计算，所有尺寸均为 dp。 */
internal object DashboardLayoutPolicy {
    /** 默认字号下的控制侧栏宽度，单位 dp。 */
    private const val DOCK_WIDTH_DP = 96

    /** 控制栏之外的页面边距占用，单位 dp。 */
    private const val FRAME_INSETS_DP = 20

    /** 导航内容在双区模式下应保留的最小宽度，单位 dp。 */
    private const val MIN_NAVIGATION_WIDTH_DP = 400

    /** 默认字号下音乐侧栏的最小宽度，单位 dp。 */
    private const val MIN_MUSIC_WIDTH_DP = 240

    /** 双区模式可容纳封面、标题和控制行的最小高度，单位 dp。 */
    private const val MIN_EXPANDED_HEIGHT_DP = 360

    /** 系统默认字号缩放基准，无单位。 */
    private const val DEFAULT_FONT_SCALE = 1f

    /**
     * 选择内容布局；大字号时优先保证控件不被裁切。
     * @param widthDp 车机窗口宽度，单位 dp。
     * @param heightDp 车机窗口高度，单位 dp。
     * @param fontScale 当前系统字体缩放倍数。
     * @return 布局结果；空间不足时返回紧凑布局。
     */
    fun resolve(
        widthDp: Int,
        heightDp: Int,
        fontScale: Float,
    ): DashboardLayoutSpec {
        require(widthDp > 0 && heightDp > 0) { "Dashboard dimensions must be positive" }
        require(fontScale.isFinite() && fontScale > 0f) { "Dashboard font scale must be positive and finite" }
        val scale = fontScale.coerceAtLeast(DEFAULT_FONT_SCALE)
        val dockWidth = (DOCK_WIDTH_DP * scale).roundToInt()
        val musicWidth = (MIN_MUSIC_WIDTH_DP * scale).roundToInt()
        val enoughWidth = widthDp - dockWidth - FRAME_INSETS_DP >= MIN_NAVIGATION_WIDTH_DP + musicWidth
        val enoughHeight = heightDp >= MIN_EXPANDED_HEIGHT_DP * scale
        return DashboardLayoutSpec(dockWidth, musicWidth.takeIf { enoughWidth && enoughHeight })
    }
}
