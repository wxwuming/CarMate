/** 车机显示与声音设置页（Compose 重构版）：按「日常常用 / 声音与切换 / 兼容兜底与实验」清晰分层。 */
package com.wxwuming.carmate.ui.compose.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.BuildConfig
import com.wxwuming.carmate.R
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.audio.AudioDuckingPrefs
import com.wxwuming.carmate.bt.AutoConnectPrefs
import com.wxwuming.carmate.bt.BluetoothRecoveryPrefs
import com.wxwuming.carmate.compat.CompatibilityPrefs
import com.wxwuming.carmate.compat.ScreenBorrowMode
import com.wxwuming.carmate.compat.ScreenReturnStrategy
import com.wxwuming.carmate.compat.VehiclePreset
import com.wxwuming.carmate.compat.VehiclePresetRuntime
import com.wxwuming.carmate.service.ScreenOffTileService
import com.wxwuming.carmate.settings.DisplayPanelFragment
import com.wxwuming.carmate.settings.DisplayPrefs
import com.wxwuming.carmate.settings.MediaPrefs
import com.wxwuming.carmate.settings.VideoSource
import com.wxwuming.carmate.settings.VideoSourcePrefs
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryDivider
import com.wxwuming.carmate.ui.compose.components.AiryPill
import com.wxwuming.carmate.ui.compose.components.AirySectionHeader
import com.wxwuming.carmate.ui.compose.components.AirySegmentedControl
import com.wxwuming.carmate.ui.compose.components.AirySliderRow
import com.wxwuming.carmate.ui.compose.components.AirySwitchRow
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.components.CarMateIcons
import com.wxwuming.carmate.ui.compose.theme.CarMateColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 所有车型共用的高级设置项数量，单位项，用于展示个性化设置计数。 */
private const val BASE_ADVANCED_SETTING_COUNT = 8

