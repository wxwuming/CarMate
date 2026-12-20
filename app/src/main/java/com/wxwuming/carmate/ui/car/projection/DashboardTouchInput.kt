/** 将完整触点帧固定路由到手势起点的投影屏，隔离页面更新与同步系统输入。 */
package com.wxwuming.carmate.ui.car.projection

import com.wxwuming.carmate.input.TouchGesture
import com.wxwuming.carmate.input.TouchReports
import com.wxwuming.carmate.shizuku.ICarInput
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTouchCancelReason
import com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTouchReporter
import java.util.concurrent.atomic.AtomicLong

/**
 * 自绘页面的多指输入所有者，沿用投影显示锁串行处理Binder输入。
 * @constructor 保存显示资源和异步取消端口。
 * @param displayLock 投影现有的显示资源锁，UI发布入口不得等待该锁。
 * @param controllerProvider 当前投影绑定的输入服务，无资源时返回null。
 * @param targetProvider 按首次按下坐标选择目标屏及独立坐标快照。
 * @param enqueue 提交后台取消任务，返回是否入队。
 * @param log 固定错误诊断输出器。
 */
internal class DashboardTouchInput(
    /** 与显示释放共用的资源锁。 */
    private val displayLock: Any,
    /** 当前有效的投影服务。 */
    private val controllerProvider: () -> ICarInput?,
    /** 按手势起点取得目标坐标快照。 */
    private val targetProvider: (Int, Int) -> DashboardTouchTarget,
    /** 主线程只提交取消，不同步等待Binder输入。 */
    private val enqueue: (() -> Unit) -> Boolean,
    /** 固定诊断出口，不记录触点坐标或用户内容。 */
    private val log: (String) -> Unit,
) {
    /** 页面输入区域的代次，UI只原子发布失效。 */
    private val epoch = AtomicLong(0L)

    /** 当前手势的区域代次。 */
    private var gestureEpoch = 0L

    /** 本手势固定使用的显示屏及坐标区域。 */
    private var target: DashboardTouchTarget? = null

    /** 本手势固定使用的服务实例，重绑后不继续MOVE旧手势。 */
    private var controller: ICarInput? = null

    /** 已进入目标区域的触点ID，移动出区域时仍继续同一手势。 */
    private var admitted = emptySet<Int>()

    /** 被页面切换取消后，等待全部真实抬指再接受新手势。 */
    private var waitForRelease = false

    /** 只记录触点峰值、路由变化与取消结果，不按MOVE逐帧输出。 */
    private val diagnostics = DashboardTouchReporter(log)

    /**
     * 将当前整帧映射到首次按下时固定的显示屏。
     * @param contacts 编码车屏中的全部触点及按下状态。
     * @return 本帧是否成功注入。
     */
    fun send(contacts: List<TouchReports.Contact>): Boolean =
        synchronized(displayLock) {
            val valid =
                contacts.map { it.slot }.distinct().size == contacts.size &&
                    contacts.all { it.slot in 0 until TouchGesture.MAX_POINTERS }
            if (!valid) {
                cancelLocked(DashboardTouchCancelReason.INVALID_REPORT)
                waitForRelease = contacts.any { it.down }
                throw IllegalArgumentException("Invalid dashboard touch slots")
            }
            val pressed = contacts.filter { it.down }
            diagnostics.observed(pressed.size)
            val inputEpoch = epoch.get()
            val currentService = controllerProvider()
            if (target != null && (gestureEpoch != epoch.get() || controller !== currentService)) {
                cancelLocked(DashboardTouchCancelReason.STALE_CONTEXT)
                waitForRelease = true
            }
            if (waitForRelease) {
                if (pressed.isEmpty()) waitForRelease = false
                return@synchronized false
            }
            val service = currentService ?: return@synchronized false
            val first = pressed.firstOrNull()
            val destination = target ?: first?.let { targetProvider(it.xPixels, it.yPixels) } ?: return@synchronized false
            val accepted = pressed.filter { it.slot in admitted || destination.bounds.contains(it.xPixels, it.yPixels) }
            val ids = accepted.map { it.slot }.toIntArray()
            val xs =
                accepted
                    .map {
                        val relativeX = it.xPixels - destination.bounds.left
                        (relativeX * destination.width / destination.bounds.width()).coerceIn(0, destination.width - 1)
                    }.toIntArray()
            val ys =
                accepted
                    .map {
                        val relativeY = it.yPixels - destination.bounds.top
                        (relativeY * destination.height / destination.bounds.height()).coerceIn(0, destination.height - 1)
                    }.toIntArray()
            controller = service
            target = destination
            gestureEpoch = inputEpoch
            if (epoch.get() != inputEpoch) {
                cancelLocked(DashboardTouchCancelReason.STALE_CONTEXT)
                waitForRelease = pressed.isNotEmpty()
                return@synchronized false
            }
            val written =
                runCatching { service.touchFrame(destination.id, ids, xs, ys) }
                    .onFailure { log("DASHBOARD: 多指输入失败 error=${it.javaClass.simpleName}") }
                    .getOrDefault(false)
            diagnostics.routed(destination.id, accepted.size, written)
            if (written) {
                admitted = ids.toSet()
                if (accepted.isEmpty()) {
                    clearLocked()
                    waitForRelease = pressed.isNotEmpty()
                }
            } else {
                log("DASHBOARD: 多指输入未被系统接受，取消本次手势")
                cancelLocked(DashboardTouchCancelReason.REJECTED)
                waitForRelease = pressed.isNotEmpty()
            }
            written
        }

    /** 页面或区域变化时无锁发布失效并安排取消，无入参、无返回值。 */
    fun invalidate() {
        val invalidated = epoch.incrementAndGet()
        enqueue {
            synchronized(displayLock) {
                if (target != null && gestureEpoch < invalidated) {
                    cancelLocked(DashboardTouchCancelReason.REGION_CHANGED)
                    waitForRelease = true
                }
            }
        }
    }

    /** 显示释放或让屏时同步取消，无入参、无返回值；调用者已在后台持有显示锁。 */
    fun cancel() {
        synchronized(displayLock) {
            val hadGesture = target != null
            cancelLocked(DashboardTouchCancelReason.EXPLICIT_RELEASE)
            waitForRelease = waitForRelease || hadGesture
        }
    }

    /** 取消固定服务的当前手势；@param reason 固定取消原因；@return 无返回值，持有显示锁调用。 */
    private fun cancelLocked(reason: String) {
        target?.let { previous ->
            val cancelled =
                runCatching { controller?.cancelTouchFrame(previous.id) == true }
                    .onFailure { log("DASHBOARD: 取消多指输入失败 error=${it.javaClass.simpleName}") }
                    .getOrDefault(false)
            if (!cancelled) log("DASHBOARD: 系统未确认多指手势已取消")
            diagnostics.cancelled(reason, previous.id, cancelled)
        }
        clearLocked()
    }

    /** 清除已结束手势的归属和触点集合，无入参、无返回值；持有显示锁调用。 */
    private fun clearLocked() {
        target = null
        controller = null
        admitted = emptySet()
    }
}
