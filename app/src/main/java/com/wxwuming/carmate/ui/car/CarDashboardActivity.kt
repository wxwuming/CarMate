/** 自绘车屏页面：只协调会话归属、应用启动、输入转发和子面板生命周期。 */
package com.wxwuming.carmate.ui.car

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.Toast
import androidx.core.view.doOnAttach
import com.wxwuming.carmate.R
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.i18n.AppLanguage
import com.wxwuming.carmate.media.MediaSessionsState
import com.wxwuming.carmate.settings.DashboardMaps
import com.wxwuming.carmate.settings.DashboardPrefs
import com.wxwuming.carmate.settings.DisplayPrefs
import com.wxwuming.carmate.ui.car.layout.DashboardLayoutPolicy
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTaskProbeReason
import com.wxwuming.carmate.ui.car.status.DashboardSimSignal
import com.wxwuming.carmate.ui.car.status.DashboardSimSignals
import com.wxwuming.carmate.ui.car.status.DashboardStatus
import com.wxwuming.carmate.ui.car.view.DashboardMetrics
import com.wxwuming.carmate.ui.car.view.DashboardMusicPanel
import com.wxwuming.carmate.ui.car.view.DashboardStatusPanel
import com.wxwuming.carmate.ui.car.view.DashboardWidgets
import com.wxwuming.carmate.ui.car.view.themed
import com.wxwuming.carmate.util.Bg
import java.util.concurrent.atomic.AtomicInteger

/**
 * 编码显示屏上的常驻车机页面，应用投影只占内容区域。
 * @constructor 创建由 Android 管理的页面，无入参。
 */
