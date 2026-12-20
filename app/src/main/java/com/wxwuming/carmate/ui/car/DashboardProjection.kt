/** 协调会话车屏、嵌入应用屏和输入；显示资源、几何及任务解析由独立模块负责。 */
package com.wxwuming.carmate.ui.car

import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.Binder
import android.os.SystemClock
import android.view.KeyEvent
import android.view.Surface
import com.wxwuming.carmate.session.EventCommandRouter
import com.wxwuming.carmate.shizuku.CarInputClient
import com.wxwuming.carmate.shizuku.ICarInput
import com.wxwuming.carmate.shizuku.Shell
import com.wxwuming.carmate.ui.car.projection.DashboardAppDisplayPort
import com.wxwuming.carmate.ui.car.projection.DashboardAppOperation
import com.wxwuming.carmate.ui.car.projection.DashboardAppReuse
import com.wxwuming.carmate.ui.car.projection.DashboardBackProbe
import com.wxwuming.carmate.ui.car.projection.DashboardDisplayLease
import com.wxwuming.carmate.ui.car.projection.DashboardDisplaySize
import com.wxwuming.carmate.ui.car.projection.DashboardDisplayState
import com.wxwuming.carmate.ui.car.projection.DashboardPageOwnership
import com.wxwuming.carmate.ui.car.projection.DashboardThemeListener
import com.wxwuming.carmate.ui.car.projection.DashboardTouchTarget
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTaskProbeGate
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTaskProbeReason
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTaskReporter
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTaskSample
import java.util.concurrent.ConcurrentHashMap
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
    @Volatile
    private var carDisplay = -1

    /** 接收端最近一次明确的日夜模式，未知时为空。 */
    @Volatile
    var vehicleNightMode: Boolean? = null
        private set

    /** 当前页面主题监听及身份比较清理，不使用同步输入锁。 */
    private val themeRefreshListener = DashboardThemeListener()

    /**
     * 安装当前页面的主题刷新监听。
     * @param listener 当前页面的新监听身份。
     * @return 无返回值。
     */
    fun setThemeRefreshListener(listener: () -> Unit) = themeRefreshListener.set(listener)

    /**
     * 仅清理调用页面仍拥有的主题监听。
     * @param listener 该页面原先注册的同一个回调。
     * @return 无返回值。
     */
    fun clearThemeRefreshListener(listener: () -> Unit) {
        themeRefreshListener.clear(listener)
    }

    /**
     * 发布接收端主题变化。
     * @param nightMode 接收端日夜模式，未知时为空。
     * @return 无返回值。
     */
    fun updateNightMode(nightMode: Boolean?) {
        if (vehicleNightMode == nightMode) return
        vehicleNightMode = nightMode
        themeRefreshListener.refresh()
    }

    /** 请求当前页面重新解析主题，无入参、无返回值。 */
    fun refreshTheme() {
        themeRefreshListener.refresh()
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

    /** 当前后台启动所期望的应用，仅用于匹配归属，不原样输出。 */
    private var expectedAppPackage: String? = null

    /** 应用队列内对显示归属去重输出的诊断器。 */
    private val taskReporter = DashboardTaskReporter(log)

    /** 合并高频失焦事件，后台归属诊断不为每次焦点变化读取任务列表。 */
    private val taskProbeGate = DashboardTaskProbeGate(SystemClock::elapsedRealtime)

    /** 只有已经实际启动过的同屏应用，查询 unknown 时才可保守复用。 */
    private val appReuse = DashboardAppReuse()

    /** 每个会话只记录一次同类输入异常，避免触摸失败按帧刷日志。 */
    private val reportedInputFailures = ConcurrentHashMap.newKeySet<String>()

    /** 当前页面拥有的输入区域，旧页面迟到清理不得覆盖新页面。 */
    private val inputOwnership = DashboardPageOwnership<Rect>()

    /** 当前页面允许直接发送地图触控的内容边界；原子发布且不等待显示锁。 */
    private val appInputBounds: Rect? get() = inputOwnership.value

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
                    input
                        ?: checkNotNull(CarInputClient.awaitReady(context, INPUT_READY_TIMEOUT_MS)) { "Shizuku input service unavailable" }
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
     * 由新页面接管输入区域，旧页面之后只能清理自己的状态。
     * @param owner 当前 Activity 的独立身份。
     * @return 无返回值。
     */
    fun claimInputOwner(owner: Any) {
        if (closed.get()) return
        inputOwnership.claim(owner)
        if (closed.get()) inputOwnership.release(owner)
    }

    /**
     * 无锁核对页面输入归属。
     * @param owner Activity 的独立身份。
     * @return 页面是否仍属于未关闭的投影。
     */
    fun ownsInputOwner(owner: Any): Boolean = !closed.get() && inputOwnership.owns(owner)

    /**
     * 仅释放调用页面仍拥有的输入区域。
     * @param owner 准备退出的 Activity 身份。
     * @return 无返回值。
     */
    fun releaseInputOwner(owner: Any) {
        inputOwnership.release(owner)
    }

    /**
     * 无锁发布当前页面地图可触控区域，保存独立坐标快照。
     * @param owner 发出更新的页面身份。
     * @param bounds 编码屏中的有效矩形；为空时暂停地图输入。
     * @return 无返回值；非法矩形显式拒绝。
     */
    fun setAppInputBounds(
        owner: Any,
        bounds: Rect?,
    ) {
        require(bounds == null || !bounds.isEmpty) { "Dashboard application input bounds must not be empty" }
        if (!closed.get()) inputOwnership.update(owner, bounds?.let(::Rect))
    }

    /** 在让屏时仅分离编码器，保留自绘与地图任务；无入参，返回分离是否成功。 */
    fun detachEncoder(): Boolean =
        synchronized(displayLock) {
            val controller = input ?: return@synchronized false
            if (closed.get() || carDisplay <= 0) return@synchronized false
            pointerTarget?.let {
                runCatching { controller.pointerUp(it.id, pointerX, pointerY) }
                    .onFailure { reportInputFailure(INPUT_RELEASE, it) }
                pointerTarget = null
            }
            runCatching { controller.setDisplaySurface(carDisplay, null) }
                .onFailure { reportInputFailure(ENCODER_DETACH, it) }
                .getOrDefault(false)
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
            val written =
                runCatching { sendTouch(controller, target.id, pointerX, pointerY, down, current != null) }
                    .onFailure { reportInputFailure(INPUT_TOUCH, it) }
                    .getOrDefault(false)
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
            }.onFailure { reportInputFailure(INPUT_KEY, it) }.getOrDefault(false)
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
        val operation =
            DashboardAppOperation({ !closed.get() && canLaunch() }) { success ->
                if (!success && !closed.get() && canLaunch()) log("DASHBOARD: 应用打开失败 ${component.packageName}")
                completed(success)
            }
        if (!enqueue {
                if (!operation.proceed()) return@enqueue
                expectedAppPackage = component.packageName
                val previousDisplay = appDisplay?.id
                val display =
                    runCatching { ensureAppDisplay(texture, width, height) }
                        .onFailure { log("DASHBOARD: 应用显示准备失败 error=${it.javaClass.simpleName}") }
                        .getOrNull()
                if (display == null) return@enqueue operation.complete(false)
                if (!operation.proceed()) return@enqueue
                if (reuseVisibleApp && previousDisplay == display.id) {
                    val visible = hasVisibleApp(display, component.packageName)
                    if (appReuse.canReuse(display.id, component.packageName, visible)) return@enqueue operation.complete(true)
                }
                stopConflictingPackages(stopPackages, component.packageName, operation)
                if (!operation.proceed()) return@enqueue
                if (!runCatching { launchApp(component, display.id) }
                        .onFailure { log("DASHBOARD: 应用启动调用失败 error=${it.javaClass.simpleName}") }
                        .getOrDefault(false)
                ) {
                    return@enqueue operation.complete(false)
                }
                appReuse.started(display.id, component.packageName)
                if (verifyMap) {
                    checkAfterMapLaunch(display, component.packageName, operation)
                } else {
                    operation.complete(true)
                }
            }
        ) {
            operation.complete(false)
        }
    }

    /**
     * 停止用户选定地图以外的已安装地图。
     * @param packages 已安装的候选包名。
     * @param keepPackage 本次需要保留的目标包。
     * @param operation 仍然有效的当前启动操作。
     * @return 无返回值。
     */
    private fun stopConflictingPackages(
        packages: List<String>,
        keepPackage: String,
        operation: DashboardAppOperation,
    ) {
        for (pkg in packages.distinct()) {
            if (!operation.proceed()) return
            if (pkg == keepPackage) continue
            val command = requireNotNull(dashboardForceStopCommand(pkg)) { "Invalid dashboard map package" }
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
     * @param operation 当前请求有效性及最终结果交付。
     * @param remaining 尚可执行的观察次数。
     * @return 无返回值。
     */
    private fun checkAfterMapLaunch(
        display: DashboardDisplayState,
        packageName: String,
        operation: DashboardAppOperation,
        remaining: Int = MAP_CHECK_ATTEMPTS,
    ) {
        try {
            worker.schedule({
                if (!operation.proceed()) return@schedule
                if (appDisplay?.id != display.id) {
                    operation.complete(false)
                } else if (hasVisibleApp(display, packageName) != false) {
                    operation.complete(true)
                } else if (remaining > 1) {
                    checkAfterMapLaunch(display, packageName, operation, remaining - 1)
                } else {
                    appReuse.forget(display.id, packageName)
                    operation.complete(false)
                }
            }, MAP_CHECK_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            operation.complete(false)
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
    fun resizeAppSurface(
        texture: SurfaceTexture,
        width: Int,
        height: Int,
    ) {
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
     * @param canAct 本次返回是否仍然有效的线程安全检查。
     * @param onEmpty 地图退出后通知页面恢复首页。
     * @return 无返回值。
     */
    fun appBack(
        canAct: () -> Boolean = { true },
        onEmpty: () -> Unit,
    ) {
        enqueue {
            if (closed.get() || !canAct()) return@enqueue
            if (backProbe?.canAct?.invoke() == true) return@enqueue
            val display = appDisplay ?: return@enqueue onEmpty()
            if (hasVisibleApp(display, reason = DashboardTaskProbeReason.BACK_CHECK) == false) {
                appReuse.forget(display.id)
                return@enqueue returnToDashboardHome(onEmpty)
            }
            if (!canAct() || closed.get()) return@enqueue
            val probe = DashboardBackProbe(display, onEmpty, canAct)
            backProbe = probe
            runCatching { input?.keyEvent(display.id, KeyEvent.KEYCODE_BACK) }
                .onFailure { log("DASHBOARD: 地图返回注入失败 error=${it.javaClass.simpleName}") }
            scheduleBackProbe(probe)
        }
    }

    /**
     * 安排指定返回观察，旧定时任务不能消费新操作。
     * @param probe 该定时器拥有的返回观察身份。
     * @return 无返回值。
     */
    private fun scheduleBackProbe(probe: DashboardBackProbe) {
        try {
            worker.schedule({ checkAfterAppBack(probe) }, BACK_CHECK_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            if (backProbe === probe) backProbe = null
        }
    }

    /**
     * 处理一次仍属于当前操作的返回观察。
     * @param probe 本定时器拥有的观察身份。
     * @return 无返回值。
     */
    private fun checkAfterAppBack(probe: DashboardBackProbe) {
        if (backProbe !== probe) return
        backProbe = null
        if (closed.get() || !probe.canAct() || appDisplay?.id != probe.display.id) return
        if (hasVisibleApp(probe.display, reason = DashboardTaskProbeReason.BACK_CHECK) == false) {
            appReuse.forget(probe.display.id)
            returnToDashboardHome(probe.onEmpty)
        } else if (probe.remaining > 1) {
            val next = probe.copy(remaining = probe.remaining - 1)
            backProbe = next
            scheduleBackProbe(next)
        }
    }

    /**
     * 查询目标应用屏的可见任务，不输出完整 Shell 快照。
     * @param display 应用屏快照。
     * @param packageName 需要核对的包名；为空表示任意可见任务。
     * @param reason 本次查询的固定触发原因。
     * @return 是否可见；系统输出不可解析时为 null。
     */
    private fun hasVisibleApp(
        display: DashboardDisplayState,
        packageName: String? = null,
        reason: String = DashboardTaskProbeReason.MAP_CHECK,
    ): Boolean? {
        val snapshot = readTaskSnapshot(display, reason, packageName ?: expectedAppPackage)
        return snapshot?.let { hasVisibleDashboardTask(it, display.id, packageName) }
    }

    /**
     * 从页面生命周期提交归属观察，UI 线程不执行 Shell 或等待显示锁。
     * @param reason 已声明的固定触发原因。
     * @return 无返回值。
     */
    fun inspectTasks(reason: String) {
        if (closed.get() || !taskProbeGate.request(reason)) return
        if (!enqueue {
                try {
                    if (!closed.get()) readTaskSnapshot(appDisplay, reason, expectedAppPackage)
                } finally {
                    taskProbeGate.complete(reason)
                }
            }
        ) {
            taskProbeGate.complete(reason)
        }
    }

    /**
     * 在后台读取任务并只记录归属布尔值，不保存或输出原文。
     * @param display 当前应用屏快照，没有创建时为空。
     * @param reason 固定触发原因。
     * @param packageName 当前预期应用包名，仅用于匹配。
     * @return Shell 成功时的局部快照文本，失败为 null。
     */
    private fun readTaskSnapshot(
        display: DashboardDisplayState?,
        reason: String,
        packageName: String?,
    ): String? {
        val dashboardId = carDisplay
        if (closed.get() || dashboardId <= 0) return null
        val result = Shell.exec("cmd activity stack list", timeoutMs = TASK_SNAPSHOT_TIMEOUT_MS)
        val snapshot = result.takeIf { it.ok }?.output
        if (!closed.get()) {
            taskReporter.report(DashboardTaskSample(reason, dashboardId, display?.id, snapshot, context.packageName, packageName))
        }
        return snapshot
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
    ): Boolean = startActivity(dashboardActivityCommand(component.flattenToString(), displayId))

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
        val accepted = result.ok && result.output.lineSequence().none { it.trimStart().startsWith("Error", ignoreCase = true) }
        if (!accepted) log("DASHBOARD: Activity 启动被拒 exit=${result.exitCode}")
        return accepted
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
        themeRefreshListener.close()
        synchronized(displayLock) {
            inputOwnership.clear()
            runCatching { appDisplayLease.close() }.onFailure {
                log("DASHBOARD: 应用屏释放失败 error=${it.javaClass.simpleName}")
            }
            if (carDisplay > 0) {
                runCatching { input?.releaseDisplay(carDisplay) }
                    .onFailure { reportInputFailure(DISPLAY_RELEASE, it) }
            }
            carDisplay = -1
            input = null
            pointerTarget = null
        }
        worker.shutdown()
    }

    /**
     * 每轮仅记录一次同类输入或显示异常，不输出异常消息中的任意设备内容。
     * @param operation 固定操作名。
     * @param error 底层失败，仅记录异常类名。
     * @return 无返回值。
     */
    private fun reportInputFailure(
        operation: String,
        error: Throwable,
    ) {
        val failure = "$operation:${error.javaClass.simpleName}"
        if (reportedInputFailures.add(failure)) log("DASHBOARD: 操作失败 operation=$operation error=${error.javaClass.simpleName}")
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
        /** 让屏时结束按下手势的固定诊断操作。 */
        const val INPUT_RELEASE = "pointer_release"

        /** 让屏时解绑编码输出的固定诊断操作。 */
        const val ENCODER_DETACH = "encoder_detach"

        /** 车机触摸注入的固定诊断操作。 */
        const val INPUT_TOUCH = "touch"

        /** 车机按键注入的固定诊断操作。 */
        const val INPUT_KEY = "key"

        /** 最终释放编码显示屏的固定诊断操作。 */
        const val DISPLAY_RELEASE = "display_release"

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

        /** 传给 Shell 的任务等待参数，单位毫秒；共用 Shell 的 stdout 读取不受此总时限保证。 */
        const val TASK_SNAPSHOT_TIMEOUT_MS = 800L

        /** 沿用既有地图车载入口的 screenMode 参数值，不推断其私有语义。 */
        const val CAR_MAP_SCREEN_MODE = 1
    }
}
