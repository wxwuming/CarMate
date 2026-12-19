package com.wxwuming.carmate.service

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.wxwuming.carmate.R
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.i18n.AppLanguage
import com.wxwuming.carmate.settings.DisplayPrefs

/** 下拉快捷开关：一键切换「连接时真息屏」，会话中立即生效。 */
class ScreenOffTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        val next = !DisplayPrefs.screenOffOnConnect(applicationContext)
        DisplayPrefs.setScreenOffOnConnect(applicationContext, next)
        SessionController.applyScreenOffPreference(next)
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val text = AppLanguage.localized(this)
        val enabled = DisplayPrefs.screenOffOnConnect(applicationContext)
        tile.label = text.getString(R.string.tile_screen_off_label)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle =
            text.getString(
                if (enabled) R.string.tile_screen_off_sub_on else R.string.tile_screen_off_sub_off,
            )
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, ScreenOffTileService::class.java),
                )
            }
        }
    }
}
