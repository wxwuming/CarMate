package com.wxwuming.carmate.settings

import android.content.Context

/**
 * 「媒体」偏好：上车（CarWith 连接建立）时是否允许自动播放手机音乐。
 *
 * 默认**开**：保持既有行为，车机/CarWith 自己恢复的媒体照常播放。
 * 关闭后，CarMate在连接后的短窗口内拦下车机的自动播放键，并在音乐自行开始时
 * 暂停一次；连接前已经在播放的音乐保持不变，之后仍可在车机上手动播放。
 */
object MediaPrefs {
    /** 手动点「启动连接」时的默认音频策略：每次询问、始终开启声音、或始终仅视频。 */
    enum class DefaultAudioMode(
        val id: String,
    ) {
        ASK("ask"),
        ENABLE("enable"),
        VIDEO_ONLY("video_only"),
        ;

        companion object {
            fun fromId(id: String?): DefaultAudioMode = entries.firstOrNull { it.id == id } ?: ASK
        }
    }

    const val AUTO_PLAY_ON_CONNECT_DEFAULT = true
    const val DASHBOARD_SILENT_PROJECTION_DEFAULT = false
    const val EXPERIMENTAL_SHELL_MAIN_AUDIO_DEFAULT = false
    const val EXPERIMENTAL_MIC_UPLINK_DEFAULT = false
    const val EXPERIMENTAL_CALL_AUDIO_FOCUS_DEFAULT = false

    private const val PREFS_NAME = "settings"
    private const val KEY_AUTO_PLAY_ON_CONNECT = "auto_play_on_connect"
    private const val KEY_DEFAULT_AUDIO_MODE = "default_audio_mode"
    private const val KEY_DASHBOARD_SILENT_PROJECTION = "dashboard_silent_projection"
    private const val KEY_EXPERIMENTAL_SHELL_MAIN_AUDIO = "exp_shell_main_audio"
    private const val KEY_EXPERIMENTAL_MIC_UPLINK = "exp_mic_uplink"
    private const val KEY_EXPERIMENTAL_CALL_AUDIO_FOCUS = "exp_call_audio_focus"

    fun autoPlayOnConnect(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_PLAY_ON_CONNECT, AUTO_PLAY_ON_CONNECT_DEFAULT)

    fun setAutoPlayOnConnect(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_PLAY_ON_CONNECT, enabled)
            .apply()
    }

    fun defaultAudioMode(context: Context): DefaultAudioMode =
        DefaultAudioMode.fromId(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_DEFAULT_AUDIO_MODE, null),
        )

    fun setDefaultAudioMode(
        context: Context,
        mode: DefaultAudioMode,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEFAULT_AUDIO_MODE, mode.id)
            .apply()
    }

    /** 自绘车机 UI 开启声音时，是否优先尝试通过 Shizuku 静默领取 MediaProjection 令牌（失败回退）。 */
    fun dashboardSilentProjection(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DASHBOARD_SILENT_PROJECTION, DASHBOARD_SILENT_PROJECTION_DEFAULT)

    fun setDashboardSilentProjection(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DASHBOARD_SILENT_PROJECTION, enabled)
            .apply()
    }

    /** 实验：自绘 UI 通过 Shizuku AudioPolicy 捕获主媒体音频（绕过 MediaProjection 弹窗；默认关）。 */
    fun experimentalShellMainAudio(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXPERIMENTAL_SHELL_MAIN_AUDIO, EXPERIMENTAL_SHELL_MAIN_AUDIO_DEFAULT)

    fun setExperimentalShellMainAudio(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EXPERIMENTAL_SHELL_MAIN_AUDIO, enabled)
            .apply()
    }

    /** 实验：车机麦克风上行（AirPlay speechRecognition input=true → CarLife VOICE；默认关）。 */
    fun experimentalMicUplink(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXPERIMENTAL_MIC_UPLINK, EXPERIMENTAL_MIC_UPLINK_DEFAULT)

    fun setExperimentalMicUplink(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EXPERIMENTAL_MIC_UPLINK, enabled)
            .apply()
    }

    /** 实验：通话状态联动（通知车机 phoneCall 状态并暂停/恢复媒体音频焦点；默认关）。 */
    fun experimentalCallAudioFocus(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXPERIMENTAL_CALL_AUDIO_FOCUS, EXPERIMENTAL_CALL_AUDIO_FOCUS_DEFAULT)

    fun setExperimentalCallAudioFocus(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EXPERIMENTAL_CALL_AUDIO_FOCUS, enabled)
            .apply()
    }
}
