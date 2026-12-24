/** 自绘状态栏使用的单 SIM 展示快照，不包含电话号码或运营商标识。 */
package com.wxwuming.carmate.ui.car.status

/**
 * 一张活动 SIM 的显示数据。
 * @constructor 创建不可变的 SIM 状态快照。
 * @param slot 系统卡槽序号，从 0 开始。
 * @param level 系统信号格数，范围 0–4，null 表示未知。
 * @param generation 系统提供的网络代际标签，null 表示未知。
 */
internal data class DashboardSimSignal(
    /** 系统卡槽序号，从 0 开始。 */
    val slot: Int,
    /** 信号格数，范围 0–4，null 表示未知。 */
    val level: Int?,
    /** 网络代际标签；未知时不推断 4G 或 5G。 */
    val generation: String?,
)
