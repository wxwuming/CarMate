/** 协调会话车屏、嵌入应用屏和输入；显示资源、几何及任务解析由独立模块负责。 */
package com.wxwuming.carmate.ui.car

import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.Binder
import android.view.KeyEvent
import android.view.Surface
import com.wxwuming.carmate.session.EventCommandRouter
import com.wxwuming.carmate.shizuku.CarInputClient
import com.wxwuming.carmate.shizuku.ICarInput
import com.wxwuming.carmate.shizuku.Shell
import com.wxwuming.carmate.ui.car.projection.DashboardAppDisplayPort
import com.wxwuming.carmate.ui.car.projection.DashboardBackProbe
import com.wxwuming.carmate.ui.car.projection.DashboardDisplayLease
import com.wxwuming.carmate.ui.car.projection.DashboardDisplaySize
import com.wxwuming.carmate.ui.car.projection.DashboardDisplayState
import com.wxwuming.carmate.ui.car.projection.DashboardTouchTarget
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 一个 CarPlay 会话的车机自绘投影。
 * @constructor 创建尚未接入编码器的投影。
 * @param context 应用上下文，用于获取 Shizuku 与组件名。
 * @param width 编码画面宽度，单位像素。
 * @param height 编码画面高度，单位像素。
 * @param log 固定操作及异常类型诊断入口。
 */
