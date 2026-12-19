package com.wxwuming.carmate.bt

import android.content.Context

/**
 * 「上车自动连接」开关（默认开）：车机蓝牙 ACL 连上时是否自动拉起会话。
 *
 * 与 `DisplayPrefs.screenOffOnConnect` 一起显示在「设置 → 显示」面板；
 * 由 [CarBluetoothReceiver] 在每次 ACL 广播时读取（进程可能刚被冷启动，没有缓存）。
 */
object AutoConnectPrefs {
    private const val PREFS = "settings"
    private const val KEY = "auto_connect_on_bt"
    private const val STOP_ADDRESS = "auto_connect_stop_address"
    private const val STOP_TIME = "auto_connect_stop_time"
    private const val KEY_RECONNECT_ON_DROP = "auto_reconnect_on_drop"
    private const val KEY_DISCONNECT_BT_PROFILES = "disconnect_bt_profiles_before_connect"

    /** 默认开：这是「拉开车门就自动连」的开关，用户主动关掉才停用。 */
    const val DEFAULT = true

    /** 异常断连后是否自动有限次重连（默认关，避免反复打扰或耗电）。 */
    const val RECONNECT_ON_DROP_DEFAULT = false

    /** 连接前是否先断开目标车机的通话/媒体蓝牙配置文件（默认关，不取消配对）。 */
    const val DISCONNECT_BT_PROFILES_DEFAULT = false

    fun enabled(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY, DEFAULT)

    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, enabled)
            .apply()
        // 关闭开关必须立即作废已经排队的自动启动。仅靠下一次 ACL 广播读取新偏好不够：
        // 服务和 Bg 线程可能已经启动，仍会在旧偏好下走到 startConnection。
        if (!enabled) AutoConnectRequests.cancelAll()
    }

    fun recordManualStop(context: Context) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(STOP_ADDRESS, TargetDevicePrefs.get(context)?.address)
            .putLong(STOP_TIME, System.currentTimeMillis())
            .apply()
    }

    fun clearManualStop(context: Context) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(STOP_ADDRESS)
            .remove(STOP_TIME)
            .apply()
    }

    fun isManualStopCoolingDown(
        context: Context,
        address: String? = TargetDevicePrefs.get(context)?.address,
    ): Boolean {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!preferences.contains(STOP_TIME)) return false
        return ManualDisconnectCooldown(preferences.getString(STOP_ADDRESS, null), preferences.getLong(STOP_TIME, 0L))
            .blocks(address, System.currentTimeMillis())
    }

    fun reconnectOnDropEnabled(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_RECONNECT_ON_DROP, RECONNECT_ON_DROP_DEFAULT)

    fun setReconnectOnDropEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RECONNECT_ON_DROP, enabled)
            .apply()
    }

    fun disconnectProfilesBeforeConnect(context: Context): Boolean =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DISCONNECT_BT_PROFILES, DISCONNECT_BT_PROFILES_DEFAULT)

    fun setDisconnectProfilesBeforeConnect(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISCONNECT_BT_PROFILES, enabled)
            .apply()
    }
}
