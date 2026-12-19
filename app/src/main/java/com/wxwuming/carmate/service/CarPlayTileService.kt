package com.wxwuming.carmate.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.wxwuming.carmate.MainActivity
import com.wxwuming.carmate.R
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.bt.AutoConnectPrefs
import com.wxwuming.carmate.diagnostics.ConnectionDiagnostics
import com.wxwuming.carmate.diagnostics.DiagnosticCode
import com.wxwuming.carmate.i18n.AppLanguage

/** 下拉快捷开关：一键查看投屏状态、发起连接或断开当前会话。 */
class CarPlayTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (SessionController.isSessionRunning()) {
            AutoConnectPrefs.recordManualStop(applicationContext)
            SessionController.disconnect(applicationContext, DiagnosticCode.USER_STOP)
            refresh()
            return
        }
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_QUICK_CONNECT, true)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending =
                PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_TILE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val text = AppLanguage.localized(this)
        val running = SessionController.isSessionRunning()
        val snapshot = ConnectionDiagnostics.timeline.snapshot()
        tile.label = text.getString(R.string.tile_connect_label)
        when {
            !running -> {
                tile.state = Tile.STATE_INACTIVE
                tile.subtitle = text.getString(R.string.tile_connect_sub_idle)
            }
            snapshot?.screenSuspended == true -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = text.getString(R.string.tile_connect_sub_borrowed)
            }
            SessionController.videoSender?.isRunning == true -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = text.getString(R.string.tile_connect_sub_connected)
            }
            else -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = text.getString(R.string.tile_connect_sub_connecting)
            }
        }
        tile.updateTile()
    }

    companion object {
        const val EXTRA_QUICK_CONNECT = "com.wxwuming.carmate.extra.QUICK_CONNECT"
        private const val REQUEST_CODE_TILE = 4101

        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, CarPlayTileService::class.java),
                )
            }
        }
    }
}