/**
 * 显示并保存车机页面、声音与兼容实验设置。
 * @param onBack 可选的返回操作。
 * @param onFeedback 可选的设置结果提示；未提供时使用本页消息条。
 * @return 无返回值。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarDisplaySettingsScreen(
    onBack: (() -> Unit)? = null,
    onFeedback: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val palette = CarMateColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    /** 显示设置操作结果；@param msg 本地化提示；@return 无返回值。 */
    fun notifyUser(msg: String) {
        if (onFeedback != null) {
            onFeedback(msg)
        } else {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }
    }

    // ---- 当前上下文条件（按需动态显隐，避免无关项刷屏）----
    val isDashboardSource = remember { VideoSourcePrefs.get(context) == VideoSource.DASHBOARD }
    val currentPreset = remember { VehiclePresetRuntime.current }
    val isCheryPreset = currentPreset == VehiclePreset.CHERY
    val isVwPreset = currentPreset == VehiclePreset.VOLKSWAGEN
    val isRemoteFlavor = BuildConfig.FLAVOR == "remote"

    // ---- Tier 1: 日常显示与连接 ----
    var autoConnect by remember { mutableStateOf(AutoConnectPrefs.enabled(context)) }
    var scalePercent by remember { mutableIntStateOf(DisplayPrefs.scalePercent(context)) }
    var fps by remember { mutableIntStateOf(DisplayPrefs.fps(context)) }
    var screenOff by remember { mutableStateOf(DisplayPrefs.screenOffOnConnect(context)) }
    var borrowMode by remember { mutableStateOf(CompatibilityPrefs.screenBorrowMode(context)) }
    var borrowCarWithConfirmed by remember { mutableStateOf(CompatibilityPrefs.screenBorrowReleaseCarWithEnabled(context)) }

    // ---- Tier 2: 声音与座舱主题 ----
    var defaultAudioMode by remember { mutableStateOf(MediaPrefs.defaultAudioMode(context)) }
    var duckSlider by remember { mutableFloatStateOf(AudioDuckingPrefs.progressOfDb(AudioDuckingPrefs.duckDb(context)).toFloat()) }
    var musicAttSlider by remember {
        mutableFloatStateOf(AudioDuckingPrefs.progressOfMusicAttenuationDb(AudioDuckingPrefs.musicAttenuationDb(context)).toFloat())
    }
    var dashboardTheme by remember { mutableStateOf(DisplayPrefs.dashboardThemeMode(context)) }

    // ---- Tier 3: 兼容兜底与实验项（默认折叠）----
    var advancedExpanded by remember { mutableStateOf(false) }
    var reconnectOnDrop by remember { mutableStateOf(AutoConnectPrefs.reconnectOnDropEnabled(context)) }
    var disconnectBtProfiles by remember { mutableStateOf(AutoConnectPrefs.disconnectProfilesBeforeConnect(context)) }
    var silentBtProbe by remember { mutableStateOf(BluetoothRecoveryPrefs.enabled(context)) }
    var transcodeMismatch by remember { mutableStateOf(CompatibilityPrefs.transcodeOnGeometryMismatch(context)) }
    var plainFallback by remember { mutableStateOf(CompatibilityPrefs.plainFallback(context)) }
    var audioBaseline by remember { mutableStateOf(CompatibilityPrefs.audioBaseline(context)) }
    var expMicUplink by remember { mutableStateOf(MediaPrefs.experimentalMicUplink(context)) }
    var expCallFocus by remember { mutableStateOf(MediaPrefs.experimentalCallAudioFocus(context)) }
    var cheryDisableBt by remember { mutableStateOf(CompatibilityPrefs.cheryDisableBluetooth(context)) }
    var passatReturn by remember { mutableStateOf(CompatibilityPrefs.screenReturnStrategy(context)) }
    var wiredUsb by remember { mutableStateOf(CompatibilityPrefs.experimentalWiredUsb(context)) }

    val visibleAdvancedTotal =
        BASE_ADVANCED_SETTING_COUNT + (if (isCheryPreset) 1 else 0) + (if (isVwPreset) 1 else 0) + (if (isRemoteFlavor) 1 else 0)
    val customizedAdvancedCount =
        listOf(
            reconnectOnDrop != AutoConnectPrefs.RECONNECT_ON_DROP_DEFAULT,
            disconnectBtProfiles != AutoConnectPrefs.DISCONNECT_BT_PROFILES_DEFAULT,
            silentBtProbe != BluetoothRecoveryPrefs.DEFAULT,
            transcodeMismatch != CompatibilityPrefs.TRANSCODE_ON_GEOMETRY_MISMATCH_DEFAULT,
            plainFallback != CompatibilityPrefs.PLAIN_FALLBACK_DEFAULT,
            audioBaseline != CompatibilityPrefs.AUDIO_BASELINE_DEFAULT,
            expMicUplink != MediaPrefs.EXPERIMENTAL_MIC_UPLINK_DEFAULT,
            expCallFocus != MediaPrefs.EXPERIMENTAL_CALL_AUDIO_FOCUS_DEFAULT,
            isCheryPreset && cheryDisableBt != CompatibilityPrefs.CHERY_DISABLE_BLUETOOTH_DEFAULT,
            isVwPreset && passatReturn != ScreenReturnStrategy.OFF,
            isRemoteFlavor && wiredUsb != CompatibilityPrefs.EXPERIMENTAL_WIRED_USB_DEFAULT,
        ).count { it }

    /** 恢复所有高级实验的默认选择，无入参、无返回值。 */
    fun resetAdvancedDefaults() {
        reconnectOnDrop = AutoConnectPrefs.RECONNECT_ON_DROP_DEFAULT
        AutoConnectPrefs.setReconnectOnDropEnabled(context, reconnectOnDrop)
        disconnectBtProfiles = AutoConnectPrefs.DISCONNECT_BT_PROFILES_DEFAULT
        AutoConnectPrefs.setDisconnectProfilesBeforeConnect(context, disconnectBtProfiles)
        silentBtProbe = BluetoothRecoveryPrefs.DEFAULT
        BluetoothRecoveryPrefs.setEnabled(context, silentBtProbe)
        transcodeMismatch = CompatibilityPrefs.TRANSCODE_ON_GEOMETRY_MISMATCH_DEFAULT
        CompatibilityPrefs.setTranscodeOnGeometryMismatch(context, transcodeMismatch)
        plainFallback = CompatibilityPrefs.PLAIN_FALLBACK_DEFAULT
        CompatibilityPrefs.setPlainFallback(context, plainFallback)
        audioBaseline = CompatibilityPrefs.AUDIO_BASELINE_DEFAULT
        CompatibilityPrefs.setAudioBaseline(context, audioBaseline)
        expMicUplink = MediaPrefs.EXPERIMENTAL_MIC_UPLINK_DEFAULT
        MediaPrefs.setExperimentalMicUplink(context, expMicUplink)
        expCallFocus = MediaPrefs.EXPERIMENTAL_CALL_AUDIO_FOCUS_DEFAULT
        MediaPrefs.setExperimentalCallAudioFocus(context, expCallFocus)
        cheryDisableBt = CompatibilityPrefs.CHERY_DISABLE_BLUETOOTH_DEFAULT
        CompatibilityPrefs.setCheryDisableBluetooth(context, cheryDisableBt)
        passatReturn = ScreenReturnStrategy.OFF
        CompatibilityPrefs.setScreenReturnStrategy(context, passatReturn)
        if (isRemoteFlavor) {
            wiredUsb = CompatibilityPrefs.EXPERIMENTAL_WIRED_USB_DEFAULT
            CompatibilityPrefs.setExperimentalWiredUsb(context, wiredUsb)
        }
        notifyUser(context.getString(R.string.cds_reset_done))
    }

    val liveStreaming = SessionController.videoSender?.isRunning == true

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.cds_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.text,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = CarMateIcons.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = palette.text,
                            )
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = palette.bg,
                            titleContentColor = palette.text,
                        ),
                )
            }
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = palette.text,
                    contentColor = palette.card,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.cds_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )

            // ==================== Tier 1: 日常显示与连接 ====================
            AirySectionHeader(
                title = stringResource(R.string.cds_tier1_title),
                subtitle = stringResource(R.string.cds_tier1_sub),
            )
            AiryCard(padding = PaddingValues(16.dp)) {
                AirySwitchRow(
                    title = stringResource(R.string.cds_auto_connect_title),
                    subtitle = stringResource(R.string.cds_auto_connect_sub),
                    icon = CarMateIcons.Sparkle,
                    checked = autoConnect,
                    onCheckedChange = { enabled ->
                        autoConnect = enabled
                        DisplayPanelFragment.applyAutoConnect(context, enabled)
                        notifyUser(context.getString(if (enabled) R.string.sf_auto_connect_on else R.string.sf_auto_connect_off))
                    },
                )
                AiryDivider()

                // 分辨率缩放 + 3 个快捷档位
                val scaleNote =
                    if (liveStreaming) {
                        stringResource(R.string.sf_scale_running, SessionController.activeScalePercent)
                    } else {
                        stringResource(R.string.lay_next_connection)
                    }
                AirySliderRow(
                    title = stringResource(R.string.cds_scale_title),
                    subtitle = scaleNote,
                    valueLabel = "$scalePercent%",
                    value = scalePercent.toFloat(),
                    valueRange = DisplayPrefs.SCALE_MIN.toFloat()..DisplayPrefs.SCALE_MAX.toFloat(),
                    steps = (DisplayPrefs.SCALE_MAX - DisplayPrefs.SCALE_MIN) / DisplayPrefs.SCALE_STEP - 1,
                    onValueChange = { raw ->
                        val snapped =
                            ((raw - DisplayPrefs.SCALE_MIN) / DisplayPrefs.SCALE_STEP).roundToInt() *
                                DisplayPrefs.SCALE_STEP + DisplayPrefs.SCALE_MIN
                        scalePercent = snapped.coerceIn(DisplayPrefs.SCALE_MIN, DisplayPrefs.SCALE_MAX)
                    },
                    onValueChangeFinished = {
                        DisplayPrefs.setScalePercent(context, scalePercent)
                        notifyUser(context.getString(R.string.sf_scale_saved, scalePercent))
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        75 to R.string.cds_scale_preset_compact,
                        100 to R.string.cds_scale_preset_standard,
                        125 to R.string.cds_scale_preset_sharp,
                    ).forEach { (presetVal, labelRes) ->
                        AiryPill(
                            text = stringResource(labelRes),
                            tone = if (scalePercent == presetVal) AiryTone.ACCENT else AiryTone.NEUTRAL,
                            onClick = {
                                scalePercent = presetVal
                                DisplayPrefs.setScalePercent(context, presetVal)
                                notifyUser(context.getString(R.string.sf_scale_saved, presetVal))
                            },
                        )
                    }
                }
                AiryDivider()

                // 帧率选择
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.cds_fps_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.lay_target_fps_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AirySegmentedControl(
                        options =
                            listOf(
                                30 to stringResource(R.string.cds_fps_30),
                                60 to stringResource(R.string.cds_fps_60),
                            ),
                        selected = if (fps < 60) 30 else 60,
                        onSelect = { target ->
                            fps = target
                            DisplayPrefs.setFps(context, target)
                            val live = SessionController.videoSender?.isRunning == true
                            if (live) SessionController.activeTargetFps = target
                            notifyUser(context.getString(if (live) R.string.sf_fps_live else R.string.sf_fps_set, target))
                        },
                    )
                }
                AiryDivider()

                // 连接时真息屏
                AirySwitchRow(
                    title = stringResource(R.string.cds_screen_off_title),
                    subtitle = stringResource(R.string.cds_screen_off_sub),
                    icon = CarMateIcons.Power,
                    checked = screenOff,
                    onCheckedChange = { enabled ->
                        screenOff = enabled
                        DisplayPrefs.setScreenOffOnConnect(context, enabled)
                        SessionController.applyScreenOffPreference(enabled)
                        ScreenOffTileService.requestRefresh(context)
                        notifyUser(context.getString(if (enabled) R.string.sf_screen_off_on else R.string.sf_screen_off_off))
                    },
                )
                AiryDivider()

                // 切回原车界面时的画面策略（已去除实验标记）
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.lay_screen_borrow_mode),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(4.dp))
                    val needsLegacyConfirm = borrowMode == ScreenBorrowMode.RELEASE && !borrowCarWithConfirmed
                    Text(
                        text =
                            stringResource(
                                if (needsLegacyConfirm) R.string.lay_screen_borrow_legacy_confirm else R.string.lay_screen_borrow_mode_desc,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (needsLegacyConfirm) palette.warnText else palette.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AirySegmentedControl(
                        options =
                            listOf(
                                ScreenBorrowMode.PAUSE to stringResource(R.string.cds_borrow_pause),
                                ScreenBorrowMode.CONTINUE to stringResource(R.string.cds_borrow_continue),
                                ScreenBorrowMode.RELEASE to stringResource(R.string.cds_borrow_release),
                            ),
                        selected = borrowMode,
                        onSelect = { selected ->
                            if (selected == borrowMode) {
                                if (selected == ScreenBorrowMode.RELEASE && !borrowCarWithConfirmed) {
                                    CompatibilityPrefs.confirmScreenBorrowReleaseCarWith(context)
                                    borrowCarWithConfirmed = true
                                    notifyUser(context.getString(R.string.lay_screen_borrow_carwith_enabled))
                                }
                            } else {
                                borrowMode = selected
                                CompatibilityPrefs.setScreenBorrowMode(context, selected)
                                borrowCarWithConfirmed = CompatibilityPrefs.screenBorrowReleaseCarWithEnabled(context)
                                notifyUser(context.getString(R.string.lay_next_connection))
                            }
                        },
                    )
                    if (needsLegacyConfirm) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                CompatibilityPrefs.confirmScreenBorrowReleaseCarWith(context)
                                borrowCarWithConfirmed = true
                                notifyUser(context.getString(R.string.lay_screen_borrow_carwith_enabled))
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.warn),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.warnText),
                        ) {
                            Text(stringResource(R.string.cds_borrow_confirm_btn), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // ==================== Tier 2: 声音与座舱主题 ====================
            AirySectionHeader(
                title = stringResource(R.string.cds_tier2_title),
                subtitle = stringResource(R.string.cds_tier2_sub),
            )
            AiryCard(padding = PaddingValues(16.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.cds_audio_mode_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.cds_audio_mode_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AirySegmentedControl(
                        options =
                            listOf(
                                MediaPrefs.DefaultAudioMode.ASK to stringResource(R.string.cds_audio_ask),
                                MediaPrefs.DefaultAudioMode.ENABLE to stringResource(R.string.cds_audio_on),
                                MediaPrefs.DefaultAudioMode.VIDEO_ONLY to stringResource(R.string.cds_audio_video),
                            ),
                        selected = defaultAudioMode,
                        onSelect = { mode ->
                            defaultAudioMode = mode
                            MediaPrefs.setDefaultAudioMode(context, mode)
                            notifyUser(
                                context.getString(
                                    when (mode) {
                                        MediaPrefs.DefaultAudioMode.ASK -> R.string.sf_default_audio_ask
                                        MediaPrefs.DefaultAudioMode.ENABLE -> R.string.sf_default_audio_enable
                                        MediaPrefs.DefaultAudioMode.VIDEO_ONLY -> R.string.sf_default_audio_video_only
                                    },
                                ),
                            )
                        },
                    )
                }
                AiryDivider()

                val duckDb = AudioDuckingPrefs.dbOfProgress(duckSlider.roundToInt())
                val duckLabel =
                    if (duckDb == 0) {
                        stringResource(R.string.lay_duck_level_off)
                    } else {
                        stringResource(R.string.lay_duck_level_value, duckDb)
                    }
                AirySliderRow(
                    title = stringResource(R.string.cds_duck_title),
                    subtitle = stringResource(R.string.cds_duck_sub),
                    valueLabel = duckLabel,
                    value = duckSlider,
                    valueRange = 0f..30f,
                    onValueChange = { duckSlider = it },
                    onValueChangeFinished = {
                        val db = AudioDuckingPrefs.dbOfProgress(duckSlider.roundToInt())
                        AudioDuckingPrefs.setDuckDb(context, db)
                        SessionController.applyDuckDb(db)
                        notifyUser(
                            if (db == 0) {
                                context.getString(R.string.sf_duck_off)
                            } else {
                                context.getString(R.string.sf_duck_saved, db)
                            },
                        )
                    },
                )
                AiryDivider()

                val musicAttDb = AudioDuckingPrefs.musicAttenuationDbOfProgress(musicAttSlider.roundToInt())
                AirySliderRow(
                    title = stringResource(R.string.cds_music_att_title),
                    subtitle = stringResource(R.string.cds_music_att_sub),
                    valueLabel = stringResource(R.string.lay_duck_level_value, musicAttDb),
                    value = musicAttSlider,
                    valueRange = 0f..(-AudioDuckingPrefs.MUSIC_ATTENUATION_MIN_DB).toFloat(),
                    onValueChange = { next ->
                        musicAttSlider = next
                        val db = AudioDuckingPrefs.musicAttenuationDbOfProgress(next.roundToInt())
                        AudioDuckingPrefs.setMusicAttenuationDb(context, db)
                        SessionController.applyMusicAttenuationDb(db)
                    },
                )

                // 自绘座舱外观主题：仅当视频源为「自绘座舱」时显示，使用 CarWith 时隐藏减噪
                if (isDashboardSource) {
                    AiryDivider()
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(
                            text = stringResource(R.string.cds_dash_theme_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.cds_dash_theme_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        AirySegmentedControl(
                            options =
                                listOf(
                                    DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE to stringResource(R.string.cds_theme_vehicle),
                                    DisplayPrefs.DashboardThemeMode.FOLLOW_PHONE to stringResource(R.string.cds_theme_phone),
                                    DisplayPrefs.DashboardThemeMode.LIGHT to stringResource(R.string.cds_theme_light),
                                    DisplayPrefs.DashboardThemeMode.DARK to stringResource(R.string.cds_theme_dark),
                                ),
                            selected = dashboardTheme,
                            onSelect = { mode ->
                                dashboardTheme = mode
                                DisplayPrefs.setDashboardThemeMode(context, mode)
                                SessionController.notifyDashboardThemePreferenceChanged()
                                notifyUser(
                                    context.getString(
                                        when (mode) {
                                            DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE -> R.string.sf_dashboard_theme_vehicle
                                            DisplayPrefs.DashboardThemeMode.FOLLOW_PHONE -> R.string.sf_dashboard_theme_phone
                                            DisplayPrefs.DashboardThemeMode.LIGHT -> R.string.sf_dashboard_theme_light
                                            DisplayPrefs.DashboardThemeMode.DARK -> R.string.sf_dashboard_theme_dark
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            // ==================== Tier 3: 车机兼容与实验项（默认折叠）====================
            AiryCard(padding = PaddingValues(16.dp)) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { advancedExpanded = !advancedExpanded }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(CarMateIcons.Tune, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cds_tier3_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text =
                                if (advancedExpanded) {
                                    stringResource(R.string.cds_tier3_sub)
                                } else {
                                    stringResource(R.string.cds_tier3_collapsed_hint, visibleAdvancedTotal, customizedAdvancedCount)
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (customizedAdvancedCount > 0) palette.accentText else palette.textSecondary,
                        )
                    }
                    Icon(
                        imageVector = if (advancedExpanded) CarMateIcons.ExpandLess else CarMateIcons.ExpandMore,
                        contentDescription = null,
                        tint = palette.textMuted,
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.field,
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    CarMateIcons.Info,
                                    contentDescription = null,
                                    tint = palette.accentText,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp),
                                )
                                Text(
                                    text = stringResource(R.string.cds_adv_banner),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = ::resetAdvancedDefaults,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                        ) {
                            Icon(CarMateIcons.Reset, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.cds_reset_defaults), style = MaterialTheme.typography.labelLarge)
                        }

                        Spacer(Modifier.height(8.dp))
                        AirySwitchRow(
                            title = stringResource(R.string.cds_reconnect_drop_title),
                            subtitle = stringResource(R.string.cds_reconnect_drop_sub),
                            checked = reconnectOnDrop,
                            onCheckedChange = { enabled ->
                                reconnectOnDrop = enabled
                                AutoConnectPrefs.setReconnectOnDropEnabled(context, enabled)
                                notifyUser(
                                    context.getString(if (enabled) R.string.sf_reconnect_on_drop_on else R.string.sf_reconnect_on_drop_off),
                                )
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_bt_detach_title),
                            subtitle = stringResource(R.string.cds_bt_detach_sub),
                            checked = disconnectBtProfiles,
                            onCheckedChange = { enabled ->
                                disconnectBtProfiles = enabled
                                AutoConnectPrefs.setDisconnectProfilesBeforeConnect(context, enabled)
                                notifyUser(
                                    context.getString(
                                        if (enabled) R.string.sf_disconnect_bt_profiles_on else R.string.sf_disconnect_bt_profiles_off,
                                    ),
                                )
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_bt_silent_probe_title),
                            subtitle = stringResource(R.string.cds_bt_silent_probe_sub),
                            checked = silentBtProbe,
                            onCheckedChange = { enabled ->
                                silentBtProbe = enabled
                                BluetoothRecoveryPrefs.setEnabled(context, enabled)
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_transcode_title),
                            subtitle = stringResource(R.string.cds_transcode_sub),
                            checked = transcodeMismatch,
                            onCheckedChange = { enabled ->
                                transcodeMismatch = enabled
                                CompatibilityPrefs.setTranscodeOnGeometryMismatch(context, enabled)
                                notifyUser(
                                    context.getString(
                                        if (enabled) R.string.sf_transcode_mismatch_on else R.string.sf_transcode_mismatch_off,
                                    ),
                                )
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_plain_title),
                            subtitle = stringResource(R.string.cds_plain_sub),
                            checked = plainFallback,
                            onCheckedChange = { enabled ->
                                plainFallback = enabled
                                CompatibilityPrefs.setPlainFallback(context, enabled)
                                notifyUser(context.getString(if (enabled) R.string.sf_plain_on else R.string.sf_plain_off))
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_audio_base_title),
                            subtitle = stringResource(R.string.cds_audio_base_sub),
                            checked = audioBaseline,
                            onCheckedChange = { enabled ->
                                audioBaseline = enabled
                                CompatibilityPrefs.setAudioBaseline(context, enabled)
                                notifyUser(
                                    context.getString(if (enabled) R.string.sf_audio_fallback_on else R.string.sf_audio_fallback_off),
                                )
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_mic_uplink_title),
                            subtitle = stringResource(R.string.cds_mic_uplink_sub),
                            checked = expMicUplink,
                            onCheckedChange = { enabled ->
                                expMicUplink = enabled
                                MediaPrefs.setExperimentalMicUplink(context, enabled)
                                notifyUser(
                                    context.getString(if (enabled) R.string.sf_exp_mic_uplink_on else R.string.sf_exp_mic_uplink_off),
                                )
                            },
                        )
                        AiryDivider()
                        AirySwitchRow(
                            title = stringResource(R.string.cds_call_focus_title),
                            subtitle = stringResource(R.string.cds_call_focus_sub),
                            checked = expCallFocus,
                            onCheckedChange = { enabled ->
                                expCallFocus = enabled
                                MediaPrefs.setExperimentalCallAudioFocus(context, enabled)
                                notifyUser(
                                    context.getString(if (enabled) R.string.sf_exp_call_focus_on else R.string.sf_exp_call_focus_off),
                                )
                            },
                        )

                        // 按车型适配动态展示奇瑞 / 大众专项开关，避免干扰其他车机用户
                        if (isCheryPreset) {
                            AiryDivider()
                            AirySwitchRow(
                                title = stringResource(R.string.cds_chery_bt_title),
                                subtitle = stringResource(R.string.cds_chery_bt_sub),
                                checked = cheryDisableBt,
                                onCheckedChange = { enabled ->
                                    cheryDisableBt = enabled
                                    CompatibilityPrefs.setCheryDisableBluetooth(context, enabled)
                                    notifyUser(
                                        context.getString(
                                            if (enabled) R.string.sf_chery_disable_bt_on else R.string.sf_chery_disable_bt_off,
                                        ),
                                    )
                                },
                            )
                        }

                        if (isVwPreset) {
                            AiryDivider()
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(
                                    text = stringResource(R.string.cds_passat_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.lay_passat_return_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                                Spacer(Modifier.height(10.dp))
                                AirySegmentedControl(
                                    options =
                                        listOf(
                                            ScreenReturnStrategy.OFF to stringResource(R.string.lay_passat_off),
                                            ScreenReturnStrategy.REBUILD_RETRY to stringResource(R.string.lay_passat_retry),
                                            ScreenReturnStrategy.DISCONNECT_AFTER_FAILURES to
                                                stringResource(
                                                    R.string.lay_passat_disconnect,
                                                ),
                                            ScreenReturnStrategy.NO_REBUILD to stringResource(R.string.lay_passat_norebuild),
                                        ),
                                    selected = passatReturn,
                                    onSelect = { strategy ->
                                        passatReturn = strategy
                                        CompatibilityPrefs.setScreenReturnStrategy(context, strategy)
                                        notifyUser(
                                            context.getString(
                                                when (strategy) {
                                                    ScreenReturnStrategy.OFF -> R.string.sf_passat_off
                                                    ScreenReturnStrategy.REBUILD_RETRY -> R.string.sf_passat_retry
                                                    ScreenReturnStrategy.DISCONNECT_AFTER_FAILURES -> R.string.sf_passat_disconnect
                                                    ScreenReturnStrategy.NO_REBUILD -> R.string.sf_passat_norebuild
                                                },
                                            ),
                                        )
                                    },
                                )
                            }
                        }

                        if (isRemoteFlavor) {
                            AiryDivider()
                            AirySwitchRow(
                                title = stringResource(R.string.cds_wired_usb_title),
                                subtitle = stringResource(R.string.cds_wired_usb_sub),
                                checked = wiredUsb,
                                onCheckedChange = { enabled ->
                                    wiredUsb = enabled
                                    CompatibilityPrefs.setExperimentalWiredUsb(context, enabled)
                                    notifyUser(context.getString(if (enabled) R.string.sf_wired_usb_on else R.string.sf_wired_usb_off))
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
