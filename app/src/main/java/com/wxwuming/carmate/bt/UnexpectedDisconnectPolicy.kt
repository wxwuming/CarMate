package com.wxwuming.carmate.bt

import com.wxwuming.carmate.diagnostics.DiagnosticCode

/**
 * 异常断连后的轻量重连策略（纯状态机，可单测）。
 *
 * 区分「用户主动停止 / 下车蓝牙断开 / 被新尝试替代」与「会话运行中的异常断连」；
 * 在时间窗口 [windowMs] 内最多允许 [maxAttempts] 次自动重连，避免死循环耗电或刷屏。
 */
internal class UnexpectedDisconnectPolicy(
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val baseDelayMs: Long = DEFAULT_BASE_DELAY_MS,
) {
    data class Decision(
        val showReconnectAction: Boolean,
        val autoReconnectDelayMs: Long?,
        val attemptNumber: Int,
        val maxAttempts: Int,
    )

    private var attempts = 0
    private var windowStartedAtMs = 0L

    /** 建链成功或用户主动发起/停止时重置计数。 */
    @Synchronized
    fun reset() {
        attempts = 0
        windowStartedAtMs = 0L
    }

    /**
     * 评估一次已建立会话结束后的处理动作。
     * @param code 结束原因；null 视为未知异常断连。
     * @param wasConnected 结束前是否已进入连接/运行态（未连通前的失败不自动重试）。
     * @param autoEnabled 用户是否开启「异常断连有限次自动重连」。
     * @param manualStopCoolingDown 是否处于用户手动停止冷却期。
     * @param nowMs 单调时间戳（毫秒）。
     */
    @Synchronized
    fun onDisconnected(
        code: DiagnosticCode?,
        wasConnected: Boolean,
        autoEnabled: Boolean,
        manualStopCoolingDown: Boolean,
        nowMs: Long,
    ): Decision {
        if (!wasConnected || !isUnexpected(code) || manualStopCoolingDown) {
            if (code == DiagnosticCode.USER_STOP || code == DiagnosticCode.BT_LINK_CLOSED) {
                reset()
            }
            return Decision(showReconnectAction = false, autoReconnectDelayMs = null, attemptNumber = 0, maxAttempts = maxAttempts)
        }
        if (windowStartedAtMs == 0L || nowMs - windowStartedAtMs > windowMs) {
            windowStartedAtMs = nowMs
            attempts = 0
        }
        if (!autoEnabled || attempts >= maxAttempts) {
            return Decision(showReconnectAction = true, autoReconnectDelayMs = null, attemptNumber = attempts, maxAttempts = maxAttempts)
        }
        attempts++
        val delay = baseDelayMs * attempts
        return Decision(showReconnectAction = true, autoReconnectDelayMs = delay, attemptNumber = attempts, maxAttempts = maxAttempts)
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val DEFAULT_WINDOW_MS = 60_000L
        const val DEFAULT_BASE_DELAY_MS = 3_000L

        fun isUnexpected(code: DiagnosticCode?): Boolean =
            when (code) {
                DiagnosticCode.USER_STOP,
                DiagnosticCode.SUPERSEDED,
                DiagnosticCode.BT_LINK_CLOSED,
                DiagnosticCode.BT_PERMISSION,
                DiagnosticCode.BT_DISABLED,
                DiagnosticCode.LOCATION_REQUIRED,
                DiagnosticCode.WIFI_PERMISSION,
                -> false
                else -> true
            }
    }
}
