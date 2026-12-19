package com.wxwuming.carmate.ui.car

/**
 * CarMate 自绘车机仪表盘调色板：简约轻盈（Airy Minimalist — Cloud & Mist / Midnight Mist）。
 * 日间采用清透云雾白 + 地平线青强调；夜间采用静谧雾夜炭灰 + 柔和雾青与青翠状态，夜间不刺眼。
 */
internal class DashboardPalette(
    val backdrop: IntArray,
    val dock: Int,
    val card: Int,
    val control: Int,
    val text: Int,
    val muted: Int,
    val track: Int,
    val accent: Int,
    val onAccent: Int,
    val charging: Int,
    val ripple: Int,
) {
    companion object {
        val LIGHT =
            DashboardPalette(
                backdrop = intArrayOf(0xfff1f5f8.toInt(), 0xfff6f8fa.toInt(), 0xffebf1f5.toInt()),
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

        val DARK =
            DashboardPalette(
                backdrop = intArrayOf(0xff0c0f14.toInt(), 0xff0e1116.toInt(), 0xff11161e.toInt()),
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
