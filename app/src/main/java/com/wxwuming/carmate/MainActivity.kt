/** 手机连接主页及当前会话状态展示（Jetpack Compose 简约轻盈重构版）。 */
package com.wxwuming.carmate

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.wxwuming.carmate.bt.TargetDevicePrefs
import com.wxwuming.carmate.carlife.CarLifeDiagnostics
import com.wxwuming.carmate.carlife.CarLifeLauncher
import com.wxwuming.carmate.carlife.ExternalHuController
import com.wxwuming.carmate.compat.CompatibilityPrefs
import com.wxwuming.carmate.compat.ReceiverDetection
import com.wxwuming.carmate.compat.ReceiverDetectionRuntime
import com.wxwuming.carmate.compat.VehiclePreset
import com.wxwuming.carmate.compat.VehiclePresetRuntime
import com.wxwuming.carmate.diagnostics.ConnectionDiagnostics
import com.wxwuming.carmate.diagnostics.ConnectionProgress
import com.wxwuming.carmate.diagnostics.DiagnosticCode
import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import com.wxwuming.carmate.diagnostics.DiagnosticText
import com.wxwuming.carmate.i18n.AppLanguage
import com.wxwuming.carmate.legal.DisclaimerDialog
import com.wxwuming.carmate.legal.DisclaimerPrefs
import com.wxwuming.carmate.legal.needsDisclaimerAtLaunch
import com.wxwuming.carmate.media.MediaSessionsState
import com.wxwuming.carmate.media.NotificationAccess
import com.wxwuming.carmate.service.BatteryExemption
import com.wxwuming.carmate.service.CarPlayService
import com.wxwuming.carmate.service.ExternalHuService
import com.wxwuming.carmate.settings.AppThemePrefs
import com.wxwuming.carmate.settings.DisplayPrefs
import com.wxwuming.carmate.settings.InternetNetwork
import com.wxwuming.carmate.settings.InternetNetworkPrefs
import com.wxwuming.carmate.settings.MediaPrefs
import com.wxwuming.carmate.settings.VideoSource
import com.wxwuming.carmate.settings.VideoSourcePrefs
import com.wxwuming.carmate.shizuku.CarInputClient
import com.wxwuming.carmate.shizuku.Shell
import com.wxwuming.carmate.shizuku.ShizukuGate
import com.wxwuming.carmate.ui.BtIdentityDialog
import com.wxwuming.carmate.ui.DarkMessageDialog
import com.wxwuming.carmate.ui.LogExportController
import com.wxwuming.carmate.ui.PanelWindow
import com.wxwuming.carmate.ui.ReceiverDetectionDialog
import com.wxwuming.carmate.ui.ScreenDimmer
import com.wxwuming.carmate.ui.TargetPickerController
import com.wxwuming.carmate.ui.WhatsNewDialog
import com.wxwuming.carmate.ui.compose.screens.CarMateApp
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateDestination
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.state.ConnectionStepItem
import com.wxwuming.carmate.ui.compose.state.DriveConnectionState
import com.wxwuming.carmate.ui.compose.state.ReadinessCheckItem
import com.wxwuming.carmate.ui.compose.theme.CarMateTheme
import com.wxwuming.carmate.ui.reconnectGuidanceBlock
import com.wxwuming.carmate.update.WhatsNew
import com.wxwuming.carmate.util.Bg
import com.wxwuming.carmate.util.DeviceIdentity
import com.wxwuming.carmate.util.LogExporter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 手机侧主入口：由 Jetpack Compose [CarMateApp] 承载四目的地轻盈界面（驾驶台 / 车库 / 诊断 / 设置）。
 * 会话管线与日志缓冲归进程级 [SessionController] 持有，Activity 只负责挂屏与用户交互。
 */
class MainActivity : AppCompatActivity() {
    private companion object {
        const val KEY_DISCLAIMER_DEADLINE = "disclaimer_deadline"
        const val EXTRA_QUICK_CONNECT = "com.wxwuming.carmate.extra.QUICK_CONNECT"
        const val MAX_UI_LOG_LINES = 500
    }

    private var uiState by mutableStateOf(CarMateUiState())
    private val uiLogBuffer = ArrayDeque<String>()
    private var snackSeq = 0L

    @Volatile private var btIdentityProbeRunning = false
    private var lastHeroState: DriveConnectionState? = null
    private var connectedAt = 0L
    private var lastInternetCheckAt = 0L
    private var internetHint: Int? = null
    private var startupCheckRunning = false
    private var pendingResidualDisplays: List<Pair<Int, String>>? = null
    private var lastSentFrames = 0L
    private var disclaimerDeadlineAt = 0L
    private var batteryPromptShown = false

    private var activeDisclaimer: androidx.appcompat.app.AlertDialog? = null
    private var activeWhatsNew: androidx.appcompat.app.AlertDialog? = null
    private var wifiJoinDialog: androidx.appcompat.app.AlertDialog? = null
    private val dialogRequestIds = ConcurrentHashMap<Long, androidx.appcompat.app.AlertDialog>()
    private var receiverDetectionDialog: androidx.appcompat.app.AlertDialog? = null
    private var pendingDetectionTarget: TargetDevicePrefs.Target? = null

    private var shizukuPermissionListener: rikka.shizuku.Shizuku.OnRequestPermissionResultListener? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val pendingStartAfterBtPermission = AtomicBoolean(false)
    private val pendingStartAfterProjection = AtomicBoolean(false)
    private val pendingStartAfterLocationPermission = AtomicBoolean(false)

    private val logExporter =
        LogExportController(
            this,
            object : LogExportController.Host {
                override fun log(message: String) = this@MainActivity.log(message)

                override fun snack(
                    message: String,
                    durationMs: Long,
                ) = this@MainActivity.snack(message)

                override fun diagnosticNames() = this@MainActivity.diagnosticNames()
            },
        )

    private val targetPickerController =
        TargetPickerController(
            this,
            object : TargetPickerController.Host {
                override fun log(message: String) = this@MainActivity.log(message)

                override fun snack(message: String) = this@MainActivity.snack(message)

                override fun onTargetChanged() = tickHero()
            },
        )

