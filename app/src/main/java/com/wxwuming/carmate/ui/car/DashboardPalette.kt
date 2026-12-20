/** 自绘车机的日夜语义色定义，与页面组件和媒体逻辑分离。 */
package com.wxwuming.carmate.ui.car

/**
 * CarMate 自绘车机仪表盘调色板：简约轻盈（Airy Minimalist — Cloud & Mist / Midnight Mist）。
 * 日间采用清透云雾白 + 地平线青强调；夜间采用静谧雾夜炭灰 + 柔和雾青与青翠状态，夜间不刺眼。
 * @constructor 创建日间或夜间的语义色组。
 * @param backdrop 全屏背景色，ARGB。
 * @param dock 侧栏表面色，ARGB。
 * @param card 内容表面色，ARGB。
 * @param control 次要控件表面色，ARGB。
 * @param text 主要文字与图标色，ARGB。
 * @param muted 次要文字色，ARGB。
 * @param track 状态轨道及边框色，ARGB。
 * @param accent 主要操作和有效信号色，ARGB。
 * @param onAccent 强调表面上的文字图标色，ARGB。
 * @param charging 充电状态色，ARGB。
 * @param ripple 触控涟漪色，含透明度，ARGB。
 */
internal class DashboardPalette(
    /** 全屏背景色，ARGB。 */
    val backdrop: Int,
    /** 侧栏表面色，ARGB。 */
    val dock: Int,
    /** 内容表面色，ARGB。 */
    val card: Int,
    /** 次要控件表面色，ARGB。 */
    val control: Int,
    /** 主要文字与图标色，ARGB。 */
    val text: Int,
    /** 次要文字色，ARGB。 */
    val muted: Int,
    /** 状态轨道及边框色，ARGB。 */
    val track: Int,
    /** 主要操作和有效信号色，ARGB。 */
    val accent: Int,
    /** 强调表面上的文字图标色，ARGB。 */
    val onAccent: Int,
    /** 充电状态色，ARGB。 */
    val charging: Int,
    /** 触控涟漪色，含透明度，ARGB。 */
    val ripple: Int,
) {
    companion object {
        /** 明亮座舱的日间调色板。 */
        val LIGHT =
            DashboardPalette(
                backdrop = 0xfff6f8fa.toInt(),
                dock = 0xffffffff.toInt(),
                card = 0xffffffff.toInt(),
                control = 0xffedf1f5.toInt(),
                text = 0xff161b22.toInt(),
                muted = 0xff525c68.toInt(),
                track = 0xffdce2e8.toInt(),
                accent = 0xff0b6e7f.toInt(),
                onAccent = 0xffffffff.toInt(),
                charging = 0xff168a62.toInt(),
                ripple = 0x1e0e7c90,
            )

        /** 夜间座舱的低眩光调色板。 */
        val DARK =
            DashboardPalette(
                backdrop = 0xff0e1116.toInt(),
                dock = 0xff151921.toInt(),
                card = 0xff181d27.toInt(),
                control = 0xff202633.toInt(),
                text = 0xffedf1f5.toInt(),
                muted = 0xff96a0ad.toInt(),
                track = 0xff2a313e.toInt(),
                accent = 0xff38b2c6.toInt(),
                onAccent = 0xff0e1116.toInt(),
                charging = 0xff34c78a.toInt(),
                ripple = 0x2938b2c6,
            )
    }
}
