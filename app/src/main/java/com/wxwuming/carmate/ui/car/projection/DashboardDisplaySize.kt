/** 定义应用虚拟屏的有效像素尺寸和密度，供显示生命周期与 Android 适配层共用。 */
package com.wxwuming.carmate.ui.car.projection

/**
 * 一次完整的应用屏配置。
 * @constructor 校验并保存屏幕配置。
 * @param width 宽度，单位像素，必须为正。
 * @param height 高度，单位像素，必须为正。
 * @param dpi 逻辑密度，单位 dpi，必须为正。
 */
internal data class DashboardDisplaySize(
    /** 屏幕宽度，单位像素。 */
    val width: Int,
    /** 屏幕高度，单位像素。 */
    val height: Int,
    /** 逻辑密度，单位 dpi。 */
    val dpi: Int,
) {
    init {
        require(width > 0 && height > 0 && dpi > 0) { "Dashboard display dimensions and density must be positive" }
    }
}
