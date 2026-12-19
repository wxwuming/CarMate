/** CarMate Compose 主界面不可变状态模型。 */
package com.wxwuming.carmate.ui.compose.state

import androidx.compose.runtime.Immutable
import com.wxwuming.carmate.diagnostics.ConnectionProgress

/** 顶层四个导航目的地。 */
enum class CarMateDestination {
    DRIVE,
    GARAGE,
    LAB,
    SETTINGS,
}

/** 连接主状态。 */
enum class DriveConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
}

/** 连接进度单步展示模型。 */
@Immutable
data class ConnectionStepItem(
    val label: String,
    val state: ConnectionProgress.StepState,
)

/** 连接准备清单单项。 */
@Immutable
data class ReadinessCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val ready: Boolean,
)

/** 主界面完整状态快照：由 MainActivity 每秒对账及用户交互驱动更新。 */
@Immutable
data class CarMateUiState(
    val destination: CarMateDestination = CarMateDestination.DRIVE,
    val deviceSubtitle: String = "",
    val shizukuReady: Boolean = false,
    val shizukuStatusText: String = "",
    val shizukuBadgeText: String = "",
    val connectionState: DriveConnectionState = DriveConnectionState.IDLE,
    val heroTitle: String = "",
    val heroSubtitle: String = "",
    val heroWarning: Boolean = false,
    val startupCheckRunning: Boolean = false,
    val showReconnectGuidance: Boolean = false,
    val residualDisplayCount: Int = 0,
    val liveStatsText: String = "",
    val screenBorrowed: Boolean = false,
    val audioActive: Boolean = false,
    val audioTagText: String = "",
    val videoSourceLabel: String = "",
    val usesCarWith: Boolean = true,
    val diagnosticSummary: String = "",
    val hasDiagnosticReport: Boolean = false,
    val progressSteps: List<ConnectionStepItem> = emptyList(),
    val progressDetail: String = "",
    val readyCount: Int = 0,
    val readinessItems: List<ReadinessCheckItem> = emptyList(),
    // 车库（Garage）状态
    val targetDeviceName: String? = null,
    val btDesc: String = "",
    val btBadgeText: String = "",
    val btBadgeReady: Boolean = false,
    val btPickVisible: Boolean = true,
    val btIdentityReady: Boolean = false,
    val btIdentityBadgeText: String = "",
    val btIdentityDesc: String = "",
    val receiverDetectionDesc: String = "",
    val vehiclePresetDesc: String = "",
    val hotspotSsid: String = "",
    val carNetworkPreferred: Boolean = false,
    val networkPrefDesc: String = "",
    val audioDesc: String = "",
    val audioActionText: String = "",
    val audioReady: Boolean = false,
    // 诊断（Lab）状态
    val carLifeSelfTestRunning: Boolean = false,
    val carLifeSelfTestDesc: String = "",
    val externalHuRunning: Boolean = false,
    val externalHuDesc: String = "",
    val notificationAccessGranted: Boolean = false,
    val notificationAccessDesc: String = "",
    val hidRawLogEnabled: Boolean = false,
    val logEnabled: Boolean = true,
    val logLines: List<String> = emptyList(),
    val shellStateText: String = "",
    // 设置（Settings）状态
    val alwaysOnEnabled: Boolean = true,
    val autoPlayMusicEnabled: Boolean = false,
    val appThemeMode: com.wxwuming.carmate.settings.AppThemePrefs.Mode =
        com.wxwuming.carmate.settings.AppThemePrefs.Mode.SYSTEM,
    val languageLabel: String = "",
    val appVersionLabel: String = "",
    val showRemoteBridgeEntry: Boolean = false,
    val showWiredUsbEntry: Boolean = false,
    // 轻量提示条
    val snackbarMessage: String? = null,
    val snackbarSeq: Long = 0L,
)
