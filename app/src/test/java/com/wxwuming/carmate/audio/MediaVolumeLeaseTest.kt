/** 验证应用被清理、静音恢复失败、用户调音量和原本静音的租约行为。 */
package com.wxwuming.carmate.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 与Android无关的音量资源回归，不读取真实设备音量。 */
class MediaVolumeLeaseTest {
    /** 独立租约在应用退出后仍能恢复82，且重复恢复幂等；无入参、无返回值。 */
    @Test
    fun independentOwnerRestoresAfterCallerDisappears() {
        val system = VolumeFixture()
        val shell = system.lease()
        assertTrue(shell.mute())
        assertEquals(ORIGINAL_VOLUME, system.saved)
        assertEquals(MediaVolumeLease.MUTED_VOLUME, system.volume)
        assertTrue(shell.restore())
        assertEquals(ORIGINAL_VOLUME, system.volume)
        assertNull(system.saved)
        system.volume = USER_VOLUME
        assertTrue(shell.restore())
        assertEquals(USER_VOLUME, system.volume)
    }

    /** 新进程能恢复旧版本留下的持久值，不必重新进入连接；无入参、无返回值。 */
    @Test
    fun newProcessRecoversPersistedVolumeWithoutStartingCapture() {
        val system = VolumeFixture()
        assertTrue(system.lease().mute())
        assertTrue(system.lease().restore())
        assertEquals(ORIGINAL_VOLUME, system.volume)
        assertNull(system.saved)
    }

    /** 用户在会话中改成非零时，停止不覆盖其新选择；无入参、无返回值。 */
    @Test
    fun userVolumeChoiceSurvivesTeardown() {
        val system = VolumeFixture()
        val lease = system.lease()
        assertTrue(lease.mute())
        system.volume = USER_VOLUME
        assertTrue(lease.restore())
        assertEquals(USER_VOLUME, system.volume)
        assertNull(system.saved)
    }

    /** 保存失败禁止静音，避免先改变系统后丢失原值；无入参、无返回值。 */
    @Test
    fun failedPersistencePreventsMuting() {
        val system = VolumeFixture()
        system.saveAllowed = false
        assertFalse(system.lease().mute())
        assertEquals(ORIGINAL_VOLUME, system.volume)
        assertNull(system.saved)
        assertTrue(system.lines.any { it.contains("失败") })
    }

    /** 回读不符时不清恢复标记，后续允许重试；无入参、无返回值。 */
    @Test
    fun failedRestoreReadbackKeepsRecoveryForRetry() {
        val system = VolumeFixture()
        val lease = system.lease()
        assertTrue(lease.mute())
        system.restoreAllowed = false
        assertFalse(lease.restore())
        assertEquals(ORIGINAL_VOLUME, system.saved)
        system.restoreAllowed = true
        assertTrue(lease.restore())
        assertEquals(ORIGINAL_VOLUME, system.volume)
        assertNull(system.saved)
    }

    /** 原本静音是合法状态，停止不擅自开声；无入参、无返回值。 */
    @Test
    fun originallyMutedPhoneStaysMuted() {
        val system = VolumeFixture()
        system.volume = MediaVolumeLease.MUTED_VOLUME
        val lease = system.lease()
        assertTrue(lease.mute())
        assertEquals(MediaVolumeLease.MUTED_VOLUME, system.saved)
        assertTrue(lease.restore())
        assertEquals(MediaVolumeLease.MUTED_VOLUME, system.volume)
    }

    /** 同租约重复准备不能把静音后的0覆盖为原值；无入参、无返回值。 */
    @Test
    fun duplicatePreparationDoesNotOverwriteOriginalVolume() {
        val system = VolumeFixture()
        val lease = system.lease()
        assertTrue(lease.mute())
        assertTrue(lease.prepare())
        assertEquals(ORIGINAL_VOLUME, system.saved)
        assertTrue(lease.restore())
        assertEquals(ORIGINAL_VOLUME, system.volume)
    }

    /**
     * 模拟系统音量和可跨租约保留的同步恢复存储。
     * @constructor 使用日志故障对应的原音量初始化，无入参。
     */
    private class VolumeFixture {
        /** 系统当前媒体音量索引。 */
        var volume = ORIGINAL_VOLUME

        /** 同步保存的恢复目标。 */
        var saved: Int? = null

        /** 是否允许保存标记。 */
        var saveAllowed = true

        /** 是否让系统接受恢复为非零的写入。 */
        var restoreAllowed = true

        /** 固定诊断结果，用于确认失败可见。 */
        val lines = mutableListOf<String>()

        /** 创建访问同一模拟系统的租约，无入参；@return 新租约。 */
        fun lease(): MediaVolumeLease =
            MediaVolumeLease(
                MediaVolumePort(
                    read = { volume },
                    write = { if (it == MediaVolumeLease.MUTED_VOLUME || restoreAllowed) volume = it },
                    load = { saved },
                    save = {
                        if (saveAllowed) saved = it
                        saveAllowed
                    },
                    clear = {
                        saved = null
                        true
                    },
                    log = lines::add,
                ),
            )
    }

    companion object {
        /** 对应日志中静音前的媒体音量索引，无单位。 */
        private const val ORIGINAL_VOLUME = 82

        /** 模拟用户会话中重新设置的音量索引，无单位。 */
        private const val USER_VOLUME = 35
    }
}
