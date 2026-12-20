/** 在应用进程协调音量租约归属，并为进程被清理后的下次启动保留恢复目标。 */
package com.wxwuming.carmate.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import com.wxwuming.carmate.util.Bg

/**
 * 音频发送器专属的音量所有者；过期发送器不能恢复新发送器的音量。
 * @constructor 创建惰性的系统音量适配器，不执行磁盘或音频调用。
 * @param context 应用上下文。
 * @param log 固定诊断输出器。
 */
internal class PhoneMediaVolume(
    /** 持久化和音频服务上下文。 */
    private val context: Context,
    /** 向已有异步日志入口报告恢复结果。 */
    private val log: (String) -> Unit,
) {
    /** 实际执行恢复的租约，仅在后台取得所有权时构建。 */
    private var lease: MediaVolumeLease? = null

    /**
     * 预先保存原音量，供独立shell采集进程稍后静音。
     * 无入参。
     * @return 已取得可恢复租约时为true。
     */
    fun prepare(): Boolean =
        synchronized(lock) {
            if (owner != null && owner !== this) {
                log("AUDIO: 另一音频发送器仍持有媒体音量，暂不取得静音租约")
                return@synchronized false
            }
            val current = lease ?: createLease(context, log).also { lease = it }
            if (owner == null && !current.restore()) return@synchronized false
            if (!current.prepare()) return@synchronized false
            owner = this
            true
        }

    /** 静音当前发送器的媒体输出，无入参；@return 已确认静音时为true。 */
    fun mute(): Boolean = synchronized(lock) { prepare() && lease?.mute() == true }

    /** 当前所有者停止时幂等恢复，无入参、无返回值；过期所有者不改变音量。 */
    fun restore() {
        synchronized(lock) {
            if (owner !== this) return
            lease?.restore()
            owner = null
        }
    }

    companion object {
        /** 所有发送器和启动恢复共用的进程内归属锁。 */
        private val lock = Any()

        /** 唯一持有音量租约的发送器适配器。 */
        private var owner: PhoneMediaVolume? = null

        /** 兼容历史版本的恢复记录文件。 */
        private const val PREFS = "settings"

        /** 兼容旧版AudioSender已经留下的媒体原音量键。 */
        private const val KEY_SAVED_VOLUME = "audio_saved_media_volume"

        /** 读取旧偏好时表示没有记录的非法音量索引。 */
        private const val NO_SAVED_VOLUME = -1

        /** 音量设置不弹出系统UI的标志值。 */
        private const val QUIET_FLAGS = 0

        /**
         * 在后台恢复上次异常退出遗留的记录，新会话先取得租约时不覆盖它。
         * @param context 应用上下文。
         * @param log 固定诊断输出器。
         * @return 无返回值。
         */
        fun restoreAfterProcessStart(
            context: Context,
            log: (String) -> Unit,
        ) {
            Bg.run("media-volume-recovery") {
                synchronized(lock) {
                    if (owner == null) createLease(context.applicationContext, log).restore()
                }
            }
        }

        /**
         * 创建应用音量与同步恢复存储的操作边界，只在后台调用。
         * @param context 应用上下文。
         * @param log 固定诊断输出器。
         * @return 使用同一历史恢复键的租约。
         */
        // 系统接受0标志表示不显示音量UI；命名常量使Lint的flag枚举检查失去字面量0特例。
        @SuppressLint("ApplySharedPref", "WrongConstant")
        private fun createLease(
            context: Context,
            log: (String) -> Unit,
        ): MediaVolumeLease {
            val manager = checkNotNull(context.getSystemService(AudioManager::class.java)) { "Audio service unavailable" }
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return MediaVolumeLease(
                MediaVolumePort(
                    read = { manager.getStreamVolume(AudioManager.STREAM_MUSIC) },
                    write = { manager.setStreamVolume(AudioManager.STREAM_MUSIC, it, QUIET_FLAGS) },
                    load = { prefs.getInt(KEY_SAVED_VOLUME, NO_SAVED_VOLUME).takeIf { it != NO_SAVED_VOLUME } },
                    save = { prefs.edit().putInt(KEY_SAVED_VOLUME, it).commit() },
                    clear = { prefs.edit().remove(KEY_SAVED_VOLUME).commit() },
                    log = log,
                ),
            )
        }
    }
}
