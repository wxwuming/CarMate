/** 车载显示区域的布局结果，供页面装配和响应式回归共用。 */
package com.wxwuming.carmate.ui.car.layout

/**
 * 自绘页面布局选择。
 * @constructor 保存侧栏与内容区的尺寸决策。
 * @param dockWidthDp 常驻控制侧栏宽度，单位 dp，随系统字号预留空间。
 * @param musicWidthDp 音乐侧栏宽度，单位 dp；null 表示将音乐放进主页滚动区域。
 */
internal class DashboardLayoutSpec(
    /** 常驻控制侧栏宽度，单位 dp。 */
    val dockWidthDp: Int,
    /** 音乐侧栏宽度，单位 dp；null 表示紧凑布局。 */
    val musicWidthDp: Int?,
)
