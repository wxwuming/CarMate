/** 定义一次车机手势固定使用的显示屏与坐标快照，避免中途切换目标。 */
package com.wxwuming.carmate.ui.car.projection

import android.graphics.Rect

/**
 * 按下到抬起期间使用的输入目标。
 * @constructor 保存手势开始时的坐标映射。
 * @param id Android 目标显示屏 ID。
 * @param bounds 在编码车屏中的内容区域，单位像素。
 * @param width 目标显示屏宽度，单位像素。
 * @param height 目标显示屏高度，单位像素。
 */
internal class DashboardTouchTarget(
    /** Android 目标显示屏 ID。 */
    val id: Int,
    /** 手势开始时的内容区域，后续布局不修改此快照。 */
    val bounds: Rect,
    /** 目标宽度，单位像素。 */
    val width: Int,
    /** 目标高度，单位像素。 */
    val height: Int,
) {
    init {
        require(id > 0 && width > 0 && height > 0 && !bounds.isEmpty) { "Invalid dashboard touch target" }
    }
}
