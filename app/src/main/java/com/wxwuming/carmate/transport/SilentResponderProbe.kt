/** 对完全没有入向字节的蓝牙响应方实行一次性探测门控，不解析或更改协议内容。 */
package com.wxwuming.carmate.transport

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 单条已连接 RFCOMM 的静默观察器；其他传输与 marker-first 路径不得启用。
 * @constructor 创建单次观察窗口。
 * @param enabled 本条蓝牙链路是否明确启用实验。
 * @param startedAtMillis 开始观察的单调时间，单位毫秒。
 */
internal class SilentResponderProbe(
    /** 本条链路的实验授权，不受后续设置改变影响。 */
    private val enabled: Boolean,
    /** 观察开始的单调时间，单位毫秒。 */
    private val startedAtMillis: Long,
) {
    /** 原始读取已收到任意字节，包含不完整或无效协议数据。 */
    private val received = AtomicBoolean(false)

    /** 本条链路已经消费一次探测资格。 */
    private var consumed = false

    /** 记录原始输入，无入参、无返回值；必须早于解析与测试栅栏。 */
    fun onPeerBytes() {
        received.set(true)
    }

    /**
     * 在引擎锁内领取一次探测资格。
     * @param nowMillis 当前单调时间，单位毫秒。
     * @param negotiating 引擎是否仍处于协商状态。
     * @param closed 本条链路是否已关闭。
     * @return 仅窗口到期且完全静默的活动协商返回 true。
     */
    fun claim(
        nowMillis: Long,
        negotiating: Boolean,
        closed: Boolean,
    ): Boolean {
        if (!enabled || consumed || received.get() || closed || !negotiating) return false
        if (nowMillis - startedAtMillis < SILENCE_MILLIS) return false
        consumed = true
        return true
    }

    companion object {
        /** 给正常远端主动开场的静默宽限，单位毫秒；到期最多探测一次。 */
        const val SILENCE_MILLIS = 1_500L
    }
}
