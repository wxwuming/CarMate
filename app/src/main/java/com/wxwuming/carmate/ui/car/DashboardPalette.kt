package com.wxwuming.carmate.ui.car

/** CarMate（车伴）自绘车机桌面 HyperOS 智能座舱调色板（日间柔和云雾白 / 夜间深邃石墨黑 + 亮海蓝强调）。 */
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
                backdrop = intArrayOf(0xffdce8f7.toInt(), 0xfff2f6fb.toInt(), 0xffe5edf7.toInt()),
                dock = 0xffffffff.toInt(),
                card = 0xffffffff.toInt(),
                control = 0xffedf2f8.toInt(),
                text = 0xff1a1c1e.toInt(),
                muted = 0xff626b76.toInt(),
                track = 0xffd5dde8.toInt(),
                accent = 0xff0b74e5.toInt(),
                onAccent = 0xffffffff.toInt(),
                charging = 0xff16b777.toInt(),
                ripple = 0x260d84ff,
            )

        val DARK =
            DashboardPalette(
                backdrop = intArrayOf(0xff070b12.toInt(), 0xff101824.toInt(), 0xff0a0f18.toInt()),
                dock = 0xff161c26.toInt(),
                card = 0xff1a212d.toInt(),
                control = 0xff263042.toInt(),
                text = 0xfff2f6fc.toInt(),
                muted = 0xff93a0b2.toInt(),
                track = 0xff3b475c.toInt(),
                accent = 0xff3b9eff.toInt(),
                onAccent = 0xff081829.toInt(),
                charging = 0xff22c984.toInt(),
                ripple = 0x3b4da3ff,
            )
    }
}
