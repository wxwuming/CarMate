package com.wxwuming.carmate.ui.car

/**
 * CarMate 自绘车机仪表盘调色板：矿石与黑曜石中控台（Mineral & Obsidian Console）。
 * 日间采用暖矿石石材底 + 信号铜橙主控；夜间采用阳极黑曜石舱面 + 发光铜橙与翡翠绿状态。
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
                backdrop = intArrayOf(0xffebe8e0.toInt(), 0xfff3f2ee.toInt(), 0xffe6e3da.toInt()),
                dock = 0xfffaf9f6.toInt(),
                card = 0xfffaf9f6.toInt(),
                control = 0xffe8e6df.toInt(),
                text = 0xff141618.toInt(),
                muted = 0xff545961.toInt(),
                track = 0xffd5d1c7.toInt(),
                accent = 0xffbf420b.toInt(),
                onAccent = 0xffffffff.toInt(),
                charging = 0xff168a5b.toInt(),
                ripple = 0x24d45217,
            )

        val DARK =
            DashboardPalette(
                backdrop = intArrayOf(0xff090b0e.toInt(), 0xff0f1217.toInt(), 0xff0b0d10.toInt()),
                dock = 0xff13161b.toInt(),
                card = 0xff161a21.toInt(),
                control = 0xff1e232c.toInt(),
                text = 0xfff0f2f5.toInt(),
                muted = 0xff949ca8.toInt(),
                track = 0xff2c323d.toInt(),
                accent = 0xfff0642a.toInt(),
                onAccent = 0xff0b0d10.toInt(),
                charging = 0xff2bd185.toInt(),
                ripple = 0x33f0642a,
            )
    }
}
