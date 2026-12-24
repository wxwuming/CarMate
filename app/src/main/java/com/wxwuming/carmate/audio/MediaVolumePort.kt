/** 定义媒体音量租约的系统与持久化边界，供应用进程、shell 进程和 JVM 回归共用。 */
package com.wxwuming.carmate.audio

/**
 * 音量与恢复记录的最小操作集合。
 * @constructor 保存外部操作，不在构造时执行系统调用。
 * @param read 当前媒体音量读取器。
 * @param write 媒体音量设置器，参数为系统音量索引。
 * @param load 已持久化的原音量读取器，null表示没有恢复记录。
 * @param save 静音前同步保存原音量，返回是否成功。
 * @param clear 恢复确认后同步清除记录，返回是否成功。
 * @param log 固定诊断输出器。
 */
internal class MediaVolumePort(
    /** 读取当前系统音量。 */
    val read: () -> Int,
    /** 设置音量索引。 */
    val write: (Int) -> Unit,
    /** 读取恢复目标。 */
    val load: () -> Int?,
    /** 在系统静音前保存恢复目标。 */
    val save: (Int) -> Boolean,
    /** 成功恢复或确认用户选择后清除记录。 */
    val clear: () -> Boolean,
    /** 输出动作结果与固定异常类型。 */
    val log: (String) -> Unit,
)
