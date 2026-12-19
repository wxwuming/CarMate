/** 应用外观主题偏好（跟随系统 / 始终浅色 / 始终深色）。 */
package com.wxwuming.carmate.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object AppThemePrefs {
    enum class Mode(
        val id: String,
        val nightMode: Int,
    ) {
        SYSTEM("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO),
        DARK("dark", AppCompatDelegate.MODE_NIGHT_YES),
        ;

        companion object {
            fun fromId(id: String?): Mode = entries.firstOrNull { it.id == id } ?: SYSTEM
        }
    }

    private const val PREFS = "settings"
    private const val KEY_APP_THEME = "app_theme_mode"

    fun mode(context: Context): Mode =
        Mode.fromId(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_APP_THEME, null),
        )

    fun setMode(
        context: Context,
        mode: Mode,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_THEME, mode.id)
            .apply()
        AppCompatDelegate.setDefaultNightMode(mode.nightMode)
    }

    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(mode(context).nightMode)
    }
}