    private val heroTick: Runnable =
        object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                tickHero()
                mainHandler.postDelayed(this, 1_000L)
            }
        }

    private val uiHintSinkRef: (String) -> Unit = { message ->
        runOnUiThread { if (!isFinishing && !isDestroyed) snack(message) }
    }

    private val logListener: (String) -> Unit = { line ->
        runOnUiThread {
            if (!isFinishing && !isDestroyed && uiState.logEnabled) {
                appendUiLogLine(line)
            }
        }
    }

    private val ssidSink: (String) -> Unit = { ssid ->
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                uiState = uiState.copy(hotspotSsid = ssid)
            }
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            log("BLUETOOTH_CONNECT 授权: $granted")
            if (pendingStartAfterBtPermission.compareAndSet(true, false)) {
                ConnectionDiagnostics.permissionResult(granted, DiagnosticCode.BT_PERMISSION)
                if (granted) resumeConnectionChecks() else pendingDetectionTarget = null
            }
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            log("MODE: RECORD_AUDIO 授权: $granted（音频通道需要）")
            if (granted) {
                launchAudioProjection()
            } else {
                pendingStartAfterProjection.set(false)
                snack(getString(R.string.car_dashboard_audio_denied))
            }
        }

    /** 按需申请状态区信号与电话交接共用的电话状态权限，拒绝后仍可继续连接。 */
    private val dashboardSignalPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            proceedWithAudioChoice()
        }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode != RESULT_OK || data == null) {
                log("MODE: 投屏权限被拒绝（车机侧声音不可用）")
                pendingStartAfterProjection.set(false)
                snack(getString(R.string.car_dashboard_audio_denied))
                return@registerForActivityResult
            }
            SessionController.audioEnabledForSession = true
            CarPlayService.pendingProjectionResult = result.resultCode to data
            CarPlayService.start(this)
            log("MODE: ✓ 投屏权限已授予（重启手机后需重新授权）")
            Bg.run("audio-late-start") {
                val deadline = SystemClock.uptimeMillis() + 5_000L
                while (SystemClock.uptimeMillis() < deadline) {
                    if (CarPlayService.mediaProjection != null) break
                    Thread.sleep(200)
                }
                if (CarPlayService.mediaProjection == null) {
                    log("MODE: 投影 5 秒未就绪（服务异常？），音频通道本次未启动")
                    pendingStartAfterProjection.set(false)
                    return@run
                }
                SessionController.maybeStartAudioNow(applicationContext)
                if (pendingStartAfterProjection.compareAndSet(true, false)) {
                    startConnectionNow()
                }
            }
        }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            log("WIFI: 所需权限授权: $granted")
            if (pendingStartAfterLocationPermission.compareAndSet(true, false)) {
                ConnectionDiagnostics.permissionResult(
                    granted,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        DiagnosticCode.WIFI_PERMISSION
                    } else {
                        DiagnosticCode.LOCATION_REQUIRED
                    },
                )
                if (granted) resumeConnectionChecks() else pendingDetectionTarget = null
            }
        }

    private val externalHuPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val required = externalHuRequiredPermissions()
            val granted =
                required.all {
                    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
                }
            log("HU-SIM: 权限结果 ${grants.filterKeys { it in required }}")
            if (granted) {
                ExternalHuService.start(applicationContext)
            } else {
                snack(getString(R.string.ma_hu_permissions))
            }
        }

    private val composeActions =
        object : CarMateActions {
            override fun onSelectDestination(destination: CarMateDestination) {
                uiState = uiState.copy(destination = destination)
                if (destination == CarMateDestination.LAB) tickHero()
            }

            override fun onPrimaryAction() {
                when (uiState.connectionState) {
                    DriveConnectionState.CONNECTED -> promptDisconnect()
                    DriveConnectionState.IDLE -> {
                        pendingDetectionTarget = null
                        resumeConnectionChecks()
                    }
                    DriveConnectionState.CONNECTING -> promptCancelConnecting()
                }
            }

            override fun onPickVideoSource() = showVideoSourcePicker()

            override fun onReclaimScreen() {
                SessionController.requestScreenReclaim()
            }

            override fun onCleanResidualDisplays() {
                pendingResidualDisplays?.let { promptResidualDisplays(it) }
            }

            override fun onDimNow() = enterDimNow()

            override fun onExportDiagnostics(allHistory: Boolean) {
                if (allHistory) logExporter.export(LogExporter.Scope.ALL) else logExporter.export()
            }

            override fun onPickTargetDevice() = targetPickerController.show()

            override fun onOpenReceiverDetection() = showReceiverDetection()

            override fun onOpenVehiclePreset() = showVehiclePresetDialog()

            override fun onHotspotSsidChange(ssid: String) {
                uiState = uiState.copy(hotspotSsid = ssid)
            }

            override fun onOpenWlanSettings() = openWlanSettings()

            override fun onAudioAction() = handleAudioAction()

            override fun onToggleCarNetwork(carPreferred: Boolean) = toggleCarNetwork(carPreferred)

            override fun onOpenShizuku() {
                val state = ShizukuGate.state(this@MainActivity)
                if (state == ShizukuGate.State.READY) {
                    snack(getString(R.string.ma_shizuku_ready_snack))
                } else {
                    showShizukuGuidance(state)
                }
            }

            override fun onEditBtIdentity() {
                BtIdentityDialog.show(this@MainActivity) { tickHero() }
            }

            override fun onOpenCarWithSettings() {
                if (!CarLifeLauncher.openSettings(this@MainActivity)) {
                    snack(getString(R.string.ma_carwith_settings_failed))
                }
            }

            override fun onToggleCarLifeSelfTest() = toggleCarLifeSelfTest()

            override fun onToggleExternalHu() = toggleExternalHu()

            override fun onOpenNotificationAccess() {
                if (!NotificationAccess.openSettings(this@MainActivity)) {
                    snack(getString(R.string.diag_notification_access_unavailable))
                }
            }

            override fun onOpenBtSnoop() {
                startActivity(Intent(this@MainActivity, com.wxwuming.carmate.ui.BtSnoopActivity::class.java))
            }

            override fun onToggleHidRawLog(enabled: Boolean) {
                DisplayPrefs.setHidRawLog(this@MainActivity, enabled)
                uiState = uiState.copy(hidRawLogEnabled = enabled)
                snack(getString(if (enabled) R.string.sf_hid_on else R.string.sf_hid_off))
            }

            override fun onToggleLogEnabled(enabled: Boolean) {
                SessionController.logEnabled = enabled
                getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("logEnabled", enabled).apply()
                uiState = uiState.copy(logEnabled = enabled)
                reloadUiLogBuffer()
            }

            override fun onClearLog() {
                SessionController.clearLog()
                reloadUiLogBuffer()
            }

            override fun onCopyLog() {
                val text = DiagnosticRedactor(diagnosticNames()).redact(SessionController.logText())
                if (text.isEmpty()) {
                    snack(getString(R.string.ma_log_empty))
                    return
                }
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.ma_log_clip_label), text))
                snack(getString(R.string.ma_log_copied, text.length))
            }

            override fun onRefreshShellState() = refreshShellState()

            override fun onResetShellState() = resetShellState()

            override fun onOpenCarDisplaySettings() {
                startActivity(Intent(this@MainActivity, SettingsContentActivity::class.java))
            }

            override fun onToggleAlwaysOn(enabled: Boolean) = toggleAlwaysOn(enabled)

            override fun onToggleAutoPlayMusic(enabled: Boolean) {
                MediaPrefs.setAutoPlayOnConnect(this@MainActivity, enabled)
                uiState = uiState.copy(autoPlayMusicEnabled = enabled)
                log("MODE: 上车自动播放音乐 ${if (enabled) "开启" else "关闭"}")
            }

            override fun onSelectAppTheme(mode: AppThemePrefs.Mode) {
                AppThemePrefs.setMode(this@MainActivity, mode)
                uiState = uiState.copy(appThemeMode = mode)
            }

            override fun onPickLanguage() = showLanguagePicker()

            override fun onCheckUpdates() {
                startActivity(Intent(this@MainActivity, com.wxwuming.carmate.update.UpdateActivity::class.java))
            }

            override fun onOpenDisclaimer() {
                showDisclaimer(requireAcceptance = false)
            }

            override fun onOpenRemoteBridge() {
                val intent = Intent().setClassName(packageName, "com.wxwuming.carmate.bridge.BridgeSetupActivity")
                runCatching { startActivity(intent) }
            }

            override fun onOpenWiredUsb() {
                val intent = Intent().setClassName(this@MainActivity, "com.wxwuming.carmate.ui.UsbWiredConnectActivity")
                runCatching { startActivity(intent) }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disclaimerDeadlineAt = savedInstanceState?.getLong(KEY_DISCLAIMER_DEADLINE, 0L) ?: 0L

        val preferences = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (preferences.contains("mode")) {
            preferences.edit().remove("mode").apply()
        }
        if (preferences.contains("screen_off_timeout_backup")) {
            val backup = preferences.getInt("screen_off_timeout_backup", 60_000)
            preferences.edit().remove("screen_off_timeout_backup").apply()
            Bg.run("screen-timeout-restore") {
                Shell.exec("settings put system screen_off_timeout $backup")
            }
        }

        shizukuPermissionListener =
            rikka.shizuku.Shizuku
                .OnRequestPermissionResultListener { requestCode, grantResult ->
                    if (requestCode != ShizukuGate.PERMISSION_REQUEST_CODE) return@OnRequestPermissionResultListener
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        val granted = grantResult == PackageManager.PERMISSION_GRANTED
                        log("SHIZUKU: 授权结果 granted=$granted")
                        tickHero()
                        if (granted) {
                            ensureNotificationAccessAsync()
                        } else {
                            snack(getString(R.string.ma_shizuku_denied))
                        }
                    }
                }.also {
                    runCatching { rikka.shizuku.Shizuku.addRequestPermissionResultListener(it) }
                }

        SessionController.ensure(this)
        SessionController.logListener = logListener
        SessionController.uiHintSink = uiHintSinkRef
        SessionController.dialogSink = { spec, onChoice ->
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    onChoice(null)
                    return@runOnUiThread
                }
                var answered = false
                val dialog =
                    DarkMessageDialog.show(
                        activity = this,
                        title = spec.title,
                        message = spec.message,
                        actions =
                            listOf(
                                DarkMessageDialog.Action(spec.negative) {
                                    answered = true
                                    onChoice(false)
                                },
                                DarkMessageDialog.Action(spec.positive, DarkMessageDialog.Emphasis.PRIMARY) {
                                    answered = true
                                    onChoice(true)
                                },
                            ),
                        onCancel = { if (!answered) onChoice(null) },
                    )
                wifiJoinDialog = dialog
                dialogRequestIds[spec.requestId] = dialog
                dialog.setOnDismissListener {
                    dialogRequestIds.remove(spec.requestId)
                    if (wifiJoinDialog === dialog) wifiJoinDialog = null
                }
            }
        }
        SessionController.dialogDismissSink = { requestId ->
            runOnUiThread { dialogRequestIds.remove(requestId)?.cancel() }
        }
        SessionController.ssidSink = ssidSink

        val alwaysOn = preferences.getBoolean("alwaysOn", true)
        ScreenDimmer.enabled = alwaysOn
        val logEnabled = preferences.getBoolean("logEnabled", true)
        SessionController.logEnabled = logEnabled
        val carNetwork = InternetNetworkPrefs.get(this) == InternetNetwork.CAR
        val bridgeSetup = Intent().setClassName(packageName, "com.wxwuming.carmate.bridge.BridgeSetupActivity")
        val hasBridge = packageManager.resolveActivity(bridgeSetup, 0) != null

        uiState =
            uiState.copy(
                hotspotSsid = SessionController.lastCarWifiSsid.orEmpty(),
                alwaysOnEnabled = alwaysOn,
                autoPlayMusicEnabled = MediaPrefs.autoPlayOnConnect(this),
                carNetworkPreferred = carNetwork,
                networkPrefDesc =
                    getString(
                        if (carNetwork) R.string.main_internet_network_car_desc else R.string.main_internet_network_phone_desc,
                    ),
                hidRawLogEnabled = DisplayPrefs.hidRawLog(this),
                logEnabled = logEnabled,
                appThemeMode = AppThemePrefs.mode(this),
                languageLabel =
                    getString(
                        if (AppLanguage.current(this) == AppLanguage.Language.EN) R.string.language_name_en else R.string.language_name_zh,
                    ),
                appVersionLabel = "v${BuildConfig.VERSION_NAME}",
                showRemoteBridgeEntry = hasBridge,
                showWiredUsbEntry = BuildConfig.FLAVOR == "remote" && CompatibilityPrefs.experimentalWiredUsb(this),
            )
        reloadUiLogBuffer()

        setContent {
            CarMateTheme {
                CarMateApp(state = uiState, actions = composeActions)
            }
        }

        refreshShellState(startupCheck = true)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
        ensureNotificationAccessAsync()

        if (ScreenDimmer.enabled) {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                promptOverlayPermission(getString(R.string.ma_always_on_already))
            } else {
                ScreenDimmer.attach(this)
            }
        }

        CarInputClient.logSink = { line -> log(line) }
        MediaSessionsState.logSink = { line -> log(line) }

        log("CarMate就绪")
        log("真车：与车机蓝牙配对 + 手机加入车机热点 -> 点「启动连接」（自动主动连入车机）")
        log("测试台：两台手机蓝牙配对 -> 备用机跑 xcertplay 无线模式 -> 点「启动连接」等待回连")

        if (savedInstanceState == null &&
            needsDisclaimerAtLaunch(
                DisclaimerPrefs.acceptedVersion(this),
                DisclaimerPrefs.CURRENT_VERSION,
            )
        ) {
            showDisclaimer(requireAcceptance = true)
        } else {
            maybeShowWhatsNew()
            if (savedInstanceState == null) handleQuickConnectIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (DisclaimerPrefs.hasAcceptedCurrent(this)) {
            handleQuickConnectIntent(intent)
        }
    }

    private fun handleQuickConnectIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_QUICK_CONNECT, false) != true) return
        intent.removeExtra(EXTRA_QUICK_CONNECT)
        if (SessionController.isSessionRunning() || activeDisclaimer?.isShowing == true) return
        log("UI: 通过快捷开关触发一键连接")
        resumeConnectionChecks()
    }

    // ==================== 实时状态对账 ====================

    private fun tickHero() {
        val diagnosis = ConnectionDiagnostics.timeline.snapshot()
        val latest = ConnectionDiagnostics.latestSnapshot()
        val selected = TargetDevicePrefs.get(this)

        val stateNow =
            when {
                SessionController.awaitingScreenReturn ||
                    SessionController.videoSender?.let { it.isRunning && it.framesSentTotal > 0 } == true ->
                    DriveConnectionState.CONNECTED
                SessionController.isSessionRunning() || SessionController.sessionStarting.get() ->
                    DriveConnectionState.CONNECTING
                else -> DriveConnectionState.IDLE
            }
        if (stateNow == DriveConnectionState.CONNECTED && lastHeroState != DriveConnectionState.CONNECTED) {
            connectedAt = SystemClock.elapsedRealtime()
            lastInternetCheckAt = connectedAt
            internetHint = null
        }
        lastHeroState = stateNow

        val showReceiverIdentityWarning =
            stateNow != DriveConnectionState.IDLE &&
                SessionController.hasGenericReceiverIdentityWarning(selected?.address)

        val reconnectBlock =
            reconnectGuidanceBlock(
                heroIdle = stateNow == DriveConnectionState.IDLE,
                residualPending = pendingResidualDisplays != null,
                startupCheckRunning = startupCheckRunning,
                selectedAddress = selected?.address,
            ) { targetAddress ->
                SessionController.activeReconnectBlock(this, targetAddress)
            }

        var heroTitle =
            getString(
                when (stateNow) {
                    DriveConnectionState.IDLE -> R.string.main_hero_idle
                    DriveConnectionState.CONNECTING -> R.string.ma_hero_connecting
                    DriveConnectionState.CONNECTED -> R.string.ma_hero_connected
                },
            )
        var heroSubtitle =
            when (stateNow) {
                DriveConnectionState.IDLE -> {
                    val pending = pendingResidualDisplays
                    if (pending != null) getString(R.string.ma_hero_residual, pending.size) else getString(R.string.main_hero_idle_hint)
                }
                DriveConnectionState.CONNECTING -> SessionController.phaseHint ?: getString(R.string.ma_connecting_hint)
                DriveConnectionState.CONNECTED -> buildConnectedSubline()
            }

        if (stateNow != DriveConnectionState.CONNECTED && diagnosis?.status == "failed") {
            heroTitle =
                getString(
                    if (stateNow ==
                        DriveConnectionState.CONNECTING
                    ) {
                        R.string.ma_hero_waiting_reconnect
                    } else {
                        R.string.ma_hero_incomplete
                    },
                )
            heroSubtitle = diagnosis.code?.let { DiagnosticText.advice(this, it) }.orEmpty()
        }
        if (stateNow == DriveConnectionState.IDLE && pendingResidualDisplays == null && reconnectBlock != null) {
            heroTitle = getString(R.string.main_hero_auto_paused)
            heroSubtitle =
                getString(R.string.main_hero_auto_paused_hint, reconnectBlock.failures, reconnectBlock.remainingSeconds.toInt())
        }
        if (stateNow == DriveConnectionState.IDLE && startupCheckRunning) {
            heroTitle = getString(R.string.ma_hero_checking)
            heroSubtitle = getString(R.string.ma_hero_checking_residual)
        }
        if (showReceiverIdentityWarning) {
            heroTitle = getString(R.string.ma_hero_ora03_identity_warning)
            heroSubtitle = getString(R.string.ma_hero_ora03_identity_hint)
        }

        // 实时推流指标与音频状态
        var liveStatsText = ""
        if (stateNow == DriveConnectionState.CONNECTED) {
            val sent = SessionController.videoSender?.framesSentTotal ?: 0
            if (sent < lastSentFrames) lastSentFrames = sent
            val fps = sent - lastSentFrames
            lastSentFrames = sent
            liveStatsText =
                getString(R.string.ma_hero_stats, SessionController.activeScalePercent, fps.toInt(), SessionController.activeTargetFps)
        }
        val audioActive = SessionController.audioEnabledForSession && SessionController.audioSender?.isRunning == true
        val audioTagText =
            if (stateNow == DriveConnectionState.CONNECTED) {
                getString(if (audioActive) R.string.main_audio_tag_on else R.string.ma_audio_tag_off)
            } else {
                ""
            }

        // 7 阶段连接进度
        val progress = latest?.let(ConnectionProgress::of)
        val stepItems =
            if (progress != null) {
                DiagnosticText.progressSegments(this, progress).map { (label, st) -> ConnectionStepItem(label, st) }
            } else {
                emptyList()
            }
        val progressDetail =
            if (progress != null) {
                DiagnosticText.progressDetail(this, progress, arrizo8 = SessionController.currentReceiverUsesArrizo8Hint())
            } else {
                ""
            }

        // 准备清单与车库状态
        val shizukuState = ShizukuGate.state(this)
        val shizukuReady = shizukuState == ShizukuGate.State.READY
        val usesCarWithNow = usesCarWith()
        val nativeAudio = usesCarWithNow && CarLifeLauncher.isAvailable(this)
        val sourceReady = nativeAudio || (!usesCarWithNow && shizukuReady)
        val ssidReady = uiState.hotspotSsid.trim().isNotEmpty()
        val btGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val bondedDevices =
            if (btGranted) {
                try {
                    (getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter?.bondedDevices
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }
        val bondedCount = bondedDevices?.size ?: -1
        val btReady = bondedCount > 0
        val projectionReady = CarPlayService.mediaProjection != null
        val audioChannelReady = nativeAudio || projectionReady || (!usesCarWithNow && shizukuReady)
        val readyCount = listOf(sourceReady, ssidReady, btReady, audioChannelReady).count { it }

        var btBadgeText = ""
        var btBadgeReady = false
        var btDesc = getString(R.string.main_bt_desc_default)
        if (bondedCount >= 0) {
            if (bondedCount > 0) {
                btBadgeReady = true
                btBadgeText = getString(R.string.main_badge_ready)
                btDesc =
                    if (selected != null) {
                        getString(R.string.ma_bt_target, selected.name)
                    } else if (bondedCount > 1) {
                        getString(R.string.ma_bt_multi, bondedCount)
                    } else {
                        getString(R.string.ma_bt_single, bondedCount)
                    }
                if (selected != null) {
                    val stillBonded = bondedDevices?.any { TargetDevicePrefs.matches(selected, it.address) } == true
                    if (!stillBonded) {
                        btBadgeReady = false
                        btBadgeText = getString(R.string.ma_badge_repick)
                        btDesc = getString(R.string.ma_bt_target_gone, selected.name)
                    }
                }
            } else {
                btBadgeReady = false
                btBadgeText = getString(R.string.ma_badge_unpaired)
                btDesc = getString(R.string.ma_bt_none)
            }
        }

        val (audioActionText, audioDesc) =
            when {
                nativeAudio -> {
                    val enabled = SessionController.audioEnabledForSession
                    getString(if (enabled) R.string.ma_audio_enabled else R.string.ma_audio_on) to getString(R.string.ma_audio_carwith_desc)
                }
                !usesCarWithNow && shizukuReady ->
                    getString(R.string.ma_audio_granted) to getString(R.string.ma_audio_projection_ready)
                projectionReady ->
                    getString(R.string.ma_audio_granted) to getString(R.string.ma_audio_projection_ready)
                else ->
                    getString(R.string.main_audio_grant) to getString(R.string.main_audio_desc_needs)
            }

        val btIdentity = resolveBtIdentityState(shizukuState)
        val shizukuStatusText =
            getString(
                when (shizukuState) {
                    ShizukuGate.State.READY -> R.string.ma_shizuku_ready
                    ShizukuGate.State.NOT_RUNNING -> R.string.ma_shizuku_not_running
                    ShizukuGate.State.UNAUTHORIZED -> R.string.ma_shizuku_unauthorized
                    ShizukuGate.State.NOT_INSTALLED -> R.string.ma_shizuku_not_installed
                },
            )

        val binding = ReceiverDetectionRuntime.binding(selected?.address)
        val detectionState =
            ReceiverDetectionRuntime.detection
                .snapshot()
                ?.takeIf { it.binding == binding }
                ?.state
        val receiverDetectionDesc =
            getString(
                when (detectionState) {
                    ReceiverDetection.State.COLLECTING -> R.string.ma_detection_collecting
                    ReceiverDetection.State.SAVING -> R.string.ma_detection_saving
                    ReceiverDetection.State.SAVED -> R.string.ma_detection_saved
                    else ->
                        if (ReceiverDetectionRuntime.saved(selected?.address) != null) {
                            R.string.ma_detection_has_record
                        } else {
                            R.string.main_detection_idle
                        }
                },
            )

        val preset = VehiclePresetRuntime.current
        val vehiclePresetDesc =
            if (preset == VehiclePreset.AUTO) {
                getString(R.string.main_vehicle_auto)
            } else {
                getString(R.string.main_vehicle_manual, vehiclePresetLabel(preset))
            }

        val externalHuSnap = ExternalHuController.snapshot()
        val externalHuDesc =
            if (!externalHuSnap.running && externalHuSnap.step == ExternalHuController.Step.FAILED) {
                getString(R.string.ma_hu_start_failed, externalHuSnap.detail)
            } else if (!externalHuSnap.running) {
                getString(R.string.carlife_hu_bridge_idle)
            } else {
                val stage =
                    getString(
                        when (externalHuSnap.step) {
                            ExternalHuController.Step.STARTING -> R.string.ma_hu_step_starting
                            ExternalHuController.Step.SDP_LISTENING -> R.string.ma_hu_step_sdp
                            ExternalHuController.Step.HU_CONNECTED -> R.string.ma_hu_step_hu
                            ExternalHuController.Step.P2P_GROUP_READY -> R.string.ma_hu_step_p2p
                            ExternalHuController.Step.MDNS_PUBLISHED -> R.string.ma_hu_step_mdns
                            ExternalHuController.Step.ACCEPTED -> R.string.ma_hu_step_accepted
                            ExternalHuController.Step.FAILED -> R.string.ma_hu_step_failed
                            ExternalHuController.Step.IDLE -> R.string.ma_hu_step_idle
                        },
                    )
                "$stage · ${externalHuSnap.detail}"
            }

        val notifGranted = NotificationAccess.isGrantedInSettings(this)
        val videoSourceLabel = getString(VideoSourcePrefs.get(this).label)

        val readinessItems =
            listOf(
                ReadinessCheckItem(
                    id = "source",
                    title = getString(R.string.drive_ready_item_source),
                    detail = if (usesCarWithNow) videoSourceLabel else shizukuStatusText,
                    ready = sourceReady,
                ),
                ReadinessCheckItem(
                    id = "bt",
                    title = getString(R.string.drive_ready_item_bt),
                    detail = btDesc,
                    ready = btReady,
                ),
                ReadinessCheckItem(
                    id = "wifi",
                    title = getString(R.string.drive_ready_item_wifi),
                    detail = uiState.hotspotSsid.ifBlank { getString(R.string.garage_hotspot_hint) },
                    ready = ssidReady,
                ),
                ReadinessCheckItem(
                    id = "audio",
                    title = getString(R.string.drive_ready_item_audio),
                    detail = audioDesc,
                    ready = audioChannelReady,
                ),
            )

        uiState =
            uiState.copy(
                deviceSubtitle =
                    getString(
                        if (shizukuReady) R.string.ma_subtitle_shizuku_ready else R.string.ma_subtitle_shizuku_off,
                        deviceName(),
                    ),
                shizukuReady = shizukuReady,
                shizukuStatusText = shizukuStatusText,
                shizukuBadgeText = getString(if (shizukuReady) R.string.main_badge_ready else R.string.ma_badge_not_ready),
                connectionState = stateNow,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroWarning = showReceiverIdentityWarning,
                startupCheckRunning = startupCheckRunning,
                showReconnectGuidance = reconnectBlock != null,
                residualDisplayCount = pendingResidualDisplays?.size ?: 0,
                liveStatsText = liveStatsText,
                screenBorrowed = stateNow == DriveConnectionState.CONNECTED && diagnosis?.screenSuspended == true,
                audioActive = audioActive,
                audioTagText = audioTagText,
                videoSourceLabel = videoSourceLabel,
                usesCarWith = usesCarWithNow,
                diagnosticSummary = latest?.let { DiagnosticText.summary(this, it) }.orEmpty(),
                hasDiagnosticReport = latest != null,
                progressSteps = stepItems,
                progressDetail = progressDetail,
                readyCount = readyCount,
                readinessItems = readinessItems,
                targetDeviceName = selected?.name,
                btDesc = btDesc,
                btBadgeText = btBadgeText,
                btBadgeReady = btBadgeReady,
                btPickVisible = bondedCount >= 0,
                btIdentityReady = btIdentity.first,
                btIdentityBadgeText = btIdentity.second,
                btIdentityDesc = btIdentity.third,
                receiverDetectionDesc = receiverDetectionDesc,
                vehiclePresetDesc = vehiclePresetDesc,
                audioDesc = audioDesc,
                audioActionText = audioActionText,
                audioReady = audioChannelReady,
                carLifeSelfTestRunning = SessionController.runningDiagnosticCarLifeSession != null,
                carLifeSelfTestDesc = CarLifeDiagnostics.status(this),
                externalHuRunning = externalHuSnap.running,
                externalHuDesc = externalHuDesc,
                notificationAccessGranted = notifGranted,
                notificationAccessDesc =
                    getString(
                        if (notifGranted) {
                            R.string.diag_notification_access_desc_granted
                        } else {
                            R.string.diag_notification_access_desc_missing
                        },
                    ),
                showWiredUsbEntry = BuildConfig.FLAVOR == "remote" && CompatibilityPrefs.experimentalWiredUsb(this),
            )
    }

    private fun buildConnectedSubline(): String {
        val elapsed = SystemClock.elapsedRealtime() - connectedAt
        val mm = elapsed / 60_000
        val ss = elapsed % 60_000 / 1_000
        if (SessionController.isUsbMediaBenchConnected()) {
            return getString(R.string.ma_connected_usb_subline, mm, ss)
        }
        val ssid = uiState.hotspotSsid.trim().ifEmpty { getString(R.string.main_hotspot_title) }
        val now = SystemClock.elapsedRealtime()
        if (now - lastInternetCheckAt >= 5_000L) {
            lastInternetCheckAt = now
            internetHint = SessionController.projectionInternetStatus(this).hint
        }
        val connected = getString(R.string.ma_connected_subline, ssid, mm, ss)
        return internetHint?.let { "$connected\n${getString(it)}" } ?: connected
    }

    private fun resolveBtIdentityState(state: ShizukuGate.State): Triple<Boolean, String, String> {
        val resolved = DeviceIdentity.peek(this)
        val ready = resolved.source != DeviceIdentity.Source.NONE
        val badge = getString(if (ready) R.string.main_badge_ready else R.string.ma_badge_not_set)
        val desc =
            if (ready) {
                "${resolved.mac} · ${DeviceIdentity.sourceLabel(this, resolved.source)}"
            } else {
                getString(R.string.ma_bt_identity_missing)
            }
        val live = resolved.source == DeviceIdentity.Source.SHIZUKU || resolved.source == DeviceIdentity.Source.SETTINGS
        if (!live && state == ShizukuGate.State.READY && !btIdentityProbeRunning) {
            btIdentityProbeRunning = true
            val app = applicationContext
            Bg.run("bt-identity-probe") {
                try {
                    DeviceIdentity.resolve(app, forceRetry = true)
                } finally {
                    btIdentityProbeRunning = false
                }
                runOnUiThread { if (!isFinishing && !isDestroyed) tickHero() }
            }
        }
        return Triple(ready, badge, desc)
    }

    // ==================== 连接流程与前置检查 ====================

    private fun resumeConnectionChecks() {
        ensureBluetoothReady {
            if (pendingDetectionTarget != null) {
                beginWithAudio(enabled = true)
            } else if (!requestDashboardSignalPermission()) {
                proceedWithAudioChoice()
            }
        }
    }

    private fun proceedWithAudioChoice() {
        when (MediaPrefs.defaultAudioMode(this)) {
            MediaPrefs.DefaultAudioMode.ENABLE -> beginWithAudio(enabled = true)
            MediaPrefs.DefaultAudioMode.VIDEO_ONLY -> beginWithAudio(enabled = false)
            MediaPrefs.DefaultAudioMode.ASK -> showAudioChoiceDialog()
        }
    }

    private fun showAudioChoiceDialog() {
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val actions =
            buildList {
                add(
                    DarkMessageDialog.Action(getString(R.string.ma_audio_video_only), DarkMessageDialog.Emphasis.PRIMARY) {
                        beginWithAudio(enabled = false)
                    },
                )
                add(DarkMessageDialog.Action(getString(R.string.ma_audio_enable)) { beginWithAudio(enabled = true) })
                if (!landscape) add(DarkMessageDialog.Action(getString(R.string.action_cancel)) {})
            }
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_audio_choice_title),
            message =
                getString(R.string.ma_audio_choice_body) +
                    if (usesCarWith()) {
                        getString(R.string.ma_audio_choice_carwith)
                    } else {
                        "\n\n" + getString(R.string.car_dashboard_audio)
                    },
            actions = actions,
        )
    }

    private fun beginWithAudio(enabled: Boolean) {
        SessionController.audioEnabledForSession = enabled
        SessionController.audioPreferCompat = false
        if (!enabled) {
            log("MODE: 本次连接仅推视频（未开启车机侧声音）")
            startConnectionNow()
            return
        }
        if (usesCarWith() || CarPlayService.mediaProjection != null) {
            log("MODE: 已选择开启声音（音频来源已就绪）")
            startConnectionNow()
            return
        }
        // Shizuku 就绪时自动使用 Shizuku 主媒体音频捕获（无需用户手动开关）
        if (ShizukuGate.state(this) == ShizukuGate.State.READY) {
            log("MODE: 已选择开启声音（Shizuku 就绪，自动启用主媒体音频捕获）")
            startConnectionNow()
            return
        }
        log("MODE: 开启声音需要投屏权限——先后申请（音频捕获依赖），授权后自动开始连接")
        pendingStartAfterProjection.set(true)
        requestAudioProjection()
    }

    private fun requestAudioProjection() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchAudioProjection()
        }
    }

    private fun launchAudioProjection() {
        val manager = checkNotNull(getSystemService(android.media.projection.MediaProjectionManager::class.java))
        val intent =
            if (Build.VERSION.SDK_INT >= 34) {
                manager.createScreenCaptureIntent(
                    android.media.projection.MediaProjectionConfig
                        .createConfigForDefaultDisplay(),
                )
            } else {
                manager.createScreenCaptureIntent()
            }
        projectionLauncher.launch(intent)
    }

    private fun ensureBluetoothReady(onReady: () -> Unit) {
        if (usesCarWith() && !CarLifeLauncher.isAvailable(this)) {
            ConnectionDiagnostics.precheck(DiagnosticCode.CARWITH_FAILED)
            DarkMessageDialog.show(
                this,
                title = getString(R.string.ma_carwith_missing_title),
                message = getString(R.string.ma_carwith_missing_body),
                actions =
                    listOf(
                        DarkMessageDialog.Action(getString(R.string.ma_export_report)) { logExporter.export() },
                        DarkMessageDialog.Action(getString(R.string.action_close)) {},
                    ),
            )
            return
        }
        if (!usesCarWith()) {
            val state = ShizukuGate.state(this)
            if (state != ShizukuGate.State.READY) {
                showShizukuGuidance(state)
                return
            }
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pendingStartAfterBtPermission.set(true)
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        ensureWifiLocationReady {
            val on =
                try {
                    (getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter?.isEnabled == true
                } catch (_: SecurityException) {
                    true
                }
            if (!on) {
                ConnectionDiagnostics.precheck(DiagnosticCode.BT_DISABLED)
                DarkMessageDialog.show(
                    activity = this,
                    title = getString(R.string.ma_bt_off_title),
                    message = getString(R.string.ma_bt_off_body),
                    actions =
                        listOf(
                            DarkMessageDialog.Action(getString(R.string.action_cancel)) {},
                            DarkMessageDialog.Action(getString(R.string.ma_bt_open_settings), DarkMessageDialog.Emphasis.PRIMARY) {
                                runCatching {
                                    startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                                }.onFailure { log("BT: 无法打开蓝牙设置，请手动开启") }
                            },
                        ),
                )
                log("BT: 蓝牙未开启——本次连接未发起")
                return@ensureWifiLocationReady
            }
            onReady()
        }
    }

    private fun ensureWifiLocationReady(onReady: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) {
                pendingStartAfterLocationPermission.set(true)
                locationPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                return
            }
            onReady()
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pendingStartAfterLocationPermission.set(true)
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        val locationOn =
            try {
                androidx.core.location.LocationManagerCompat.isLocationEnabled(
                    getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager,
                )
            } catch (_: Exception) {
                true
            }
        if (!locationOn) {
            ConnectionDiagnostics.precheck(DiagnosticCode.LOCATION_REQUIRED)
            DarkMessageDialog.show(
                activity = this,
                title = getString(R.string.ma_location_title),
                message = getString(R.string.ma_location_body),
                actions =
                    listOf(
                        DarkMessageDialog.Action(getString(R.string.action_cancel)) {},
                        DarkMessageDialog.Action(getString(R.string.ma_turn_on), DarkMessageDialog.Emphasis.PRIMARY) {
                            runCatching {
                                startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                            }.onFailure { log("WIFI: 无法打开位置服务设置，请手动开启") }
                        },
                    ),
            )
            log("WIFI: 位置服务未开启——Android 12 下应用专属网络不可用，本次连接未发起")
            return
        }
        onReady()
    }

    private fun startConnectionNow() {
        runOnUiThread {
            if (needsBtAddressPrompt()) {
                log("IDENTITY: 未获取本机真实蓝牙地址（Shizuku 未就绪且未手动填写）——提示手动填写")
                showBtAddressGuidance()
            } else {
                continueAfterBtIdentityCheck()
            }
        }
    }

    private fun needsBtAddressPrompt(): Boolean =
        ShizukuGate.state(this) != ShizukuGate.State.READY &&
            DeviceIdentity.peek(this).source == DeviceIdentity.Source.NONE

    private fun showBtAddressGuidance() {
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_bt_address_title),
            message = getString(R.string.ma_bt_address_body),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_connect_anyway)) { continueAfterBtIdentityCheck() },
                    DarkMessageDialog.Action(getString(R.string.ma_enter_manually), DarkMessageDialog.Emphasis.PRIMARY) {
                        BtIdentityDialog.show(this) {
                            tickHero()
                            if (DeviceIdentity.peek(this).source != DeviceIdentity.Source.NONE) continueAfterBtIdentityCheck()
                        }
                    },
                ),
        )
    }

    private fun continueAfterBtIdentityCheck() {
        runOnUiThread {
            if (usesCarWith() && CarLifeLauncher.isAvailable(this) && CarLifeLauncher.backgroundStartAllowed(this) == false) {
                log("CARLIFE: 未允许「后台弹出界面」，CarPlay 会话建立后可能无法打开 CarWith 入口")
                showBackgroundStartGuidance()
            } else {
                continueAfterBackgroundStartCheck()
            }
        }
    }

    private fun continueAfterBackgroundStartCheck() {
        runOnUiThread {
            val exempt = BatteryExemption.isExempt(this)
            if (BatteryExemption.shouldPrompt(exempt, batteryPromptShown)) {
                batteryPromptShown = true
                log("POWER: 未豁免电池优化——锁屏后系统可能冻结 CarMate 并断网，提示用户设置")
                showBatteryExemptionGuidance()
            } else {
                startConnectionUnchecked()
            }
        }
    }

    private fun showBatteryExemptionGuidance() {
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_battery_title),
            message = getString(R.string.ma_battery_body),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_connect_anyway)) { startConnectionUnchecked() },
                    DarkMessageDialog.Action(getString(R.string.action_go_grant), DarkMessageDialog.Emphasis.PRIMARY) {
                        if (!BatteryExemption.openSettings(this)) {
                            log("POWER: 无法打开电池优化设置，请到 设置 → 应用 → CarMate → 省电策略 手动设为无限制")
                        }
                    },
                ),
        )
    }

    private fun showBackgroundStartGuidance() {
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_background_title),
            message = getString(R.string.ma_background_body),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_connect_anyway)) { continueAfterBackgroundStartCheck() },
                    DarkMessageDialog.Action(getString(R.string.action_go_grant), DarkMessageDialog.Emphasis.PRIMARY) {
                        if (!CarLifeLauncher.openBackgroundStartSettings(this)) {
                            log("CARLIFE: 无法打开权限页，请到 设置 → 应用 → CarMate → 权限 手动开启")
                        }
                    },
                ),
        )
    }

    private fun startConnectionUnchecked() {
        runOnUiThread {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                return@runOnUiThread
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, "android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch("android.permission.POST_NOTIFICATIONS")
            }
            val detectionTarget = pendingDetectionTarget
            pendingDetectionTarget = null
            if (detectionTarget != null &&
                (
                    SessionController.isSessionRunning() ||
                        SessionController.sessionStarting.get() ||
                        TargetDevicePrefs.get(this)?.address != detectionTarget.address ||
                        !ReceiverDetectionRuntime.begin(detectionTarget.address)
                )
            ) {
                snack(getString(R.string.ma_detection_not_started))
                return@runOnUiThread
            }
            SessionController.startConnection(this)
            if (detectionTarget != null) showReceiverDetection()
        }
    }

    /**
     * 自绘源首次连接前请求实际SIM状态所需权限。
     * 无入参。
     * @return 已发起系统授权时为true；拒绝或曾请求时继续正常连接并显示未知信号。
     */
    private fun requestDashboardSignalPermission(): Boolean {
        if (usesCarWith() ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val key = "dashboard_signal_permission_requested"
        if (prefs.getBoolean(key, false)) return false
        prefs.edit().putBoolean(key, true).apply()
        dashboardSignalPermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
        return true
    }

    private fun promptCancelConnecting() {
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_cancel_connect_title),
            message = getString(R.string.ma_cancel_connect_body),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.ma_keep_connecting)) {},
                    DarkMessageDialog.Action(getString(R.string.ma_cancel_connect), DarkMessageDialog.Emphasis.DANGER) {
                        wifiJoinDialog?.cancel()
                        wifiJoinDialog = null
                        SessionController.cancelConnecting(this)
                    },
                ),
        )
    }

    private fun promptDisconnect() {
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_disconnect_title),
            message =
                getString(R.string.ma_disconnect_body) +
                    if (usesCarWith()) "" else getString(R.string.ma_disconnect_projection_note),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_cancel)) {},
                    DarkMessageDialog.Action(getString(R.string.ma_disconnect), DarkMessageDialog.Emphasis.DANGER) {
                        SessionController.disconnect(this)
                    },
                ),
        )
    }

    // ==================== 辅助弹窗与交互 ====================

    private fun handleAudioAction() {
        if (usesCarWith() && CarLifeLauncher.isAvailable(this)) {
            SessionController.audioEnabledForSession = true
            Bg.run("audio-native-start") { SessionController.maybeStartAudioNow(applicationContext) }
            snack(getString(R.string.ma_native_audio_requested))
            return
        }
        if (CarPlayService.mediaProjection != null || ShizukuGate.state(this) == ShizukuGate.State.READY) {
            SessionController.audioEnabledForSession = true
            Bg.run("audio-dashboard-start") { SessionController.maybeStartAudioNow(applicationContext) }
            snack(getString(R.string.ma_native_audio_requested))
        } else {
            requestAudioProjection()
        }
    }

    private fun openWlanSettings() {
        val ssid = uiState.hotspotSsid.trim()
        val psk = SessionController.lastWifiPsk
        if (psk != null) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("carplay-wifi", psk))
            snack(getString(R.string.ma_psk_copied, psk.length))
            log(
                "WiFi: 热点密码已复制到剪贴板，选择 \"$ssid\" 粘贴密码；" +
                    "若提示\"无法访问互联网\"请选择保持连接",
            )
        } else {
            snack(getString(R.string.ma_psk_missing))
            log(
                "WiFi: 尚未拿到热点密码（需蓝牙会话 0x5703）——打开 WLAN 设置手动选择" +
                    if (ssid.isEmpty()) "车机热点（名称未知：车机未经蓝牙下发，请在车机的 WLAN/CarPlay 设置里查看热点名与密码）" else " \"$ssid\"",
            )
        }
        try {
            startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
        } catch (_: Exception) {
            log("WiFi: 无法打开WLAN设置，请手动前往 设置 > WLAN")
        }
    }

    private fun toggleCarNetwork(checked: Boolean) {
        InternetNetworkPrefs.set(this, if (checked) InternetNetwork.CAR else InternetNetwork.PHONE)
        uiState =
            uiState.copy(
                carNetworkPreferred = checked,
                networkPrefDesc =
                    getString(
                        if (checked) R.string.main_internet_network_car_desc else R.string.main_internet_network_phone_desc,
                    ),
            )
        val message =
            if (checked && ShizukuGate.state(this) != ShizukuGate.State.READY) {
                R.string.main_internet_network_needs_shizuku
            } else {
                if (checked) R.string.main_internet_network_car_on else R.string.main_internet_network_phone_on
            }
        snack(getString(message))
        log("NETWORK: 互联网优先 ${if (checked) "车机网络" else "手机流量"}（下次连接生效）")
    }

    private fun toggleAlwaysOn(checked: Boolean) {
        ScreenDimmer.enabled = checked
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("alwaysOn", checked).apply()
        uiState = uiState.copy(alwaysOnEnabled = checked)
        if (checked) {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                promptOverlayPermission(getString(R.string.ma_always_on_enabled))
            } else {
                ScreenDimmer.attach(this)
            }
        } else {
            ScreenDimmer.detach()
        }
        log("MODE: 常亮+暗幕 ${if (checked) "开启" else "关闭"}")
    }

    private fun enterDimNow() {
        if (!ScreenDimmer.isAttached()) {
            snack(getString(R.string.ma_dimmer_not_ready))
            return
        }
        ScreenDimmer.enterDimNow()
        log("DIMMER: 手动假息屏（点击屏幕恢复）")
    }

    private fun showShizukuGuidance(state: ShizukuGate.State) {
        val guidance = ShizukuGate.guidanceOf(state)
        val actions = mutableListOf<DarkMessageDialog.Action>()
        actions += DarkMessageDialog.Action(getString(R.string.action_close)) {}
        when (state) {
            ShizukuGate.State.NOT_RUNNING ->
                actions +=
                    DarkMessageDialog.Action(getString(R.string.ma_open_shizuku), DarkMessageDialog.Emphasis.PRIMARY) {
                        packageManager.getLaunchIntentForPackage(ShizukuGate.PACKAGE_NAME)?.let {
                            runCatching { startActivity(it) }
                        }
                    }
            ShizukuGate.State.UNAUTHORIZED ->
                actions +=
                    DarkMessageDialog.Action(getString(R.string.ma_request_permission), DarkMessageDialog.Emphasis.PRIMARY) {
                        ShizukuGate.requestPermission()
                    }
            ShizukuGate.State.NOT_INSTALLED, ShizukuGate.State.READY -> Unit
        }
        DarkMessageDialog.show(
            activity = this,
            title = getString(guidance.title),
            message = guidance.message?.let { getString(it) }.orEmpty(),
            actions = actions,
        )
    }

    private fun showVideoSourcePicker() {
        if (SessionController.isSessionRunning() || SessionController.sessionStarting.get() || SessionController.isDisconnecting()) {
            snack(getString(R.string.car_source_disconnect_first))
            return
        }
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.car_source_title),
            message = getString(R.string.car_source_description),
            actions =
                VideoSource.entries.map { source ->
                    DarkMessageDialog.Action(getString(source.label)) {
                        if (SessionController.selectVideoSource(this, source)) {
                            tickHero()
                        } else {
                            snack(getString(R.string.car_source_disconnect_first))
                        }
                    }
                },
        )
    }

    private fun vehiclePresetLabel(preset: VehiclePreset): String =
        getString(
            when (preset) {
                VehiclePreset.AUTO -> R.string.vehicle_preset_auto
                VehiclePreset.GENERIC -> R.string.vehicle_preset_generic
                VehiclePreset.CHERY -> R.string.vehicle_preset_chery
                VehiclePreset.VOLKSWAGEN -> R.string.vehicle_preset_volkswagen
                VehiclePreset.WINPLAY -> R.string.vehicle_preset_winplay
                VehiclePreset.DIPLAY -> R.string.vehicle_preset_diplay
                VehiclePreset.CLASSIC_MIB3 -> R.string.vehicle_preset_classic_mib3
                VehiclePreset.TRUMPCHI_GS3_IAP2_WINDOW -> R.string.vehicle_preset_trumpchi_gs3_iap2_window
                VehiclePreset.MERCEDES_MB_E -> R.string.vehicle_preset_mercedes_mb_e
            },
        )

    private fun vehiclePresetDialogTitle(): View {
        val density = resources.displayMetrics.density
        val pad = (24 * density).toInt()
        val title =
            TextView(this).apply {
                setText(R.string.main_vehicle_dialog_title)
                textSize = 20f
                setTextColor(getColor(R.color.m3_on_surface))
            }
        val hint =
            TextView(this).apply {
                setText(R.string.main_vehicle_dialog_hint)
                textSize = 13f
                setTextColor(getColor(R.color.m3_on_var))
                setPadding(0, (8 * density).toInt(), 0, 0)
            }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, (8 * density).toInt())
            addView(title)
            addView(hint)
        }
    }

    private fun showVehiclePresetDialog() {
        val presets = VehiclePreset.entries
        val labels = presets.map(::vehiclePresetLabel).toTypedArray()
        var checked = presets.indexOf(VehiclePresetRuntime.current)
        androidx.appcompat.app.AlertDialog
            .Builder(this)
            .setCustomTitle(vehiclePresetDialogTitle())
            .setSingleChoiceItems(labels, checked) { _, which -> checked = which }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val chosen = presets[checked]
                if (chosen != VehiclePresetRuntime.current) {
                    VehiclePresetRuntime.set(this, chosen)
                    SessionController.appendLog("COMPAT: 手动车型适配 → ${chosen.name}")
                    if (SessionController.isSessionRunning() || SessionController.sessionStarting.get()) {
                        snack(getString(R.string.main_vehicle_busy))
                    }
                }
                tickHero()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showReceiverDetection() {
        receiverDetectionDialog?.dismiss()
        receiverDetectionDialog =
            ReceiverDetectionDialog.show(
                this,
                connecting = { SessionController.isSessionRunning() || SessionController.sessionStarting.get() },
                onStart = {
                    val target = TargetDevicePrefs.get(this)
                    if (target == null) {
                        targetPickerController.show()
                    } else if (SessionController.isSessionRunning() ||
                        SessionController.sessionStarting.get() ||
                        SessionController.runningDiagnosticCarLifeSession != null
                    ) {
                        snack(getString(R.string.ma_stop_first))
                    } else {
                        pendingDetectionTarget = target
                        resumeConnectionChecks()
                    }
                },
                onRetry = {
                    if (!SessionController.retryReceiverDetection(this)) snack(getString(R.string.ma_retry_not_allowed))
                },
                onCancel = {
                    wifiJoinDialog?.cancel()
                    SessionController.cancelConnecting(this)
                },
                onPickTarget = { targetPickerController.show() },
            )
    }

    private fun showLanguagePicker() {
        val current = AppLanguage.current(this)
        val options =
            listOf(
                AppLanguage.Language.ZH to R.string.language_name_zh,
                AppLanguage.Language.EN to R.string.language_name_en,
            )
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.language_title),
            message = getString(R.string.language_note),
            actions =
                options.map { (language, label) ->
                    DarkMessageDialog.Action(
                        if (language == current) "✓ " + getString(label) else getString(label),
                        if (language == current) DarkMessageDialog.Emphasis.PRIMARY else DarkMessageDialog.Emphasis.TEXT,
                    ) {
                        if (language != current) {
                            log("UI: 界面语言切换为 ${language.tag}")
                            AppLanguage.set(this, language)
                        }
                    }
                },
        )
    }

    private fun maybeShowWhatsNew() {
        if (activeWhatsNew?.isShowing == true || activeDisclaimer?.isShowing == true) return
        val pending = WhatsNew.pending(this) ?: return
        WhatsNew.markShown(this, pending.updateTime)
        activeWhatsNew = WhatsNewDialog.show(this, pending).also { dialog -> dialog.setOnDismissListener { activeWhatsNew = null } }
    }

    private fun showDisclaimer(requireAcceptance: Boolean) {
        if (activeDisclaimer?.isShowing == true) return
        if (requireAcceptance && disclaimerDeadlineAt == 0L) {
            disclaimerDeadlineAt = SystemClock.elapsedRealtime() + DisclaimerDialog.COUNTDOWN_MS
        }
        activeDisclaimer =
            DisclaimerDialog.show(
                activity = this,
                requireAcceptance = requireAcceptance,
                deadlineAt = disclaimerDeadlineAt,
                onDecline = {
                    runCatching { SessionController.disconnect(this) }
                    finishAndRemoveTask()
                },
                onDismiss = {
                    activeDisclaimer = null
                    if (!isFinishing && !isDestroyed && DisclaimerPrefs.hasAcceptedCurrent(this)) {
                        maybeShowWhatsNew()
                    }
                },
            )
    }

    private fun toggleCarLifeSelfTest() {
        val running = SessionController.runningDiagnosticCarLifeSession != null
        if (running) {
            CarPlayService.stopDiagnostic(applicationContext)
            log("CARLIFE: 自检已停止")
        } else {
            if (!CarLifeLauncher.isAvailable(this)) {
                ConnectionDiagnostics.precheck(DiagnosticCode.CARWITH_FAILED, ConnectionDiagnostics.selfTest)
                snack(getString(R.string.ma_carwith_not_installed))
                return
            }
            log("CARLIFE: 用户请求启动 CarWith 出流自检")
            CarPlayService.startDiagnostic(applicationContext)
        }
        tickHero()
    }

    private fun toggleExternalHu() {
        val snapshot = ExternalHuController.snapshot()
        if (snapshot.running) {
            ExternalHuService.stop(applicationContext)
            log("HU-SIM: 用户停止亿连发现诊断")
        } else {
            if (!packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) {
                snack(getString(R.string.ma_no_wifi_direct))
                return
            }
            val missing =
                externalHuRequiredPermissions().filter {
                    ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
                }
            if (missing.isNotEmpty()) {
                externalHuPermissionLauncher.launch(missing.toTypedArray())
            } else {
                ExternalHuService.start(applicationContext)
            }
        }
        tickHero()
    }

    private fun externalHuRequiredPermissions(): List<String> =
        buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

    private fun ensureNotificationAccessAsync() {
        Bg.run("notification-access") {
            if (ShizukuGate.state(this) != ShizukuGate.State.READY) {
                log("MEDIA: Shizuku 未就绪——暂无法自动授予通知使用权（就绪后会补）")
                return@run
            }
            NotificationAccess.ensureGranted(this, ::log)
        }
    }

    // ==================== 日志与 Shell 工具 ====================

    private fun appendUiLogLine(line: String) {
        uiLogBuffer.addLast(line)
        while (uiLogBuffer.size > MAX_UI_LOG_LINES) uiLogBuffer.removeFirst()
        uiState = uiState.copy(logLines = uiLogBuffer.toList())
    }

    private fun reloadUiLogBuffer() {
        uiLogBuffer.clear()
        if (uiState.logEnabled) {
            SessionController
                .logText()
                .lineSequence()
                .filter { it.isNotBlank() }
                .forEach { line ->
                    uiLogBuffer.addLast(line)
                    while (uiLogBuffer.size > MAX_UI_LOG_LINES) uiLogBuffer.removeFirst()
                }
        }
        uiState = uiState.copy(logLines = uiLogBuffer.toList())
    }

    private fun usesCarWith(): Boolean = VideoSourcePrefs.get(this) == VideoSource.CAR_WITH

    private fun deviceName(): String =
        try {
            val sp = Class.forName("android.os.SystemProperties")
            val get = sp.getMethod("get", String::class.java)
            (get.invoke(null, "ro.product.marketname") as? String)?.takeIf { it.isNotBlank() } ?: Build.MODEL
        } catch (_: Exception) {
            Build.MODEL
        }

    private fun log(message: String) {
        SessionController.appendLog(message)
    }

    private fun shExec(
        cmd: String,
        timeoutMs: Long = 4_000L,
    ): Shell.Result = Shell.exec(cmd, timeoutMs)

    private fun sh(cmd: String): String = shExec(cmd).output

    private fun diagnosticNames(): List<String> =
        listOfNotNull(
            uiState.hotspotSsid.takeIf { it.isNotBlank() },
            SessionController.lastCarWifiSsid,
            TargetDevicePrefs.get(this)?.name,
        )

    private fun snack(message: String) {
        snackSeq++
        uiState = uiState.copy(snackbarMessage = message, snackbarSeq = snackSeq)
    }

    private fun parseCarPlayDisplays(dump: String): List<Pair<Int, String>> =
        Regex("displayId=(\\d+), uniqueId='[^']*CarPlay(DashboardApp|Dashboard|Dock|AppHi|App|Map)")
            .findAll(dump)
            .map { it.groupValues[1].toInt() to "CarPlay${it.groupValues[2]}" }
            .distinctBy { it.first }
            .toList()

    private fun refreshShellState(startupCheck: Boolean = false) {
        if (startupCheck) {
            startupCheckRunning = true
            tickHero()
        }
        uiState = uiState.copy(shellStateText = getString(R.string.ma_shell_reading))
        Bg.run("shell-state") {
            if (ShizukuGate.state(this) != ShizukuGate.State.READY) {
                runOnUiThread {
                    startupCheckRunning = false
                    uiState = uiState.copy(shellStateText = getString(R.string.ma_shell_needs_shizuku))
                    tickHero()
                }
                return@run
            }
            val letterbox =
                Regex("Aspect ratio:\\s*([0-9.]+)")
                    .find(sh("cmd window get-letterbox-style"))
                    ?.groupValues
                    ?.get(1) ?: "?"
            val forceResizable = sh("settings get global force_resizable_activities").ifBlank { "null" }
            val overlay = sh("settings get global overlay_display_devices").ifBlank { "null" }
            val wmSize = sh("wm size").replace("\n", " / ").ifBlank { "?" }
            val wmDensity = sh("wm density").replace("\n", " / ").ifBlank { "?" }
            val carDisplays = parseCarPlayDisplays(sh("dumpsys display"))
            val displays = carDisplays.joinToString(", ") { "${it.second}(${it.first})" }
            val timeout = sh("settings get system screen_off_timeout").ifBlank { "?" }
            val text =
                buildString {
                    appendLine(getString(R.string.ma_shell_letterbox, letterbox))
                    appendLine(getString(R.string.ma_shell_resizable, forceResizable))
                    appendLine(getString(R.string.ma_shell_overlay, overlay))
                    appendLine("wm size: $wmSize")
                    appendLine("wm density: $wmDensity")
                    appendLine(
                        getString(
                            R.string.ma_shell_displays,
                            displays.trim().replace("\n", ", ").ifEmpty { getString(R.string.ma_shell_none) },
                        ),
                    )
                    appendLine(getString(R.string.ma_shell_timeout, timeout))
                }
            runOnUiThread { uiState = uiState.copy(shellStateText = text.trim()) }
            if (startupCheck) {
                var residual = carDisplays.filter { it.first !in currentSessionDisplayIds() }
                if (residual.isNotEmpty()) {
                    log(
                        "SHELL: 启动检测到 ${residual.size} 个残留虚拟屏: " +
                            residual.joinToString(", ") { "${it.second}(${it.first})" },
                    )
                    val released = releaseDisplays(residual.map { it.first })
                    log("SHELL: 启动残留自动清理（释放 $released/${residual.size}）")
                    if (released > 0) {
                        residual =
                            parseCarPlayDisplays(sh("dumpsys display"))
                                .filter { it.first !in currentSessionDisplayIds() }
                    }
                }
                runOnUiThread {
                    startupCheckRunning = false
                    if (residual.isNotEmpty()) {
                        pendingResidualDisplays = residual
                        promptResidualDisplays(residual)
                    }
                    tickHero()
                }
            }
            CarInputClient.ensure(this)
        }
    }

    private fun currentSessionDisplayIds(): Set<Int> = SessionController.dashboardDisplayIds()

    private fun promptResidualDisplays(residual: List<Pair<Int, String>>) {
        if (isFinishing || isDestroyed) return
        val names = residual.joinToString("\n") { "· ${it.second}（displayId=${it.first}）" }
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_residual_title),
            message = getString(R.string.ma_residual_body, residual.size, names),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_not_now)) {},
                    DarkMessageDialog.Action(getString(R.string.ma_clean), DarkMessageDialog.Emphasis.PRIMARY) {
                        pendingResidualDisplays = null
                        tickHero()
                        Bg.run("residual-cleanup") {
                            val released = releaseDisplays(residual.map { it.first })
                            log("SHELL: 残留虚拟屏清理完成（释放 $released/${residual.size}）")
                            runOnUiThread {
                                snack(getString(R.string.ma_residual_released, released, residual.size))
                                refreshShellState()
                            }
                        }
                    },
                ),
            onCancel = { tickHero() },
        )
    }

    private fun releaseDisplays(ids: List<Int>): Int {
        if (ids.isEmpty()) return 0
        var svc = CarInputClient.service
        if (svc == null) {
            CarInputClient.ensure(this)
            val deadline = SystemClock.uptimeMillis() + 3_000L
            while (svc == null && SystemClock.uptimeMillis() < deadline) {
                Thread.sleep(150)
                svc = CarInputClient.service
            }
        }
        val bound = svc ?: return 0
        ids.forEach { runCatching { bound.releaseDisplay(it) } }
        CarInputClient.reapStaleUserServices()
        val deadline = SystemClock.uptimeMillis() + 2_000L
        while (true) {
            val alive = parseCarPlayDisplays(sh("dumpsys display")).map { it.first }.toSet()
            val gone = ids.count { it !in alive }
            if (gone >= ids.size || SystemClock.uptimeMillis() >= deadline) return gone
            Thread.sleep(200)
        }
    }

    private fun resetShellState() {
        uiState = uiState.copy(shellStateText = getString(R.string.ma_shell_resetting))
        Bg.run("shell-reset") {
            if (ShizukuGate.state(this) != ShizukuGate.State.READY) {
                runOnUiThread { uiState = uiState.copy(shellStateText = getString(R.string.ma_shell_reset_needs_shizuku)) }
                return@run
            }

            fun runCmd(cmd: String) = Shell.exec(cmd, 5_000L)
            val steps =
                listOf(
                    getString(R.string.ma_shell_step_letterbox) to "cmd window reset-letterbox-style aspectRatio",
                    getString(R.string.ma_shell_step_overlay) to "settings delete global overlay_display_devices",
                    "force_resizable" to "settings delete global force_resizable_activities",
                    "wm size" to "wm size reset",
                    "wm density" to "wm density reset",
                )
            val results =
                steps.map { (name, cmd) ->
                    val r = runCmd(cmd)
                    if (r.ok) "✓ $name" else "✗ $name（${r.output.take(40)}）"
                }
            val ids =
                parseCarPlayDisplays(runCmd("dumpsys display").output)
                    .map { it.first }
                    .filter { it !in currentSessionDisplayIds() }
                    .toList()
            val released = releaseDisplays(ids)
            val summary = results.joinToString("；") + "；残留屏释放 $released/${ids.size}"
            log("SHELL-RESET: $summary")
            runOnUiThread {
                uiState =
                    uiState.copy(
                        shellStateText = getString(R.string.ma_shell_reset_result, results.joinToString("\n"), released, ids.size),
                    )
                refreshShellState()
            }
        }
    }

    private fun promptOverlayPermission(reason: String) {
        if (android.provider.Settings.canDrawOverlays(this)) return
        DarkMessageDialog.show(
            activity = this,
            title = getString(R.string.ma_overlay_title),
            message = getString(R.string.ma_overlay_body, reason),
            actions =
                listOf(
                    DarkMessageDialog.Action(getString(R.string.action_not_now)) {
                        log("DIMMER: 用户暂未授权悬浮窗（暗幕不可用，常亮仍生效）")
                    },
                    DarkMessageDialog.Action(getString(R.string.action_go_grant), DarkMessageDialog.Emphasis.PRIMARY) {
                        try {
                            startActivity(
                                Intent(
                                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:$packageName"),
                                ),
                            )
                        } catch (_: Exception) {
                            log("DIMMER: 无法打开授权页，请手动前往 设置>应用>特殊权限>显示在其他应用上层")
                        }
                    },
                ),
        )
    }

    // ==================== 生命周期 ====================

    override fun onResume() {
        super.onResume()
        SessionController.onMainUiVisibilityChanged(true)
        mainHandler.post(heroTick)
        if (needsDisclaimerAtLaunch(
                DisclaimerPrefs.acceptedVersion(this),
                DisclaimerPrefs.CURRENT_VERSION,
            ) &&
            activeDisclaimer?.isShowing != true
        ) {
            showDisclaimer(requireAcceptance = true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_DISCLAIMER_DEADLINE, disclaimerDeadlineAt)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFinishing || isDestroyed) return
        PanelWindow.resizeShowing(this)
        targetPickerController.dialog?.window?.let {
            val width = (resources.displayMetrics.widthPixels * PanelWindow.WIDTH_FRACTION).toInt()
            it.setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onPause() {
        super.onPause()
        SessionController.onMainUiVisibilityChanged(false)
        mainHandler.removeCallbacks(heroTick)
    }

    override fun onStop() {
        super.onStop()
        SessionController.onMainUiStopped()
    }

    override fun onDestroy() {
        super.onDestroy()
        receiverDetectionDialog?.dismiss()
        runCatching { activeDisclaimer?.dismiss() }
        activeDisclaimer = null
        runCatching { activeWhatsNew?.dismiss() }
        activeWhatsNew = null
        shizukuPermissionListener?.let {
            runCatching { rikka.shizuku.Shizuku.removeRequestPermissionResultListener(it) }
        }
        shizukuPermissionListener = null
        targetPickerController.release()
        if (SessionController.logListener === logListener) SessionController.logListener = null
        if (SessionController.uiHintSink === uiHintSinkRef) SessionController.uiHintSink = null
        SessionController.dialogSink = null
        SessionController.dialogDismissSink = null
        dialogRequestIds.clear()
        if (SessionController.ssidSink === ssidSink) SessionController.ssidSink = null
    }
}
