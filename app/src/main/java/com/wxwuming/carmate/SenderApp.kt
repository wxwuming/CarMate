/** 初始化进程诊断、应用偏好与异常退出后的资源补偿。 */
package com.wxwuming.carmate

import android.app.Application
import android.util.Log
import com.wxwuming.carmate.audio.PhoneMediaVolume
import com.wxwuming.carmate.bt.DashboardA2dpGuard
import com.wxwuming.carmate.diagnostics.ConnectionDiagnostics
import com.wxwuming.carmate.diagnostics.SupportReport
import com.wxwuming.carmate.i18n.AppLanguage
import com.wxwuming.carmate.service.WifiLowLatencyForce
import com.wxwuming.carmate.settings.AppThemePrefs
import com.wxwuming.carmate.settings.VideoSourcePrefs
import com.wxwuming.carmate.util.DebugFileLog

/**
 * 进程级安全网：任一线程的未捕获异常只记录并让该线程结束，
 * 不再走默认处理器杀死整个进程（连接会话横跨多个后台线程，
 * 一个套接字异常不应毁掉全部链路与前台服务）。
 * 各线程自身仍应尽量用 try/catch 精确处理；这里是最后防线。
 */
open class SenderApp : Application() {
    /** 在进程入口登记恢复任务和诊断，无入参、无返回值。 */
    override fun onCreate() {
        super.onCreate()
        // 会话日志起点标记：日志文件跨进程累积（2MB 上限），导出默认只取本次启动
        // 之后的部分。必须在这里写（Application 是进程最早入口），晚于任何业务日志
        // 都会让它被算进「历史」。
        DebugFileLog.markSessionStart(this)
        ConnectionDiagnostics.initialize(this)
        PhoneMediaVolume.restoreAfterProcessStart(this) { DebugFileLog.append(this, it) }
        SupportReport.selectedVideoSource = { VideoSourcePrefs.get(it).id }
        // 上次进程被系统杀死时可能没走到 StreamingWifiLock.release()；Shizuku 就绪后恢复。
        WifiLowLatencyForce.restoreAfterCrash(this)
        DashboardA2dpGuard.restoreAfterCrash(this) { DebugFileLog.append(this, it) }
        // 界面语言：未选过时落到默认中文（不跟随系统语言）
        AppLanguage.applyAtStartup(this)
        AppThemePrefs.applySaved(this)
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { ConnectionDiagnostics.uncaught(thread, throwable) }
            Log.e(TAG, "未捕获异常（线程 ${thread.name}，已吞掉保进程）", throwable)
            // 不调用 previous：默认处理器会 killProcess 杀死整个 app
        }
    }

    companion object {
        private const val TAG = "CarPlaySender"
    }
}
