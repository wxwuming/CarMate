/** CarMate Compose 主界面所有用户交互契约，解耦 UI 与 Activity/SessionController。 */
package com.wxwuming.carmate.ui.compose.state

/** 由 MainActivity 实现并注入到 Compose 顶层树。 */
interface CarMateActions {
    fun onSelectDestination(destination: CarMateDestination)

    // 驾驶台（Drive）
    fun onPrimaryAction()

    fun onPickVideoSource()

    fun onReclaimScreen()

    fun onCleanResidualDisplays()

    fun onDimNow()

    fun onExportDiagnostics(allHistory: Boolean)

    // 车库（Garage）
    fun onPickTargetDevice()

    fun onOpenReceiverDetection()

    fun onOpenVehiclePreset()

    fun onHotspotSsidChange(ssid: String)

    fun onOpenWlanSettings()

    fun onAudioAction()

    fun onToggleCarNetwork(carPreferred: Boolean)

    fun onOpenShizuku()

    fun onEditBtIdentity()

    fun onOpenCarWithSettings()

    // 诊断（Lab）
    fun onToggleCarLifeSelfTest()

    fun onToggleExternalHu()

    fun onOpenNotificationAccess()

    fun onOpenBtSnoop()

    fun onToggleHidRawLog(enabled: Boolean)

    fun onToggleLogEnabled(enabled: Boolean)

    fun onClearLog()

    fun onCopyLog()

    fun onRefreshShellState()

    fun onResetShellState()

    // 设置（Settings）
    fun onOpenCarDisplaySettings()

    fun onToggleAlwaysOn(enabled: Boolean)

    fun onToggleAutoPlayMusic(enabled: Boolean)

    fun onSelectAppTheme(mode: com.wxwuming.carmate.settings.AppThemePrefs.Mode)

    fun onPickLanguage()

    fun onCheckUpdates()

    fun onOpenDisclaimer()

    fun onOpenRemoteBridge()

    fun onOpenWiredUsb()
}
