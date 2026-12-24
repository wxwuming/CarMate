/** 存取投屏画质、显示主题和手动键位校准偏好。 */
package com.wxwuming.carmate.settings

import android.content.Context

/**
 * 「显示」面板偏好：视频流/虚拟屏的分辨率缩放与目标帧率。
 *
 * - 分辨率缩放（30%–160%）：按车机通告分辨率的百分比生成流画布与虚拟屏，
 *   密度同步缩放（逻辑布局不变，只改像素量）。**仅下次连接生效**——
 *   编码器与全部虚拟屏按会话建立时的尺寸创建，运行中改无意义。
 * - 帧率（30/60）：合成器出帧节奏上限，运行中可实时切换。
 *
 * 「实际生效值」由 SessionController 在会话建立时记录（activeScalePercent /
 * activeTargetFps），英雄卡显示运行时值而非偏好值。
 */
object DisplayPrefs {
    const val SCALE_MIN = 30
    const val SCALE_MAX = 160
    const val SCALE_STEP = 5
    const val SCALE_DEFAULT = 100

    const val FPS_DEFAULT = 30

    /** 连接时真息屏（物理面板断电）默认值。 */
    // 默认**关**（2026-10-24 用户要求）：连接成功就断面板对多数人太激进，
    // 想要的人在 设置→显示 手动开启（开关保留，只改默认值）
    const val SCREEN_OFF_DEFAULT = false

    /** HID 原始报文日志默认值：默认关（校准键位时临时打开，避免刷屏）。 */
    const val HID_RAW_LOG_DEFAULT = false

    /** 自绘车机 UI 主题模式：跟随车机日夜信号、跟随手机系统、始终浅色或始终深色。 */
    enum class DashboardThemeMode(
        val id: String,
    ) {
        FOLLOW_VEHICLE("follow_vehicle"),
        FOLLOW_PHONE("follow_phone"),
        LIGHT("light"),
        DARK("dark"),
        ;

        companion object {
            fun fromId(id: String?): DashboardThemeMode = entries.firstOrNull { it.id == id } ?: FOLLOW_VEHICLE
        }
    }

    /** 根据主题模式、车机日夜信号（可为空）与手机系统深色状态，计算自绘 UI 是否使用深色主题。 */
    fun resolveDashboardNightMode(
        mode: DashboardThemeMode,
        vehicleNightMode: Boolean?,
        phoneNightMode: Boolean,
    ): Boolean =
        when (mode) {
            DashboardThemeMode.FOLLOW_VEHICLE -> vehicleNightMode ?: phoneNightMode
            DashboardThemeMode.FOLLOW_PHONE -> phoneNightMode
            DashboardThemeMode.LIGHT -> false
            DashboardThemeMode.DARK -> true
        }

    private const val PREFS_NAME = "settings"
    private const val KEY_SCALE = "display_scale_percent"
    private const val KEY_FPS = "display_fps"
    private const val KEY_SCREEN_OFF = "screen_off_on_connect"
    private const val KEY_HID_RAW_LOG = "hid_raw_log"
    private const val KEY_DASHBOARD_THEME_MODE = "dashboard_theme_mode"

    /**
     * 读取方向盘、旋钮及未识别 HID 报告的手动校准开关。
     * @param context 用于读取显示偏好的应用上下文。
     * @return 是否记录校准字节，正常触摸不使用该开关记录操作。
     */
    fun hidRawLog(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HID_RAW_LOG, HID_RAW_LOG_DEFAULT)

    fun setHidRawLog(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HID_RAW_LOG, enabled)
            .apply()
        com.wxwuming.carmate.input.HidNavigation.rawLogEnabled = enabled
    }

    /**
     * 连接时真息屏（默认开）：会话建立后把物理面板硬件断电（同 scrcpy `-S`），
     * 系统保持唤醒、虚拟屏照常渲染；关闭则只用暗幕。
     * 切换在会话中立即生效（见 SessionController.applyScreenOffPreference）。
     */
    fun screenOffOnConnect(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SCREEN_OFF, SCREEN_OFF_DEFAULT)

    fun setScreenOffOnConnect(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCREEN_OFF, enabled)
            .apply()
    }

    /** 流分辨率缩放百分比（30–160，步进 5；默认 100）。 */
    fun scalePercent(context: Context): Int =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SCALE, SCALE_DEFAULT)
            .coerceIn(SCALE_MIN, SCALE_MAX)

    fun setScalePercent(
        context: Context,
        percent: Int,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SCALE, percent.coerceIn(SCALE_MIN, SCALE_MAX))
            .apply()
    }

    /** 目标帧率（30/60；驱动合成器出帧节奏，运行中切换实时生效）。 */
    fun fps(context: Context): Int =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_FPS, FPS_DEFAULT)

    fun setFps(
        context: Context,
        fps: Int,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_FPS, if (fps >= 60) 60 else 30)
            .apply()
    }

    /** 自绘车机 UI 的日夜主题模式（默认跟随车机，无信号时回退手机系统）。 */
    fun dashboardThemeMode(context: Context): DashboardThemeMode =
        DashboardThemeMode.fromId(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_DASHBOARD_THEME_MODE, null),
        )

    fun setDashboardThemeMode(
        context: Context,
        mode: DashboardThemeMode,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DASHBOARD_THEME_MODE, mode.id)
            .apply()
    }
}