class CarDashboardActivity :
    Activity(),
    TextureView.SurfaceTextureListener {
    /** 当前会话持有的车机投影。 */
    private lateinit var projection: DashboardProjection

    /** 当前 Activity 实例的输入所有者，旧实例不能修改替换页面的边界。 */
    private val inputOwner = Any()

    /** 应用区域的纹理显示视图。 */
    private lateinit var appView: TextureView

    /** 导航与音乐主页根视图。 */
    private lateinit var homeView: View

    /** 地图与常用操作面板。 */
    private lateinit var appDrawer: View

    /** 侧栏导航按钮。 */
    private lateinit var mapButton: ImageButton

    /** 当前显示应用的返回按钮。 */
    private lateinit var backButton: ImageButton

    /** 侧栏播放或暂停按钮。 */
    private lateinit var dockPlay: ImageButton

    /** 当前页面共享的控件与主题。 */
    private lateinit var widgets: DashboardWidgets

    /** 独立音乐面板。 */
    private lateinit var musicPanel: DashboardMusicPanel

    /** 独立系统状态面板。 */
    private lateinit var statusPanel: DashboardStatusPanel

    /** 最近已经渲染的系统网络与电池快照。 */
    private var lastPhoneStatus: DashboardStatus? = null

    /** 活动 SIM 的最新状态列表。 */
    private var simStatuses = emptyList<DashboardSimSignal>()

    /** 本页面的独立 SIM 信号观察器。 */
    private val simSignals by lazy {
        DashboardSimSignals(applicationContext, onDiagnostic = { SessionController.appendLog("DASHBOARD: SIM $it") }) { statuses ->
            if (simStatuses != statuses) {
                simStatuses = statuses
                lastPhoneStatus?.let(::renderStatus)
            }
        }
    }

    /** 当前解析后的日夜调色板。 */
    private var palette = DashboardPalette.LIGHT

    /** 最近装配的显示配置，用于运行中重新选择宽屏或紧凑布局。 */
    private var layoutConfiguration: Configuration? = null

    /** 页面操作的线程安全代次，旧后台启动和返回不得改变新页面。 */
    private val launchGeneration = AtomicInteger()

    /** 页面是否处于已开始生命周期；停止后不提交新应用启动。 */
    private var pageStarted = false

    /** 以固定回调身份注册主题，旧页面仅清理自己的监听。 */
    private val themeRefreshListener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing && !isDestroyed && !finishIfStale()) applyResolvedTheme(resources.configuration)
        }
    }

    /** 等待纹理就绪后启动的应用。 */
    private var pendingApp: ComponentName? = null

    /** 下一次启动前要退出的应用包列表。 */
    private var pendingStopPackages: List<String> = emptyList()

    /** 当前应用区域内显示的组件。 */
    private var foregroundApp: ComponentName? = null

    /** 当前设备中可启动的地图应用。 */
    private lateinit var installedMaps: List<Pair<Int, ComponentName>>

    /** 用户选定的默认地图组件。 */
    private var homeMap: ComponentName? = null

    /** 当前车机操作面板，避免重复打开。 */
    private var panelDialog: AlertDialog? = null

    /** 只在主线程调度状态与进度刷新。 */
    private val statusHandler = Handler(Looper.getMainLooper())

    /** 恢复指定音乐应用的有界操作。 */
    private val playerResume by lazy {
        DashboardPlayerResume(
            tryPlay = { playerPackage, isActive, result ->
                val dashboardDisplayId = display?.displayId ?: -1
                Bg.run("dashboard-resume-playback") {
                    val status =
                        MediaSessionsState.tryResumePlayer(applicationContext, playerPackage) {
                            isActive() && SessionController.dashboardFor(dashboardDisplayId) === projection
                        }
                    runOnUiThread {
                        if (!isDestroyed && !isFinishing && !finishIfStale()) result(status)
                    }
                }
            },
            launch = ::openPreferredPlayer,
            schedule = { delay, task -> statusHandler.postDelayed({ task() }, delay) },
            onFinished = { result ->
                when (result) {
                    DashboardPlayerResume.Result.PLAY_SENT -> MediaSessionsState.requestResync()
                    DashboardPlayerResume.Result.LAUNCH_FAILED -> notice(R.string.car_app_start_failed)
                    DashboardPlayerResume.Result.TIMED_OUT -> notice(R.string.car_player_resume_timeout)
                    DashboardPlayerResume.Result.NO_ACCESS -> notice(R.string.car_player_resume_no_access)
                }
            },
        )
    }

    /** 系统状态与 SIM 补偿读取定时任务。 */
    private val refreshStatus =
        object : Runnable {
            /**
             * 处理当前页面的run操作。
             * 无入参。
             * @return 无返回值。
             */
            override fun run() {
                simSignals.refresh()
                val state = DashboardStatus.read(applicationContext)
                if (state != lastPhoneStatus) {
                    lastPhoneStatus = state
                    renderStatus(state)
                }
                statusHandler.postDelayed(this, STATUS_REFRESH_MILLIS)
            }
        }

    /** 音乐播放进度定时任务。 */
    private val refreshProgress =
        object : Runnable {
            /**
             * 处理当前页面的run操作。
             * 无入参。
             * @return 无返回值。
             */
            override fun run() {
                renderProgress()
                statusHandler.postDelayed(this, PROGRESS_REFRESH_MILLIS)
            }
        }

    /** 媒体会话变更时刷新音乐面板。 */
    private val refreshMedia: () -> Unit = { runOnUiThread { if (!isDestroyed) renderMedia() } }

    /**
     * 为当前显示屏接入应用语言上下文。
     * @param newBase 系统提供的基础上下文。
     * @return 无返回值。
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(if (Build.VERSION.SDK_INT >= 33) newBase else AppLanguage.localized(newBase))
    }

    /**
     * 校验投影会话归属并装配车屏页面。
     * @param savedInstanceState 系统恢复的页面状态，可为空。
     * @return 无返回值。
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = SessionController.dashboardFor(display?.displayId ?: -1)
        if (source == null || !source.acceptsLaunchToken(intent.getStringExtra(DashboardActivityLaunch.EXTRA_SESSION))) {
            SessionController.appendLog("DASHBOARD: 忽略过期仪表盘启动 display=${display?.displayId ?: -1}")
            finish()
            return
        }
        projection = source
        projection.claimInputOwner(inputOwner)
        SessionController.appendLog("DASHBOARD: 仪表盘绑定当前会话 display=${display?.displayId ?: -1}")
        palette = paletteFor(resources.configuration)
        widgets = DashboardWidgets(this) { palette }
        projection.setThemeRefreshListener(themeRefreshListener)
        installedMaps =
            DashboardMaps.apps.mapNotNull { (name, packages) ->
                packages.firstNotNullOfOrNull(::launcher)?.let { name to it }
            }
        val savedPackage = DashboardPrefs.homeMapPackage(this)
        homeMap = DashboardPrefs.resolveHomeMap(savedPackage, installedMaps)
        SessionController.appendLog(
            "DASHBOARD: 载入默认地图 ${homeMap?.packageName ?: "none"} (saved=${savedPackage ?: "none"})",
        )
        val root =
            LinearLayout(this)
                .apply {
                    orientation = LinearLayout.HORIZONTAL
                }.themed(widgets) {
                    setBackgroundColor(palette.backdrop)
                }
        val configuration = resources.configuration
        layoutConfiguration = Configuration(configuration)
        val layout = DashboardLayoutPolicy.resolve(configuration.screenWidthDp, configuration.screenHeightDp, configuration.fontScale)
        val showSideMusic = layout.musicWidthDp != null
        val area =
            FrameLayout(this)
                .apply {
                    clipToOutline = true
                }.themed(widgets) {
                    background = widgets.rounded(palette.card, 22)
                }
        appView =
            TextureView(this).apply {
                surfaceTextureListener = this@CarDashboardActivity
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateAppInputBounds() }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        area.addView(appView, FrameLayout.LayoutParams(-1, -1))
        homeView = createHome(showSideMusic)
        area.addView(homeView, FrameLayout.LayoutParams(-1, -1))
        val dashboard = LinearLayout(this)
        dashboard.addView(
            area,
            LinearLayout.LayoutParams(0, -1, 1f).apply {
                setMargins(
                    widgets.dp(DashboardMetrics.FRAME_INSET),
                    widgets.dp(DashboardMetrics.FRAME_INSET),
                    if (showSideMusic) 0 else widgets.dp(DashboardMetrics.FRAME_INSET),
                    widgets.dp(DashboardMetrics.FRAME_INSET),
                )
            },
        )
        if (showSideMusic) {
            val sideMusic =
                FrameLayout(this).apply {
                    setPadding(
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                    )
                    addView(createMusic(expanded = true), FrameLayout.LayoutParams(-1, -1))
                }
            dashboard.addView(sideMusic, LinearLayout.LayoutParams(widgets.dp(checkNotNull(layout.musicWidthDp)), -1))
        }
        appDrawer = createAppDrawer().apply { visibility = View.GONE }
        val content =
            FrameLayout(this).apply {
                addView(dashboard, FrameLayout.LayoutParams(-1, -1))
                addView(
                    appDrawer,
                    FrameLayout
                        .LayoutParams(
                            -1,
                            -1,
                        ).apply {
                            setMargins(
                                widgets.dp(DashboardMetrics.FRAME_INSET),
                                widgets.dp(DashboardMetrics.FRAME_INSET),
                                widgets.dp(DashboardMetrics.FRAME_INSET),
                                widgets.dp(DashboardMetrics.FRAME_INSET),
                            )
                        },
                )
            }
        root.addView(
            createDock(showSideMusic),
            LinearLayout
                .LayoutParams(
                    widgets.dp(layout.dockWidthDp),
                    -1,
                ).apply {
                    setMargins(
                        widgets.dp(DashboardMetrics.GAP_COMPACT),
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                        0,
                        widgets.dp(DashboardMetrics.FRAME_INSET),
                    )
                },
        )
        root.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
        root.doOnAttach { view ->
            view.windowInsetsController?.let {
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsets.Type.systemBars())
            }
        }
        setContentView(root)
        MediaSessionsState.addListener(refreshMedia)
        renderMedia()
        val restoredApp = savedInstanceState?.getString(STATE_APP_COMPONENT)?.let(ComponentName::unflattenFromString)
        (restoredApp ?: homeMap.takeIf { showSideMusic })?.let(::selectApp)
    }

    /**
     * 恢复页面并校验会话仍有效。
     * 无入参。
     * @return 无返回值。
     */
    override fun onResume() {
        super.onResume()
        finishIfStale()
    }

    /**
     * 观察自绘窗口失焦后的应用归属，不主动抢回焦点或迁移导航。
     * @param hasFocus 当前窗口是否拥有焦点。
     * @return 无返回值。
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::projection.isInitialized && !isFinishing) projection.inspectTasks(DashboardTaskProbeReason.FOCUS_LOST)
    }

    /**
     * 退出已失去当前投影归属的页面。
     * 无入参。
     * @return 页面已经过期时为 true，否则为 false。
     */
    private fun finishIfStale(): Boolean {
        if (::projection.isInitialized &&
            SessionController.dashboardFor(display?.displayId ?: -1) === projection &&
            projection.ownsInputOwner(inputOwner)
        ) {
            return false
        }
        if (!isFinishing) finish()
        return true
    }

    /**
     * 按新的系统配置刷新主题。
     * @param newConfig 系统变更后的配置。
     * @return 无返回值。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (finishIfStale()) return
        val changed = layoutConfiguration?.diff(newConfig) ?: 0
        if (changed and LAYOUT_CONFIGURATION_MASK != 0) {
            recreate()
            return
        }
        layoutConfiguration = Configuration(newConfig)
        applyResolvedTheme(newConfig)
    }

    /**
     * 保存当前显示的应用，供车屏配置变化后的页面恢复。
     * @param outState Android 提供的实例状态容器。
     * @return 无返回值。
     */
    override fun onSaveInstanceState(outState: Bundle) {
        (pendingApp ?: foregroundApp)?.let { outState.putString(STATE_APP_COMPONENT, it.flattenToString()) }
        super.onSaveInstanceState(outState)
    }

    /**
     * 统一更新所有子面板的日夜主题。
     * @param configuration 用于解析主题的系统配置。
     * @return 无返回值。
     */
    private fun applyResolvedTheme(configuration: Configuration) {
        val next = paletteFor(configuration)
        if (palette === next) return
        palette = next
        widgets.applyTheme()
        panelDialog?.dismiss()
        lastPhoneStatus?.let(::renderStatus)
        if (::musicPanel.isInitialized) renderMedia()
    }

    /**
     * 将返回键交给当前显示内容的返回路径。
     * @param event 系统输入事件。
     * @return 当前事件是否已被页面处理。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK || !::projection.isInitialized) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            returnFromApp()
        }
        return true
    }

    /**
     * 创建导航入口及紧凑模式音乐区域。
     * @param showSideMusic 是否采用独立音乐侧栏。
     * @return 包含导航入口和紧凑音乐区域的可滚动视图。
     */
    private fun createHome(showSideMusic: Boolean): View {
        val content =
            LinearLayout(this)
                .apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(
                        widgets.dp(DashboardMetrics.HOME_INSET),
                        widgets.dp(DashboardMetrics.GAP_LARGE),
                        widgets.dp(DashboardMetrics.HOME_INSET),
                        widgets.dp(DashboardMetrics.GAP_LARGE),
                    )
                }.themed(widgets) {
                    setBackgroundColor(palette.card)
                }
        val brandRow =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    ImageView(context).apply {
                        setImageResource(R.drawable.ic_carmate_badge)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(widgets.dp(DashboardMetrics.BRAND_ICON_SIZE), widgets.dp(DashboardMetrics.BRAND_ICON_SIZE)),
                )
                addView(
                    widgets.label(getString(R.string.app_name), 20, bold = true),
                    LinearLayout.LayoutParams(-2, -2).apply { marginStart = widgets.dp(DashboardMetrics.FRAME_INSET) },
                )
            }
        content.addView(brandRow, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = widgets.dp(DashboardMetrics.GAP_LARGE) })
        content.addView(
            widgets.label(getString(R.string.car_navigation), 28, bold = true),
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = widgets.dp(DashboardMetrics.GAP_SMALL) },
        )
        val selectedMapName = installedMaps.firstOrNull { it.second == homeMap }?.first
        content.addView(
            widgets.label(selectedMapName?.let(::getString) ?: getString(R.string.car_dashboard_choose_navigation), 16, muted = true),
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = widgets.dp(DashboardMetrics.GAP_LARGE) },
        )
        if (installedMaps.isEmpty()) {
            content.addView(widgets.label(getString(R.string.car_no_maps), 20, bold = true))
        } else {
            content.addView(
                widgets.button(getString(R.string.car_open_navigation)) {
                    homeMap?.let(::selectApp) ?: chooseMap()
                },
                LinearLayout.LayoutParams(-1, -2),
            )
            content.addView(
                widgets.button(getString(R.string.car_choose_map), ::chooseMap),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = widgets.dp(DashboardMetrics.GAP_SMALL) },
            )
        }
        if (!showSideMusic) {
            content.addView(
                createMusic(expanded = false),
                LinearLayout
                    .LayoutParams(
                        -1,
                        -2,
                    ).apply { topMargin = widgets.dp(DashboardMetrics.GAP_LARGE) },
            )
        }
        return ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
    }

    /**
     * 创建音乐面板并绑定页面媒体操作。
     * @param expanded 是否位于独立侧栏。
     * @return 已装配的音乐根视图。
     */
    private fun createMusic(expanded: Boolean): View {
        musicPanel = DashboardMusicPanel(this, widgets, { palette }, expanded, ::togglePlayback, ::mediaKey)
        return musicPanel.root
    }

    /**
     * 创建可在矮屏滚动的车机控制侧栏。
     * @param showSideMusic 是否采用独立音乐侧栏。
     * @return 可在矮屏滚动的控制侧栏。
     */
    private fun createDock(showSideMusic: Boolean): View {
        val controls =
            LinearLayout(this)
                .apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(widgets.dp(DashboardMetrics.DOCK_PADDING), 0, widgets.dp(DashboardMetrics.DOCK_PADDING), 0)
                    addView(
                        TextClock(context)
                            .apply {
                                format12Hour = "h:mm"
                                format24Hour = "HH:mm"
                                textSize = 22f
                                typeface = Typeface.MONOSPACE
                                paint.isFakeBoldText = true
                                gravity = Gravity.CENTER
                            }.themed(widgets) {
                                setTextColor(palette.text)
                            },
                        LinearLayout.LayoutParams(-1, -2),
                    )
                    statusPanel = DashboardStatusPanel(this@CarDashboardActivity, widgets) { palette }
                    addView(
                        statusPanel.root,
                        LinearLayout
                            .LayoutParams(
                                -1,
                                -2,
                            ).apply { bottomMargin = widgets.dp(DashboardMetrics.GAP_MEDIUM) },
                    )
                    backButton = widgets.iconButton(R.string.car_back, R.drawable.ic_chev_left, pressed = ::returnFromApp)
                    backButton.isEnabled = false
                    dockPlay = widgets.iconButton(R.string.car_play, R.drawable.ic_play, pressed = ::togglePlayback)
                    mapButton =
                        widgets
                            .iconButton(R.string.car_navigation, R.drawable.ic_dashboard_map) { openNavigation(showSideMusic) }
                            .themed(widgets) { renderMapButton(this) }
                    val apps = widgets.iconButton(R.string.car_apps, R.drawable.ic_menu_grid, pressed = ::showAppDrawer)
                    val settings = widgets.iconButton(R.string.car_dashboard_settings, R.drawable.ic_tab_settings, pressed = ::showSettings)
                    listOf(mapButton, dockPlay, backButton, settings, apps).forEach {
                        addView(
                            it,
                            LinearLayout
                                .LayoutParams(
                                    widgets.dp(DashboardMetrics.DOCK_CONTROL_WIDTH),
                                    widgets.dp(DashboardMetrics.TOUCH_TARGET),
                                ).apply {
                                    setMargins(
                                        0,
                                        widgets.dp(DashboardMetrics.GAP_TIGHT),
                                        0,
                                        widgets.dp(DashboardMetrics.GAP_TIGHT),
                                    )
                                },
                        )
                    }
                }.themed(widgets) {
                    background = widgets.rounded(palette.dock, 10, bordered = true)
                }
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(controls, FrameLayout.LayoutParams(-1, -2))
        }
    }

    /**
     * 创建已安装地图和常用操作的应用面板。
     * 无入参。
     * @return 地图与常用操作的面板视图。
     */
    private fun createAppDrawer(): View {
        val apps = widgets.column()
        val mapButtons =
            installedMaps.map { (name, component) ->
                widgets.button(getString(name)) { selectMap(component) }.apply {
                    isSingleLine = false
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(
                        widgets.dp(DashboardMetrics.DOCK_PADDING),
                        widgets.dp(DashboardMetrics.GAP_SMALL),
                        widgets.dp(DashboardMetrics.DOCK_PADDING),
                        widgets.dp(DashboardMetrics.GAP_SMALL),
                    )
                    runCatching { packageManager.getActivityIcon(component) }.getOrNull()?.let {
                        it.setBounds(0, 0, widgets.dp(DashboardMetrics.APP_ICON_SIZE), widgets.dp(DashboardMetrics.APP_ICON_SIZE))
                        setCompoundDrawables(null, it, null, null)
                        compoundDrawablePadding = widgets.dp(DashboardMetrics.GAP_SMALLEST)
                    }
                }
            }
        val actions =
            listOf(
                widgets
                    .button(getString(R.string.car_return_to_car)) {
                        if (SessionController.returnDashboardToCar(projection)) {
                            appDrawer.visibility = View.GONE
                            updateAppInputBounds()
                        } else {
                            notice(R.string.car_return_to_car_unavailable)
                        }
                    }.apply {
                        gravity = Gravity.CENTER
                        setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_car, 0, 0)
                        compoundDrawablePadding = widgets.dp(DashboardMetrics.GAP_MICRO)
                        setPadding(
                            widgets.dp(DashboardMetrics.GAP_MEDIUM),
                            widgets.dp(DashboardMetrics.GAP_SMALL),
                            widgets.dp(DashboardMetrics.GAP_MEDIUM),
                            widgets.dp(DashboardMetrics.GAP_SMALL),
                        )
                    }.themed(widgets) {
                        compoundDrawableTintList = ColorStateList.valueOf(palette.text)
                    },
                widgets.button(getString(R.string.car_choose_player), ::choosePlayer),
                widgets.button(getString(R.string.car_dashboard_settings), ::showSettings),
            )
        for (button in mapButtons + actions) {
            button.isSingleLine = false
            button.maxLines = 2
            apps.addView(
                button,
                LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, widgets.dp(DashboardMetrics.GAP_MICRO), 0, widgets.dp(DashboardMetrics.GAP_MICRO))
                },
            )
        }
        return ScrollView(this).apply {
            isFillViewport = true
            addView(apps)
        }
    }

    /**
     * 显示应用列表并暂停应用区域输入。
     * 无入参。
     * @return 无返回值。
     */
    private fun showAppDrawer() {
        playerResume.cancel()
        launchGeneration.incrementAndGet()
        pendingApp = null
        pendingStopPackages = emptyList()
        projection.setAppInputBounds(inputOwner, null)
        appDrawer.visibility = View.VISIBLE
    }

    /**
     * 打开默认地图或显示地图选择入口。
     * @param showSideMusic 是否采用独立音乐侧栏。
     * @return 无返回值。
     */
    private fun openNavigation(showSideMusic: Boolean) {
        playerResume.cancel()
        appDrawer.visibility = View.GONE
        if (showSideMusic) {
            val map = homeMap
            if (map != null && pendingApp != map) {
                pendingApp = map
                launchPendingApp(reuseVisibleApp = map == foregroundApp)
            }
            updateAppInputBounds()
        } else {
            showHome()
        }
    }

    /**
     * 启动当前页面的系统和媒体观察。
     * 无入参。
     * @return 无返回值。
     */
    override fun onStart() {
        super.onStart()
        pageStarted = true
        if (::statusPanel.isInitialized) {
            simSignals.start()
            statusHandler.post(refreshStatus)
            statusHandler.post(refreshProgress)
            launchPendingApp(reuseVisibleApp = true)
            projection.inspectTasks(DashboardTaskProbeReason.PAGE_STARTED)
        }
    }

    /**
     * 停止页面定时任务并释放信号监听。
     * 无入参。
     * @return 无返回值。
     */
    override fun onStop() {
        pageStarted = false
        launchGeneration.incrementAndGet()
        if (::projection.isInitialized) projection.inspectTasks(DashboardTaskProbeReason.PAGE_STOPPED)
        playerResume.cancel()
        statusHandler.removeCallbacks(refreshStatus)
        statusHandler.removeCallbacks(refreshProgress)
        if (::statusPanel.isInitialized) simSignals.stop()
        super.onStop()
    }

    /**
     * 更新网络、电池及各 SIM 的展示。
     * @param state 最新系统网络与电池快照。
     * @return 无返回值。
     */
    private fun renderStatus(state: DashboardStatus) = statusPanel.render(state, simStatuses)

    /**
     * 显示实际已安装的地图选择列表。
     * 无入参。
     * @return 无返回值。
     */
    private fun chooseMap() {
        if (installedMaps.isEmpty()) {
            notice(R.string.car_no_maps)
            return
        }
        showPanel(R.string.car_choose_map, mapOptions())
    }

    /**
     * 生成已安装地图的选择操作。
     * 无入参。
     * @return 地图名称与对应操作组成的列表。
     */
    private fun mapOptions(): List<Pair<String, () -> Unit>> =
        installedMaps.map { (name, component) -> getString(name) to { selectMap(component) } }

    /**
     * 保存默认地图并启动所选应用。
     * @param component 待启动的应用组件。
     * @return 无返回值。
     */
    private fun selectMap(component: ComponentName) {
        val previousPackage = homeMap?.packageName
        homeMap = component
        renderMapButton(mapButton)
        val saved = DashboardPrefs.setHomeMapPackage(this, component.packageName)
        SessionController.appendLog(
            "DASHBOARD: 切换默认地图 ${previousPackage ?: "none"} → ${component.packageName} (saved=$saved)",
        )
        val stopMaps = DashboardMaps.otherInstalledPackages(this, component.packageName)
        selectApp(component, stopPackages = stopMaps)
    }

    /**
     * 显示车机设置入口。
     * 无入参。
     * @return 无返回值。
     */
    private fun showSettings() {
        showPanel(
            R.string.car_dashboard_settings,
            listOf(getString(R.string.car_choose_map) to ::chooseMap, getString(R.string.car_choose_player) to ::choosePlayer),
        )
    }

    /**
     * 显示车机上的操作选择面板。
     * @param heading 本次操作使用的 heading 参数。
     * @param options 本次操作使用的 options 参数。
     * @return 无返回值。
     */
    private fun showPanel(
        heading: Int,
        options: List<Pair<String, () -> Unit>>,
    ) {
        panelDialog?.dismiss()
        val dialog =
            AlertDialog
                .Builder(
                    this,
                    if (palette === DashboardPalette.DARK) {
                        android.R.style.Theme_Material_Dialog_Alert
                    } else {
                        android.R.style.Theme_Material_Light_Dialog_Alert
                    },
                ).setTitle(heading)
                .setItems(options.map { it.first }.toTypedArray()) { _, selected -> options[selected].second() }
                .setNegativeButton(R.string.action_close, null)
                .create()
        panelDialog = dialog
        projection.setAppInputBounds(inputOwner, null)
        dialog.setOnDismissListener {
            if (panelDialog === dialog) {
                panelDialog = null
                updateAppInputBounds()
            }
        }
        dialog.show()
    }

    /**
     * 切换回自绘主页并暂停应用输入。
     * 无入参。
     * @return 无返回值。
     */
    private fun showHome() {
        launchGeneration.incrementAndGet()
        pendingApp = null
        pendingStopPackages = emptyList()
        foregroundApp = null
        appDrawer.visibility = View.GONE
        projection.setAppInputBounds(inputOwner, null)
        homeView.visibility = View.VISIBLE
        backButton.isEnabled = false
    }

    /**
     * 按当前显示内容执行返回操作。
     * 无入参。
     * @return 无返回值。
     */
    private fun returnFromApp() {
        playerResume.cancel()
        if (appDrawer.visibility == View.VISIBLE) {
            appDrawer.visibility = View.GONE
            if (foregroundApp == null) showHome() else updateAppInputBounds()
            return
        }
        if (foregroundApp == null) {
            showHome()
            return
        }
        pendingApp = null
        pendingStopPackages = emptyList()
        val generation = launchGeneration.incrementAndGet()
        projection.appBack(canAct = { generation == launchGeneration.get() && projection.ownsInputOwner(inputOwner) }) {
            runOnUiThread {
                if (!isDestroyed && !isFinishing && generation == launchGeneration.get()) showHome()
            }
        }
    }

    /**
     * 准备应用启动并登记待处理目标。
     * @param component 待启动的应用组件。
     * @param stopPackages 启动前需要退出的应用包列表。
     * @return 无返回值。
     */
    private fun selectApp(
        component: ComponentName,
        stopPackages: List<String> = emptyList(),
    ) {
        playerResume.cancel()
        pendingApp = component
        pendingStopPackages = stopPackages
        launchPendingApp()
    }

    /**
     * 启动仍属于当前页面轮次的应用请求。
     * @param reuseVisibleApp 是否复用当前可见应用实例。
     * @return 无返回值。
     */
    private fun launchPendingApp(reuseVisibleApp: Boolean = false) {
        if (!pageStarted || finishIfStale()) return
        val component = pendingApp ?: return
        val stopPackages = pendingStopPackages
        launchInAppArea(
            component,
            reuseVisibleApp = reuseVisibleApp,
            isMap = installedMaps.any { (_, map) -> map == component },
            stopPackages = stopPackages,
        )
    }

    /**
     * 在投影的应用区域启动目标应用。
     * @param component 待启动的应用组件。
     * @param reuseVisibleApp 是否复用当前可见应用实例。
     * @param isMap 本次操作使用的 isMap 参数。
     * @param stopPackages 启动前需要退出的应用包列表。
     * @param canLaunch 启动动作仍属于当前会话的有效性检查。
     * @param onLaunched 本次操作使用的 onLaunched 参数。
     * @return 当前轮次是否接受应用启动。
     */
    private fun launchInAppArea(
        component: ComponentName,
        reuseVisibleApp: Boolean = false,
        isMap: Boolean = false,
        stopPackages: List<String> = emptyList(),
        canLaunch: () -> Boolean = { true },
        onLaunched: ((Boolean) -> Unit)? = null,
    ): Boolean {
        val texture = appView.surfaceTexture ?: return false
        if (!pageStarted || appView.width <= 0 || appView.height <= 0) return false
        val generation = launchGeneration.incrementAndGet()
        val requestActive = { generation == launchGeneration.get() && projection.ownsInputOwner(inputOwner) && canLaunch() }
        projection.openApp(component, texture, appView.width, appView.height, reuseVisibleApp, isMap, stopPackages, requestActive) { ok ->
            runOnUiThread {
                if (isDestroyed || isFinishing || !requestActive() || finishIfStale()) {
                    onLaunched?.invoke(false)
                    return@runOnUiThread
                }
                if (ok) {
                    pendingApp = null
                    pendingStopPackages = emptyList()
                    foregroundApp = component
                    appDrawer.visibility = View.GONE
                    homeView.visibility = View.GONE
                    backButton.isEnabled = true
                    updateAppInputBounds()
                } else if (onLaunched == null) {
                    showHome()
                    notice(if (isMap) R.string.car_map_start_failed_retry else R.string.car_app_start_failed)
                }
                onLaunched?.invoke(ok)
            }
        }
        return true
    }

    /**
     * 打开用户保存的音乐应用。
     * @param playerPackage 本次操作使用的 playerPackage 参数。
     * @param canLaunch 启动动作仍属于当前会话的有效性检查。
     * @param onLaunched 本次操作使用的 onLaunched 参数。
     * @return 无返回值。
     */
    private fun openPreferredPlayer(
        playerPackage: String,
        canLaunch: () -> Boolean,
        onLaunched: (Boolean) -> Unit,
    ) {
        if (finishIfStale()) {
            onLaunched(false)
            return
        }
        val component = launcher(playerPackage)
        if (component == null || !launchInAppArea(component, canLaunch = canLaunch, onLaunched = onLaunched)) onLaunched(false)
    }

    /**
     * 将应用区域有效边界交给投影输入转发。
     * 无入参。
     * @return 无返回值。
     */
    private fun updateAppInputBounds() {
        if (foregroundApp == null ||
            appView.width <= 0 ||
            appView.height <= 0 ||
            panelDialog != null ||
            appDrawer.visibility == View.VISIBLE
        ) {
            projection.setAppInputBounds(inputOwner, null)
            return
        }
        val origin = IntArray(2)
        appView.getLocationOnScreen(origin)
        projection.setAppInputBounds(inputOwner, Rect(origin[0], origin[1], origin[0] + appView.width, origin[1] + appView.height))
    }

    /**
     * 在应用纹理可用后继续待处理启动。
     * @param texture 系统管理的应用纹理。
     * @param width 新纹理宽度，单位像素。
     * @param height 新纹理高度，单位像素。
     * @return 无返回值。
     */
    override fun onSurfaceTextureAvailable(
        texture: SurfaceTexture,
        width: Int,
        height: Int,
    ) {
        launchPendingApp(reuseVisibleApp = true)
    }

    /**
     * 更新应用纹理尺寸对应的输入边界。
     * @param texture 系统管理的应用纹理。
     * @param width 新纹理宽度，单位像素。
     * @param height 新纹理高度，单位像素。
     * @return 无返回值。
     */
    override fun onSurfaceTextureSizeChanged(
        texture: SurfaceTexture,
        width: Int,
        height: Int,
    ) {
        projection.resizeAppSurface(texture, width, height)
        updateAppInputBounds()
    }

    /**
     * 接收纹理帧更新通知。
     * @param texture 系统管理的应用纹理。
     * @return 无返回值。
     */
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    /**
     * 释放应用纹理对应的投影输入与显示资源。
     * @param texture 系统管理的应用纹理。
     * @return 允许系统释放纹理时为 true。
     */
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val resumeApp = pendingApp ?: foregroundApp
        val resumeStops = pendingStopPackages
        showHome()
        pendingApp = resumeApp
        pendingStopPackages = resumeStops
        projection.releaseTexture(texture)
        return false
    }

    /**
     * 查找指定已安装包的可启动组件。
     * @param packageName 目标应用包名。
     * @return 可启动组件，未安装或没有入口时为空。
     */
    private fun launcher(packageName: String): ComponentName? =
        runCatching { packageManager.getLaunchIntentForPackage(packageName)?.component }.getOrNull()

    /**
     * 显示已安装音乐应用的选择入口。
     * 无入参。
     * @return 无返回值。
     */
    private fun choosePlayer() {
        val manager = packageManager
        val mediaIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
        val browsers = Intent("android.media.browse.MediaBrowserService")
        Bg.run("dashboard-players") {
            val packages =
                MEDIA_PACKAGES + manager.queryIntentActivities(mediaIntent, 0).map { it.activityInfo.packageName } +
                    manager.queryIntentServices(browsers, 0).map { it.serviceInfo.packageName } +
                    listOfNotNull(MediaSessionsState.nowPlaying?.pkg)
            val players =
                packages
                    .distinct()
                    .mapNotNull { pkg ->
                        val component = launcher(pkg) ?: return@mapNotNull null
                        val name =
                            runCatching {
                                manager.getApplicationLabel(manager.getApplicationInfo(pkg, 0)).toString()
                            }.getOrDefault(pkg)
                        name to component
                    }.sortedBy { it.first }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                if (players.isEmpty()) {
                    notice(R.string.car_no_players)
                    return@runOnUiThread
                }
                showPanel(
                    R.string.car_choose_player,
                    players.map { (name, component) ->
                        name to {
                            DashboardPrefs.setPreferredPlayerPackage(this, component.packageName)
                            val activePlayer = MediaSessionsState.nowPlaying
                            if (activePlayer?.playing == true && activePlayer.pkg != component.packageName) {
                                mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                            }
                            selectApp(component)
                        }
                    },
                )
            }
        }
    }

    /** 同步侧栏播放动作和音乐面板，无入参、无返回值。 */
    private fun renderMedia() {
        val playing = MediaSessionsState.nowPlaying?.playing == true
        dockPlay.setImageResource(if (playing) R.drawable.ic_dashboard_pause else R.drawable.ic_play)
        dockPlay.contentDescription = getString(if (playing) R.string.car_pause else R.string.car_play)
        dockPlay.tooltipText = dockPlay.contentDescription
        musicPanel.render()
    }

    /** 刷新音乐进度，无入参、无返回值。 */
    private fun renderProgress() = musicPanel.renderProgress()

    /**
     * 按真实播放状态暂停或恢复当前音乐。
     * 无入参。
     * @return 无返回值。
     */
    private fun togglePlayback() {
        if (finishIfStale()) return
        if (MediaSessionsState.nowPlaying?.playing == true) {
            playerResume.cancel()
            mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        } else {
            val player = DashboardPrefs.preferredPlayerPackage(this)
            if (player != null) playerResume.play(player) else mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
        }
    }

    /**
     * 在后台发送当前媒体操作并请求同步。
     * @param keyCode 本次操作使用的 keyCode 参数。
     * @return 无返回值。
     */
    private fun mediaKey(keyCode: Int) {
        Bg.run("dashboard-media") {
            if (!MediaSessionsState.controlCurrentPlayer(applicationContext, keyCode)) {
                SessionController.dispatchMediaKey(keyCode)
            }
            MediaSessionsState.requestResync()
        }
    }

    /**
     * 显示本地化操作结果提示。
     * @param message 本地化提示资源 ID。
     * @return 无返回值。
     */
    private fun notice(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    /**
     * 显示当前默认地图的真实应用图标。
     * @param view 需要更新的原生控件。
     * @return 无返回值。
     */
    private fun renderMapButton(view: ImageButton) {
        val icon = homeMap?.let { runCatching { packageManager.getActivityIcon(it) }.getOrNull() }
        if (icon == null) {
            view.imageTintList = ColorStateList.valueOf(palette.text)
            view.setImageResource(R.drawable.ic_dashboard_map)
        } else {
            view.imageTintList = null
            view.setImageDrawable(icon)
        }
    }

    /**
     * 结合用户偏好、车机和系统配置解析主题。
     * @param configuration 用于解析主题的系统配置。
     * @return 解析后的日间或夜间语义色组。
     */
    private fun paletteFor(configuration: Configuration): DashboardPalette {
        val phoneNight = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val vehicleNight = if (::projection.isInitialized) projection.vehicleNightMode else null
        val useDark = DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.dashboardThemeMode(this), vehicleNight, phoneNight)
        return if (useDark) DashboardPalette.DARK else DashboardPalette.LIGHT
    }

    /**
     * 释放主题、媒体监听和临时面板。
     * 无入参。
     * @return 无返回值。
     */
    override fun onDestroy() {
        pageStarted = false
        launchGeneration.incrementAndGet()
        if (::projection.isInitialized) {
            projection.clearThemeRefreshListener(themeRefreshListener)
            projection.releaseInputOwner(inputOwner)
        }
        playerResume.cancel()
        MediaSessionsState.removeListener(refreshMedia)
        panelDialog?.dismiss()
        super.onDestroy()
    }

    private companion object {
        /** 保存当前应用组件使用的页面状态键。 */
        const val STATE_APP_COMPONENT = "dashboard.current_app_component"

        /** 需要重建布局的 Android 配置位掩码，主题切换不在其中。 */
        const val LAYOUT_CONFIGURATION_MASK =
            ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or
                ActivityInfo.CONFIG_SCREEN_LAYOUT or ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or ActivityInfo.CONFIG_DENSITY or
                ActivityInfo.CONFIG_FONT_SCALE

        /** 系统状态与 SIM 补偿读取周期，单位毫秒。 */
        const val STATUS_REFRESH_MILLIS = 5_000L

        /** 播放进度刷新周期，单位毫秒。 */
        const val PROGRESS_REFRESH_MILLIS = 1_000L

        /** 音乐选择器优先查询的常见播放器，仍以实际安装与可启动入口为准。 */
        val MEDIA_PACKAGES =
            listOf(
                "com.spotify.music",
                "com.google.android.apps.youtube.music",
                "com.apple.android.music",
                "deezer.android.app",
                "org.videolan.vlc",
                "com.netease.cloudmusic",
                "com.tencent.qqmusic",
                "com.kugou.android",
            )
    }
}
