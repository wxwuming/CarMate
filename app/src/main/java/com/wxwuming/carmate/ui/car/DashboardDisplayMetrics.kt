/** 计算车机编码屏和嵌入应用屏的逻辑密度，不访问 Android 显示服务。 */
package com.wxwuming.carmate.ui.car

/**
 * 在固定编码分辨率下保留可用的车机逻辑高度。
 * @param width 编码屏宽度，单位像素。
 * @param height 编码屏高度，单位像素。
 * @return 限制在可用范围内的密度，单位 dpi。
 */
internal fun dashboardDisplayDpi(
    width: Int,
    height: Int,
): Int {
    require(width > 0 && height > 0) { "Dashboard dimensions must be positive" }
    return (minOf(width, height) * DisplayDensity.BASELINE_DPI / DisplayDensity.DASHBOARD_HEIGHT_DP)
        .coerceIn(DisplayDensity.MIN_DASHBOARD_DPI, DisplayDensity.MAX_DASHBOARD_DPI)
}

/**
 * 为应用区域提供足够逻辑空间，不增加车机编码分辨率。
 * @param appWidth 应用区域宽度，单位像素。
 * @param appHeight 应用区域高度，单位像素。
 * @param dashboardDpi 已校验的车屏密度，单位 dpi。
 * @return 应用屏密度；视图尚无尺寸时沿用车屏密度。
 */
internal fun dashboardAppDisplayDpi(
    appWidth: Int,
    appHeight: Int,
    dashboardDpi: Int,
): Int {
    require(dashboardDpi > 0) { "Dashboard density must be positive" }
    if (appWidth <= 0 || appHeight <= 0) return dashboardDpi
    val targetDpi =
        if (appWidth < appHeight) {
            minOf(
                appWidth * DisplayDensity.BASELINE_DPI / DisplayDensity.PORTRAIT_WIDTH_DP,
                appHeight * DisplayDensity.BASELINE_DPI / DisplayDensity.PORTRAIT_HEIGHT_DP,
            )
        } else {
            minOf(
                appWidth * DisplayDensity.BASELINE_DPI / DisplayDensity.LANDSCAPE_WIDTH_DP,
                appHeight * DisplayDensity.BASELINE_DPI / DisplayDensity.LANDSCAPE_HEIGHT_DP,
            )
        }
    return targetDpi.coerceIn(minOf(DisplayDensity.MIN_APP_DPI, dashboardDpi), dashboardDpi)
}

/** 像素与 dp 的换算基准及既有布局阈值，不按车机品牌调整。 */
private object DisplayDensity {
    /** Android 像素/dp 换算的基准密度，单位 dpi。 */
    const val BASELINE_DPI = 160

    /** 车机短边目标逻辑尺寸，单位 dp。 */
    const val DASHBOARD_HEIGHT_DP = 440

    /** 车屏允许的最低密度，单位 dpi。 */
    const val MIN_DASHBOARD_DPI = 96

    /** 车屏允许的最高密度，单位 dpi。 */
    const val MAX_DASHBOARD_DPI = 640

    /** 嵌入应用屏的常规最低密度，单位 dpi。 */
    const val MIN_APP_DPI = 120

    /** 竖向应用区域的目标宽度，单位 dp。 */
    const val PORTRAIT_WIDTH_DP = 360

    /** 竖向应用区域的目标高度，单位 dp。 */
    const val PORTRAIT_HEIGHT_DP = 580

    /** 横向应用区域的目标宽度，单位 dp。 */
    const val LANDSCAPE_WIDTH_DP = 700

    /** 横向应用区域的目标高度，单位 dp。 */
    const val LANDSCAPE_HEIGHT_DP = 560
}