internal class DashboardProjection(
    /** 会话使用的应用上下文，不持有 Activity。 */
    private val context: Context,
    /** 编码画面宽度，单位像素。 */
    val width: Int,
    /** 编码画面高度，单位像素。 */
    val height: Int,
    /** 非身份诊断输出。 */
    private val log: (String) -> Unit,
) : AutoCloseable,
    EventCommandRouter.TouchTarget {
    /** 车屏逻辑密度，单位 dpi。 */
    private val dpi = dashboardDisplayDpi(width, height)
    /** 最终关闭标记，所有异步动作均须核对。 */
    private val closed = AtomicBoolean(false)
    /** 串行运行应用启动、纹理解绑和可见性观察，避免主线程 Shell I/O。 */
    private val worker =
        ScheduledThreadPoolExecutor(1) { task -> Thread(task, "car-dashboard-apps").apply { isDaemon = true } }.apply {
            setExecuteExistingDelayedTasksAfterShutdownPolicy(false)
        }
    /** 串行保护显示屏与一次手势；UI 回调不能等待此同步注入锁。 */
    private val displayLock = Any()
    /** 由 Shizuku 监听死亡的会话资源所有者。 */
    private val displayOwner = Binder()
    /** 本会话车屏 Activity 的独立启动身份。 */
    private val activityLaunch = DashboardActivityLaunch()
    /** 编码屏坐标中的完整自绘区域。 */
    private val dashboardBounds = Rect(0, 0, width, height)
    /** 当前接入的 Shizuku 输入与显示服务。 */
    private var input: ICarInput? = null

    /** 编码显示屏 ID；无锁读取供同步输入期间的 Activity 核对。 */
    /** 接收端最近一次明确的日夜模式，未知时为空。 */
    @Volatile
    private var carDisplay = -1

    /** 当前页面主题刷新监听。 */
    @Volatile
    var vehicleNightMode: Boolean? = null
        private set

    @Volatile
    private var themeRefreshListener: (() -> Unit)? = null

    /**
     * 安装当前页面的主题刷新监听。
     * @param listener 新监听；为空时移除。
     * @return 无返回值。
     */
    fun setThemeRefreshListener(listener: (() -> Unit)?) {
        themeRefreshListener = listener
    }

    /**
     * 发布接收端主题变化。
     * @param nightMode 接收端日夜模式，未知时为空。
     * @return 无返回值。
     */
    fun updateNightMode(nightMode: Boolean?) {
        if (vehicleNightMode == nightMode) return
        vehicleNightMode = nightMode
        themeRefreshListener?.invoke()
    }

    /** 请求当前页面重新解析主题，无入参、无返回值。 */
    fun refreshTheme() {
        themeRefreshListener?.invoke()
    }

    /** 一次手势固定使用的目标及坐标快照。 */
    private var pointerTarget: DashboardTouchTarget? = null
    /** 最近一次注入的目标横坐标，单位像素。 */
    private var pointerX = 0
    /** 最近一次注入的目标纵坐标，单位像素。 */
    private var pointerY = 0
    /** 当前有界返回观察，由应用工作队列读写。 */
    private var backProbe: DashboardBackProbe? = null

    /** 应用屏属于会话；纹理解绑不会释放显示屏或迁移地图任务。 */
    private val appDisplayLease = DashboardDisplayLease(DashboardAppDisplayPort({ checkNotNull(input) }, displayOwner, log))

    /** 当前已生效的应用屏身份与尺寸。 */
    private val appDisplay: DashboardDisplayState? get() = appDisplayLease.current

    /** 当前页面允许直接发送地图触控的内容边界；UI 线程无锁发布。 */
    @Volatile
    private var appInputBounds: Rect? = null

    /**
     * 接入编码器或在回屏时重绑原车屏。
     * @param surface 当前视频编码器输入 Surface。
     * @return 无返回值；创建或接入失败显式抛错。
     */
    fun attach(surface: Surface) {
        val displayId =
            synchronized(displayLock) {
                check(!closed.get()) { "Dashboard already closed" }
                val controller =
                    input ?: checkNotNull(CarInputClient.awaitReady(context, INPUT_READY_TIMEOUT_MS)) { "Shizuku input service unavailable" }
                input = controller
                if (carDisplay > 0) {
                    check(controller.setDisplaySurface(carDisplay, surface)) { "Could not reattach the dashboard display" }
                    return
                }
                carDisplay = controller.createOwnedDisplay("CarPlayDashboard", width, height, dpi, surface, true, true, displayOwner)
                check(carDisplay > 0) { "Could not create the dashboard display" }
                carDisplay
            }
        val component = ComponentName(context, CarDashboardActivity::class.java)
        check(startActivity(activityLaunch.command(component.flattenToString(), displayId))) { "Could not start the dashboard activity" }
        log("DASHBOARD: 显示就绪 ${width}x$height @$dpi dpi, display=$displayId")
    }

    /**
     * 核对页面是否由本会话启动。
     * @param token Activity 携带的随机会话标记。
     * @return 是否匹配当前投影。
     */
    fun acceptsLaunchToken(token: String?): Boolean = activityLaunch.matches(token)

    /**
     * 无锁核对编码屏归属，避免 UI 回调与同步输入互相等待。
     * @param displayId 页面所在的显示屏 ID。
     * @return 该屏是否仍属于本投影。
     */
    fun ownsDisplay(displayId: Int): Boolean = displayId > 0 && carDisplay == displayId && !closed.get()

    /** 返回本会话现存显示屏集合，无入参；由非 UI 的资源查询调用。 */
    fun displayIds(): Set<Int> = synchronized(displayLock) { listOfNotNull(carDisplay.takeIf { it > 0 }, appDisplay?.id).toSet() }

    /**
     * 无锁发布地图可触控区域，保存独立坐标快照。
     * @param bounds 编码屏中的有效矩形；为空时暂停地图输入。
     * @return 无返回值；非法矩形显式拒绝。
     */
    fun setAppInputBounds(bounds: Rect?) {
        require(bounds == null || !bounds.isEmpty) { "Dashboard application input bounds must not be empty" }
        appInputBounds = bounds?.let(::Rect)
    }

    /** 在让屏时仅分离编码器，保留自绘与地图任务；无入参，返回分离是否成功。 */
    fun detachEncoder(): Boolean =
        synchronized(displayLock) {
            val controller = input ?: return@synchronized false
            if (closed.get() || carDisplay <= 0) return@synchronized false
            pointerTarget?.let {
                runCatching { controller.pointerUp(it.id, pointerX, pointerY) }
                pointerTarget = null
            }
            runCatching { controller.setDisplaySurface(carDisplay, null) }.getOrDefault(false)
        }

    /** 提供 HID 坐标映射使用的编码宽度，单位像素。 */
    override val videoWidth: Int get() = width
    /** 提供 HID 坐标映射使用的编码高度，单位像素。 */
    override val videoHeight: Int get() = height

    /**
     * 将同一手势持续送到按下时选定的显示屏。
     * @param x 编码车屏横坐标，单位像素。
     * @param y 编码车屏纵坐标，单位像素。
     * @param down 当前触点是否仍按下。
     * @return 是否成功注入当前触摸动作。
     */
    override fun sendTouch(
        x: Int,
        y: Int,
        down: Boolean,
    ): Boolean =
        synchronized(displayLock) {
            val controller = input ?: return@synchronized false
            if (closed.get() || carDisplay <= 0) return@synchronized false
            val current = pointerTarget
            if (!down && current == null) return@synchronized false
            val target = current ?: touchTarget(x, y)
            pointerX = ((x - target.bounds.left) * target.width / target.bounds.width()).coerceIn(0, target.width - 1)
            pointerY = ((y - target.bounds.top) * target.height / target.bounds.height()).coerceIn(0, target.height - 1)
            val written = runCatching { sendTouch(controller, target.id, pointerX, pointerY, down, current != null) }.getOrDefault(false)
            pointerTarget = if (down && (written || current != null)) target else null
            written
        }

    /**
     * 按内容边界选择直接地图输入或自绘页面输入。
     * @param x 编码车屏横坐标，单位像素。
     * @param y 编码车屏纵坐标，单位像素。
     * @return 手势起点的显示屏和坐标快照。
     */
    private fun touchTarget(
        x: Int,
        y: Int,
    ): DashboardTouchTarget {
        val bounds = appInputBounds
        val app = appDisplay
        if (bounds != null && app != null && bounds.contains(x, y)) return DashboardTouchTarget(app.id, bounds, app.width, app.height)
        return DashboardTouchTarget(carDisplay, dashboardBounds, width, height)
    }

    /**
     * 将返回键交给自绘页面，其他按键交给当前内容屏。
     * @param keyCode Android 按键码。
     * @return 当前按键是否成功注入。
     */
    fun key(keyCode: Int): Boolean =
        synchronized(displayLock) {
            if (closed.get() || carDisplay <= 0) return@synchronized false
            val app = if (keyCode != KeyEvent.KEYCODE_BACK && appInputBounds != null) appDisplay else null
            runCatching {
                input?.keyEvent(app?.id ?: carDisplay, keyCode) == true
            }.getOrDefault(false)
        }

    /**
     * 在应用工作队列准备显示屏并启动当前请求。
     * @param component 已安装应用的启动组件。
     * @param texture 当前内容视图纹理。
     * @param width 内容区域宽度，单位像素。
     * @param height 内容区域高度，单位像素。
     * @param reuseVisibleApp 是否允许复用同屏的可见目标。
     * @param verifyMap 是否有界检查地图启动后仍然可见。
     * @param stopPackages 启动前需要停止的其他地图包名。
     * @param canLaunch 当前操作是否仍有效的线程安全检查。
     * @param completed 启动结果回调；调用方负责切回 UI 线程。
     * @return 无返回值。
     */
    fun openApp(
        component: ComponentName,
        texture: SurfaceTexture,
        width: Int,
        height: Int,
        reuseVisibleApp: Boolean,
        verifyMap: Boolean,
        stopPackages: List<String> = emptyList(),
        canLaunch: () -> Boolean = { true },
        completed: (Boolean) -> Unit,
    ) {
        /**
         * 报告本轮启动结果。
         * @param success 是否完成启动。
         * @return 无返回值。
         */
        fun finish(success: Boolean) {
            if (!success && !closed.get()) log("DASHBOARD: 应用打开失败 ${component.packageName}")
            completed(success)
        }
        if (!enqueue {
                if (closed.get() || !canLaunch()) return@enqueue completed(false)
                val previousDisplay = appDisplay?.id
                val display =
                    runCatching { ensureAppDisplay(texture, width, height) }.getOrNull()
                if (display == null || closed.get()) return@enqueue finish(false)
                if (!canLaunch()) return@enqueue completed(false)
                if (reuseVisibleApp && previousDisplay == display.id && hasVisibleApp(display, component.packageName) != false) {
                    return@enqueue finish(true)
                }
                stopConflictingPackages(stopPackages, keepPackage = component.packageName)
                if (closed.get() || !canLaunch()) return@enqueue completed(false)
                if (!runCatching { launchApp(component, display.id) }.getOrDefault(false)) return@enqueue finish(false)
                if (verifyMap) {
                    // A successful am start can still be followed by the map immediately exiting.
                    checkAfterMapLaunch(display, component.packageName, ::finish)
                } else {
                    finish(true)
                }
            }
        ) {
            finish(false)
        }
    }

    /**
     * 停止用户选定地图以外的已安装地图。
     * @param packages 已安装的候选包名。
     * @param keepPackage 本次需要保留的目标包。
     * @return 无返回值。
     */
    private fun stopConflictingPackages(
        packages: List<String>,
        keepPackage: String,
    ) {
        for (pkg in packages.distinct()) {
            if (pkg == keepPackage || closed.get()) continue
            val command = dashboardForceStopCommand(pkg) ?: continue
            val result = Shell.exec("$command 2>&1", timeoutMs = MAP_STOP_TIMEOUT_MS)
            if (result.ok) {
                log("DASHBOARD: 切换导航前已停止旧导航 $pkg")
            } else {
                log("DASHBOARD: 停止旧导航失败 $pkg (exit=${result.exitCode})")
            }
        }
    }

    /**
     * 在地图启动后有界观察其任务是否仍在应用屏。
     * @param display 本次启动所属的显示屏。
     * @param packageName 目标地图包名。
     * @param completed 最终结果回调。
     * @param remaining 尚可执行的观察次数。
     * @return 无返回值。
     */
    private fun checkAfterMapLaunch(
        display: DashboardDisplayState,
        packageName: String,
        completed: (Boolean) -> Unit,
        remaining: Int = MAP_CHECK_ATTEMPTS,
    ) {
        try {
            worker.schedule({
                if (closed.get() || appDisplay?.id != display.id) {
                    completed(false)
                } else if (hasVisibleApp(display, packageName) != false) {
                    completed(true)
                } else if (remaining > 1) {
                    checkAfterMapLaunch(display, packageName, completed, remaining - 1)
                } else {
                    completed(false)
                }
            }, MAP_CHECK_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            completed(false)
        }
    }

    /**
     * 临时解绑已退出视图的纹理，导航任务仍留在本会话应用屏。
     * @param texture TextureView 移交释放责任的纹理。
     * @return 无返回值；失败保留资源并记录，不迁移任务。
     */
    fun releaseTexture(texture: SurfaceTexture) {
        if (!enqueue {
                try {
                    synchronized(displayLock) {
                        appDisplayLease.retire(texture)
                    }
                } catch (error: Exception) {
                    log("DASHBOARD: 应用纹理解绑失败 error=${error.javaClass.simpleName}")
                }
            }
        ) {
            texture.release()
        }
    }

    /**
     * 在工作队列原地调整当前纹理的应用屏，不重启导航。
     * @param texture 尺寸回调所属的纹理。
     * @param width 内容区域宽度，单位像素。
     * @param height 内容区域高度，单位像素。
     * @return 无返回值；过期纹理不修改当前屏，失败写诊断。
     */
    fun resizeAppSurface(texture: SurfaceTexture, width: Int, height: Int) {
        if (width <= 0 || height <= 0) {
            log("DASHBOARD: 忽略无效应用区域尺寸 ${width}x$height")
            return
        }
        enqueue {
            try {
                synchronized(displayLock) {
                    appDisplayLease.resize(texture, DashboardDisplaySize(width, height, dashboardAppDisplayDpi(width, height, dpi)))
                }
            } catch (error: Exception) {
                log("DASHBOARD: 应用区域调整失败 error=${error.javaClass.simpleName}")
            }
        }
    }

    /**
     * 向地图发送一次返回，并有界检查是否退出。
     * @param onEmpty 地图退出后通知页面恢复首页。
     * @return 无返回值。
     */
    fun appBack(onEmpty: () -> Unit) {
        enqueue {
            if (closed.get() || backProbe != null) return@enqueue
            val display = appDisplay ?: return@enqueue onEmpty()
            if (hasVisibleApp(display) == false) return@enqueue returnToDashboardHome(onEmpty)
            backProbe = DashboardBackProbe(display, onEmpty)
            runCatching { input?.keyEvent(display.id, KeyEvent.KEYCODE_BACK) }
            scheduleBackProbe()
        }
    }

    /** 安排下一次返回观察，无入参、无返回值。 */
    private fun scheduleBackProbe() {
        try {
            worker.schedule(::checkAfterAppBack, BACK_CHECK_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            backProbe = null
        }
    }

    /** 处理一次返回后的可见性观察，无入参、无返回值。 */
    private fun checkAfterAppBack() {
        val probe = backProbe ?: return
        backProbe = null
        if (closed.get() || appDisplay?.id != probe.display.id) return
        if (hasVisibleApp(probe.display) == false) {
            returnToDashboardHome(probe.onEmpty)
        } else if (probe.remaining > 1) {
            backProbe = probe.copy(remaining = probe.remaining - 1)
            scheduleBackProbe()
        }
    }

    /**
     * 查询目标应用屏的可见任务，不输出完整 Shell 快照。
     * @param display 应用屏快照。
     * @param packageName 需要核对的包名；为空表示任意可见任务。
     * @return 是否可见；系统输出不可解析时为 null。
     */
    private fun hasVisibleApp(
        display: DashboardDisplayState,
        packageName: String? = null,
    ): Boolean? {
        val snapshot = Shell.exec("cmd activity stack list", timeoutMs = TASK_SNAPSHOT_TIMEOUT_MS)
        return if (snapshot.ok) hasVisibleDashboardTask(snapshot.output, display.id, packageName) else null
    }

    /**
     * 通知页面地图已退出。
     * @param onEmpty 恢复首页的调用方回调。
     * @return 无返回值。
     */
    private fun returnToDashboardHome(onEmpty: () -> Unit) {
        log("DASHBOARD: 应用已退出，返回自绘首页")
        onEmpty()
    }

    /**
     * 在显示锁内创建或重绑会话应用屏，不因纹理变化迁移任务。
     * @param texture 新视图纹理。
     * @param width 内容宽度，单位像素。
     * @param height 内容高度，单位像素。
     * @return 当前已生效的显示屏快照。
     */
    private fun ensureAppDisplay(
        texture: SurfaceTexture,
        width: Int,
        height: Int,
    ): DashboardDisplayState =
        synchronized(displayLock) {
            check(!closed.get()) { "Dashboard already closed" }
            val appDpi = dashboardAppDisplayDpi(width, height, dpi)
            appDisplayLease.attach(texture, DashboardDisplaySize(width, height, appDpi))
        }

    /**
     * 使用普通启动入口打开应用。
     * @param component 已安装应用组件。
     * @param displayId 目标应用显示屏 ID。
     * @return Shell 是否报告启动成功。
     */
    private fun launch(
        component: ComponentName,
        displayId: Int,
    ): Boolean {
        val name = component.flattenToString()
        require(name.matches(Regex("[a-zA-Z0-9_.$/]+"))) { "Invalid Android component" }
        return startActivity("am start --display $displayId -n '$name'")
    }

    /**
     * 优先使用已有地图车载入口，失败后使用普通入口。
     * @param component 用户选定的已安装应用组件。
     * @param displayId 本会话的应用显示屏 ID。
     * @return 是否成功提交启动。
     */
    private fun launchApp(
        component: ComponentName,
        displayId: Int,
    ): Boolean {
        val carEntry =
            when (component.packageName) {
                "com.autonavi.minimap" -> "com.autonavi.minimap/com.autonavi.map.activity.UcarSplashActivity"
                "com.baidu.BaiduMap" -> "com.baidu.BaiduMap/com.baidu.hicar.HiCarWelcomeScreen"
                else -> null
            }
        if (carEntry != null) {
            val startsCarMode =
                startActivity(
                    "am start --display $displayId --activity-single-top " +
                        "-n $carEntry " +
                        "-a com.ucar.intent.action.UCAR -c com.ucar.intent.category.UCAR " +
                        "--ez isUcarMode true --ei displayId $displayId --ei screenMode $CAR_MAP_SCREEN_MODE " +
                        "--ez isUCarNaviUseVerticalScreenLayout false",
                )
            if (startsCarMode) {
                log("DASHBOARD: 已启动车载横屏入口 ${component.packageName}")
                return true
            }
            log("DASHBOARD: 车载入口不可用，尝试普通地图入口 ${component.packageName}")
        }
        return launch(component, displayId)
    }

    /**
     * 执行已校验参数构成的启动命令。
     * @param command 由本模块生成的 Android Activity 启动命令。
     * @return 退出成功且没有 Android Error 行时为 true。
     */
    private fun startActivity(command: String): Boolean {
        if (closed.get()) return false
        val result = Shell.exec("$command 2>&1")
        return result.ok && result.output.lineSequence().none { it.trimStart().startsWith("Error", ignoreCase = true) }
    }

    /**
     * 向应用串行工作队列提交操作。
     * @param block 不执行 UI 操作的后台任务。
     * @return 队列是否接收任务，关闭后为 false。
     */
    private fun enqueue(block: () -> Unit): Boolean =
        try {
            worker.execute(block)
            true
        } catch (_: RejectedExecutionException) {
            false
        }

    /** 最终释放本会话的显示屏与工作队列，无入参、无返回值。 */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(displayLock) {
            appInputBounds = null
            runCatching { appDisplayLease.close() }.onFailure {
                log("DASHBOARD: 应用屏释放失败 error=${it.javaClass.simpleName}")
            }
            if (carDisplay > 0) runCatching { input?.releaseDisplay(carDisplay) }
            carDisplay = -1
            input = null
            pointerTarget = null
        }
        worker.shutdown()
    }

    /**
     * 将手势状态转换为底层按下、移动或抬起。
     * @param controller 当前 Shizuku 服务。
     * @param id 输入目标显示屏 ID。
     * @param x 目标横坐标，单位像素。
     * @param y 目标纵坐标，单位像素。
     * @param down 本次是否按下。
     * @param wasDown 上一次是否已经按下。
     * @return 底层是否成功注入动作。
     */
    private fun sendTouch(
        controller: ICarInput,
        id: Int,
        x: Int,
        y: Int,
        down: Boolean,
        wasDown: Boolean,
    ): Boolean =
        when {
            down && !wasDown -> controller.pointerDown(id, x, y)
            down -> controller.pointerMove(id, x, y)
            wasDown -> controller.pointerUp(id, x, y)
            else -> false
        }

    private companion object {
        /** 等待 Shizuku 输入服务的最长时长，单位毫秒。 */
        const val INPUT_READY_TIMEOUT_MS = 2_500L

        /** 停止旧地图命令的最长时长，单位毫秒。 */
        const val MAP_STOP_TIMEOUT_MS = 2_000L

        /** 地图启动后最多观察的次数。 */
        const val MAP_CHECK_ATTEMPTS = 3

        /** 地图启动可见性检查间隔，单位毫秒。 */
        const val MAP_CHECK_DELAY_MS = 750L

        /** 地图返回后的观察间隔，单位毫秒。 */
        const val BACK_CHECK_DELAY_MS = 300L

        /** 后台任务快照读取的最长时长，单位毫秒。 */
        const val TASK_SNAPSHOT_TIMEOUT_MS = 800L

        /** 沿用既有地图车载入口的 screenMode 参数值，不推断其私有语义。 */
        const val CAR_MAP_SCREEN_MODE = 1
    }
}
