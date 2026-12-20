/** 验证静默实验的单次预算、输入竞态与默认关闭边界。 */
package com.wxwuming.carmate.transport

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 单条 RFCOMM 的静默门控回归。 */
class SilentResponderProbeTest {
    /** 完全静默时只领取一次，未到期不得领取；无入参、无返回值。 */
    @Test
    fun silentLinkCanProbeOnlyOnceAfterDeadline() {
        val probe = SilentResponderProbe(true, START_MILLIS)
        assertFalse(probe.claim(DEADLINE_MILLIS - 1, true, false))
        assertTrue(probe.claim(DEADLINE_MILLIS, true, false))
        assertFalse(probe.claim(DEADLINE_MILLIS + SilentResponderProbe.SILENCE_MILLIS, true, false))
    }

    /** 任意原始输入，包括半个 marker，都会取消资格；无入参、无返回值。 */
    @Test
    fun partialOrInvalidInputCancelsProbeBeforeParsing() {
        val probe = SilentResponderProbe(true, START_MILLIS)
        probe.onPeerBytes()
        assertFalse(probe.claim(DEADLINE_MILLIS, true, false))
    }

    /** 默认关闭、已关闭或不在协商均不得发包；无入参、无返回值。 */
    @Test
    fun disabledClosedAndReadyLinksRemainUntouched() {
        assertFalse(SilentResponderProbe(false, START_MILLIS).claim(DEADLINE_MILLIS, true, false))
        assertFalse(SilentResponderProbe(true, START_MILLIS).claim(DEADLINE_MILLIS, true, true))
        assertFalse(SilentResponderProbe(true, START_MILLIS).claim(DEADLINE_MILLIS, false, false))
    }

    companion object {
        /** 模拟观察开始，单位毫秒。 */
        private const val START_MILLIS = 100L

        /** 模拟静默期限，单位毫秒。 */
        private const val DEADLINE_MILLIS = START_MILLIS + SilentResponderProbe.SILENCE_MILLIS
    }
}
