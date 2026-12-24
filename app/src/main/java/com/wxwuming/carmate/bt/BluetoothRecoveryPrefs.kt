/** 保存蓝牙静默协商实验的显式选择，不记录设备身份或配对材料。 */
package com.wxwuming.carmate.bt

import android.content.Context

/** 默认关闭的单次静默协商实验。 */
object BluetoothRecoveryPrefs {
    /** 通用设置的持久化文件名。 */
    private const val PREFS = "settings"

    /** 完全静默的入站 RFCOMM 是否允许一次协商探测。 */
    private const val KEY = "bt_silent_responder_probe"

    /** 未经实车复验前不自动改变既有协商开场。 */
    const val DEFAULT = false

    /** 读取实验选择；@param context 应用上下文；@return 当前是否明确开启。 */
    fun enabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, DEFAULT)

    /**
     * 保存实验选择，下条蓝牙链路读取。
     * @param context 应用上下文。
     * @param enabled 是否允许完全静默后的单次探测。
     * @return 无返回值。
     */
    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, enabled)
            .apply()
    }
}
