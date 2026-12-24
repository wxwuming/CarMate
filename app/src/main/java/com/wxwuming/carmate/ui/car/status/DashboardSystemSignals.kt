/** 在后台限频读取系统状态栏的当前移动信号快照，不将原始系统输出写入诊断。 */
package com.wxwuming.carmate.ui.car.status

import android.content.Context
import android.os.SystemClock
import com.wxwuming.carmate.shizuku.Shell
import com.wxwuming.carmate.shizuku.ShizukuGate
import com.wxwuming.carmate.util.Bg
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 可选的 SystemUI 显示来源，所有缓存读写均在主线程完成。
 * @constructor 创建未读取的显示快照。
 * @param context 用于 Shizuku 能力检查及主线程执行器的应用上下文。
 * @param onChanged 有效快照变化或失效时通知页面。
 * @param onDiagnostic 接收固定字段的能力状态，不接收原始文本。
 */
internal class DashboardSystemSignals(
    /** 权限检查与主线程调度上下文。 */
    private val context: Context,
    /** 发布一次新的状态快照。 */
    private val onChanged: () -> Unit,
    /** 向既有诊断入口报告格式可用性。 */
    private val onDiagnostic: (String) -> Unit,
) {
    /** 防止轮询产生并发 shell 读取。 */
    private val pending = AtomicBoolean(false)

    /** 当前页面代次，停止后旧任务不得更新新页面。 */
    private var epoch = 0L

    /** 上次发起读取的单调时间，单位毫秒。 */
    private var requestedAt: Long? = null

    /** 本次快照的读取完成时间，单位毫秒。 */
    private var capturedAt = 0L

    /** 只缓存当前订阅的数值映射。 */
    private var levels = emptyMap<Int, Int>()

    /** 上次能力状态摘要，避免每轮重复记录。 */
    private var lastDiagnostic: String? = null

    /** 当前请求对应的活动订阅集合；SIM 变化使旧任务失效。 */
    private var activeSubscriptions = emptySet<Int>()

    /**
     * 返回仍属于当前快照的格数。
     * @param subscription 当前活动订阅 ID，只用于内存匹配。
     * @return 最近成功读取的格数，否则为 null。
     */
    fun level(subscription: Int): Int? =
        levels[subscription]?.takeIf { SystemClock.elapsedRealtime() - capturedAt in 0..SNAPSHOT_TTL_MILLIS }

    /** 停止并撤销旧页面的读取结果，无入参、无返回值。 */
    fun clear() {
        epoch++
        levels = emptyMap()
        requestedAt = null
        lastDiagnostic = null
        activeSubscriptions = emptySet()
    }

    /**
     * 为活动卡发起后台读取，不阻塞页面刷新。
     * @param subscriptions 当前活动订阅集合，不进入日志。
     * @return 无返回值；未知 ROM 或权限不可用时保留公开电话 API 回退。
     */
    fun refresh(subscriptions: Set<Int>) {
        if (activeSubscriptions != subscriptions) {
            clear()
            activeSubscriptions = subscriptions.toSet()
        }
        if (subscriptions.isEmpty() || ShizukuGate.state(context) != ShizukuGate.State.READY) return
        val now = SystemClock.elapsedRealtime()
        if (requestedAt?.let { now - it in 0 until REFRESH_MILLIS } == true || !pending.compareAndSet(false, true)) return
        requestedAt = now
        val operationEpoch = epoch
        Bg.run("dashboard-system-signal") {
            var parsed = emptyMap<Int, Int>()
            var failure: String? = null
            try {
                // dumpsys 自身限定等待；Shell 的输出读取必须由该系统期限约束。
                val result = Shell.exec(SNAPSHOT_COMMAND, SHELL_TIMEOUT_MILLIS)
                if (result.ok) parsed = DashboardSystemSignalParser.parse(result.output, subscriptions) else failure = "unavailable"
            } catch (error: RuntimeException) {
                failure = error.javaClass.simpleName
            } finally {
                val snapshot = parsed
                val reason = failure
                context.mainExecutor.execute {
                    pending.set(false)
                    if (epoch == operationEpoch) {
                        levels = snapshot
                        capturedAt = SystemClock.elapsedRealtime()
                        val diagnostic = "systemUi available=${snapshot.isNotEmpty()} reason=${reason ?: "format"}"
                        if (diagnostic != lastDiagnostic) {
                            lastDiagnostic = diagnostic
                            onDiagnostic(diagnostic)
                        }
                        onChanged()
                    }
                }
            }
        }
    }

    companion object {
        /** 状态栏快照最短读取间隔，单位毫秒。 */
        private const val REFRESH_MILLIS = 10_000L

        /** 本地状态栏快照有效期，单位毫秒，不代表调制解调器测量年龄。 */
        private const val SNAPSHOT_TTL_MILLIS = 15_000L

        /** shell 调用的等待上限，单位毫秒。 */
        private const val SHELL_TIMEOUT_MILLIS = 3_000L

        /** 仅查询 NetworkController；dumpsys 内部限制为2秒，不输出原始内容。 */
        private const val SNAPSHOT_COMMAND = "dumpsys -t 2 activity service com.android.systemui/.SystemUIService NetworkController"
    }
}
