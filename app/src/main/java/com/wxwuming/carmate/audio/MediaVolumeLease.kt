/** 管理静音前保存、回读验证与幂等恢复，不依赖 Android 生命周期回调。 */
package com.wxwuming.carmate.audio

/**
 * 单一所有者的媒体静音租约，保留恢复失败记录并尊重用户的新音量。
 * @constructor 创建未持有音量的租约。
 * @param port 系统音量和持久化操作。
 */
internal class MediaVolumeLease(
    /** 外部系统操作与恢复存储。 */
    private val port: MediaVolumePort,
) {
    /** 本租约保存的原音量，0也是合法原值，null表示尚未取得租约。 */
    private var original: Int? = null

    /**
     * 静音前同步保存原值；重复调用不覆盖恢复目标。
     * 无入参。
     * @return 保存成功时为true，失败会报告且禁止继续静音。
     */
    @Synchronized
    fun prepare(): Boolean =
        attempt("保存媒体音量") {
            if (original == null) {
                val current = port.read()
                require(current >= MUTED_VOLUME) { "Invalid media volume" }
                val saved = port.load()
                val target = if (current == MUTED_VOLUME && saved != null) saved else current
                require(target >= MUTED_VOLUME) { "Invalid saved media volume" }
                check(port.save(target)) { "Recovery persistence failed" }
                original = target
            }
        }

    /**
     * 持有可恢复记录后静音并回读系统值。
     * 无入参。
     * @return 确认静音成功时为true；失败保留恢复记录。
     */
    @Synchronized
    fun mute(): Boolean {
        if (!prepare()) return false
        return attempt("静音手机媒体") {
            port.write(MUTED_VOLUME)
            check(port.read() == MUTED_VOLUME) { "Media mute readback failed" }
            port.log("AUDIO: 已静音手机媒体输出（原音量 $original，租约结束后恢复）——回读音量=0")
        }
    }

    /**
     * 只恢复仍为本租约静音值的音量；用户已调成非零时保留其选择。
     * 无入参。
     * @return 恢复或无需恢复时为true；失败返回false并保留恢复记录。
     */
    @Synchronized
    fun restore(): Boolean =
        attempt("恢复手机媒体音量") {
            val target = original ?: port.load() ?: return@attempt
            require(target >= MUTED_VOLUME) { "Invalid saved media volume" }
            if (port.read() == MUTED_VOLUME && target != MUTED_VOLUME) {
                port.write(target)
                check(port.read() == target) { "Media restore readback failed" }
                port.log("AUDIO: 已恢复手机媒体音量（$target）")
            } else {
                port.log("AUDIO: 媒体音量已由用户调整或原本静音，保留当前值")
            }
            check(port.clear()) { "Recovery removal failed" }
            original = null
        }

    /**
     * 执行可恢复的系统操作并显式报告失败。
     * @param operation 固定的操作说明。
     * @param block 本次系统操作。
     * @return 成功为true，失败为false。
     */
    private fun attempt(
        operation: String,
        block: () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (error: Exception) {
            port.log("AUDIO: $operation 失败（${error.javaClass.simpleName}），保留恢复记录")
            false
        }

    companion object {
        /** Android媒体流的静音索引，无单位。 */
        const val MUTED_VOLUME = 0
    }
}
