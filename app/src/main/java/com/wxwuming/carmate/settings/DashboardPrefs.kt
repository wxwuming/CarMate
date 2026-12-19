package com.wxwuming.carmate.settings

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import com.wxwuming.carmate.R

/**
 * 自绘仪表盘持久化偏好（默认导航地图与默认音乐播放器）。
 *
 * 使用应用级 SharedPreferences 并以 commit() 同步落盘，避免 Activity 随虚拟屏销毁或
 * 进程被划卡强停（SwipeUpClean）时丢失刚切换的地图/播放器选择；同时兼容迁移旧版
 * `ui.car.CarDashboardActivity` 偏好文件。
 */
internal object DashboardPrefs {
    private const val PREFS_NAME = "dashboard_prefs"
    private const val LEGACY_ACTIVITY_PREFS = "ui.car.CarDashboardActivity"
    private const val KEY_HOME_MAP = "home_map"
    private const val KEY_PREFERRED_PLAYER = "music_player_package"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun legacyPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(LEGACY_ACTIVITY_PREFS, Context.MODE_PRIVATE)

    fun homeMapPackage(context: Context): String? = readWithLegacyFallback(prefs(context), legacyPrefs(context), KEY_HOME_MAP)

    fun setHomeMapPackage(
        context: Context,
        packageName: String,
    ): Boolean = writeSync(prefs(context), KEY_HOME_MAP, packageName)

    fun preferredPlayerPackage(context: Context): String? =
        readWithLegacyFallback(prefs(context), legacyPrefs(context), KEY_PREFERRED_PLAYER)

    fun setPreferredPlayerPackage(
        context: Context,
        packageName: String,
    ): Boolean = writeSync(prefs(context), KEY_PREFERRED_PLAYER, packageName)

    internal fun readWithLegacyFallback(
        primary: SharedPreferences,
        legacy: SharedPreferences?,
        key: String,
    ): String? {
        val current = primary.getString(key, null)?.takeIf { it.isNotBlank() }
        if (current != null) return current
        val migrated = legacy?.getString(key, null)?.takeIf { it.isNotBlank() } ?: return null
        writeSync(primary, key, migrated)
        return migrated
    }

    @SuppressLint("ApplySharedPref")
    internal fun writeSync(
        preferences: SharedPreferences,
        key: String,
        value: String,
    ): Boolean = preferences.edit().putString(key, value).commit()

    internal fun resolveHomeMap(
        savedPackage: String?,
        installedMaps: List<Pair<Int, ComponentName>>,
    ): ComponentName? = resolveHomeMap(savedPackage, installedMaps) { it.packageName }

    internal fun <T> resolveHomeMap(
        savedPackage: String?,
        installedMaps: List<Pair<Int, T>>,
        packageNameOf: (T) -> String,
    ): T? {
        val normalized = savedPackage?.trim()?.takeIf { it.isNotEmpty() }
        return installedMaps.firstOrNull { packageNameOf(it.second) == normalized }?.second
            ?: installedMaps.firstOrNull { it.first == R.string.car_amap }?.second
            ?: installedMaps.firstOrNull()?.second
    }
}
