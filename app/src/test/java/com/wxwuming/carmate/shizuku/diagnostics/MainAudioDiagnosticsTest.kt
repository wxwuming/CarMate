/** 验证独立进程音量事实可区分清理、失败与进程重建，并限制历史大小。 */
package com.wxwuming.carmate.shizuku.diagnostics

import com.wxwuming.carmate.diagnostics.DiagnosticRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 不访问系统音量或媒体内容的纯JVM诊断回归。 */
class MainAudioDiagnosticsTest {
    /** owner死亡收尾保留音量前后值及确认结果，可在应用重开后读取；无入参、无返回值。 */
    @Test
    fun ownerDeathKeepsTheActualRestoreOutcome() {
        var now = START_MILLIS
        val diagnostics = MainAudioDiagnostics { now }
        diagnostics.opening()
        diagnostics.started(ORIGINAL_VOLUME, MUTED_VOLUME)
        now += EVENT_INTERVAL_MILLIS
        diagnostics.ended(MainAudioCloseReason.OWNER_DIED, true, ORIGINAL_VOLUME)
        now += EVENT_INTERVAL_MILLIS
        val summary = diagnostics.snapshot()
        assertTrue(summary.contains("scope=current_shell_process active=false attempts=1 starts=1 ends=1"))
        assertTrue(summary.contains("reason=owner_died restoreOk=true volumeAfter=82"))
        assertTrue(summary.contains("volumeBefore=82 volumeAfter=0"))
        assertTrue(summary.contains("lastEventAgeMs=100"))
        assertEquals(summary, DiagnosticRedactor().redact(summary))
    }

    /** 恢复失败与未知读数明确保留，不能被描述成成功；无入参、无返回值。 */
    @Test
    fun failedRestoreAndUnreadableVolumeRemainExplicit() {
        val diagnostics = MainAudioDiagnostics { START_MILLIS }
        diagnostics.opening()
        diagnostics.started(null, null)
        diagnostics.ended(MainAudioCloseReason.PIPE_ENDED, false, null)
        val summary = diagnostics.snapshot()
        assertTrue(summary.contains("restoreFailures=1"))
        assertTrue(summary.contains("reason=pipe_ended restoreOk=false volumeAfter=unknown"))
    }

    /** 历史记录有界，新独立进程不会假冒此前清理结果；无入参、无返回值。 */
    @Test
    fun historyIsBoundedAndANewProcessStartsUnknown() {
        val diagnostics = MainAudioDiagnostics { START_MILLIS }
        repeat(MainAudioDiagnostics.HISTORY_LIMIT) {
            diagnostics.opening()
            diagnostics.started(ORIGINAL_VOLUME, MUTED_VOLUME)
            diagnostics.ended(MainAudioCloseReason.EXPLICIT, true, ORIGINAL_VOLUME)
        }
        assertEquals(MainAudioDiagnostics.HISTORY_LIMIT, Regex("uptimeMs=").findAll(diagnostics.snapshot()).count())
        val restarted = MainAudioDiagnostics { START_MILLIS }.snapshot()
        assertTrue(restarted.contains("attempts=0 starts=0 ends=0"))
        assertTrue(restarted.contains("lastEventAgeMs=unknown events=[]"))
        assertFalse(restarted.contains("restoreOk=true"))
    }

    /** 未知原因不得写入，避免服务返回任意用户文本；无入参、无返回值。 */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnrecognisedReason() {
        MainAudioDiagnostics { START_MILLIS }.ended("untrusted input", true, ORIGINAL_VOLUME)
    }

    companion object {
        /** 模拟uptime起点，单位毫秒。 */
        private const val START_MILLIS = 1_000L

        /** 模拟事件间隔，单位毫秒。 */
        private const val EVENT_INTERVAL_MILLIS = 100L

        /** 日志故障对应的原音量索引，无单位。 */
        private const val ORIGINAL_VOLUME = 82

        /** 静音后的音量索引，无单位。 */
        private const val MUTED_VOLUME = 0
    }
}
