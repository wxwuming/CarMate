/** 提供不持有 Surface 或 Activity 的应用屏快照，用于尺寸、输入和显示归属核对。 */
package com.wxwuming.carmate.ui.car.projection

/**
 * 当前会话拥有的应用显示屏。
 * @constructor 保存显示屏身份与已经生效的尺寸。
 * @param id Android 显示屏 ID，必须为正。
 * @param size 已成功应用的像素尺寸和密度。
 */
internal class DashboardDisplayState(
    /** 显示屏 ID，不随临时纹理重建而变化。 */
    val id: Int,
    /** 当前已生效的屏幕配置。 */
    val size: DashboardDisplaySize,
) {
    init {
        require(id > 0) { "Expected a dashboard application display" }
    }

    /** 当前屏幕宽度，单位像素。 */
    val width: Int get() = size.width

    /** 当前屏幕高度，单位像素。 */
    val height: Int get() = size.height

    /** 当前逻辑密度，单位 dpi。 */
    val dpi: Int get() = size.dpi
}
