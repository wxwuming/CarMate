/** 定义经过坐标映射的稳定触点，供手势状态机和系统注入共用。 */
package com.wxwuming.carmate.input

/**
 * 单个活动触点的值快照，ID在一段手势中保持不变。
 * @constructor 保存触点ID与目标显示屏坐标。
 * @param id Android触点ID，不是当前数组下标。
 * @param x 目标显示屏横坐标，单位像素。
 * @param y 目标显示屏纵坐标，单位像素。
 */
internal data class TouchPoint(
    /** 当前手势内稳定的触点ID。 */
    val id: Int,
    /** 目标横坐标，单位像素。 */
    val x: Int,
    /** 目标纵坐标，单位像素。 */
    val y: Int,
)
