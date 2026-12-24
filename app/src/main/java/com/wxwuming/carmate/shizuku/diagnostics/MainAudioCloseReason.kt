/** 定义独立主媒体采集的固定收尾原因，不接收异常消息或外部文本。 */
package com.wxwuming.carmate.shizuku.diagnostics

/** 音频租约收尾诊断的固定值，均不依赖设备身份。 */
internal object MainAudioCloseReason {
    /** 应用主动关闭本次采集。 */
    const val EXPLICIT = "explicit_close"

    /** 调用者进程死亡，由独立服务收尾。 */
    const val OWNER_DIED = "owner_died"

    /** PCM管道结束或录音器退出，先于其他收尾被观察。 */
    const val PIPE_ENDED = "pipe_ended"

    /** 新主媒体流替换旧流。 */
    const val REPLACED = "replaced"

    /** 独立服务升级自清或主动关闭全部资源。 */
    const val SERVICE_CLOSED = "service_closed"

    /** 本次打开未能完成，回滚已取得资源。 */
    const val OPEN_FAILED = "open_failed"

    /** 允许进入报告的固定原因集合。 */
    val ALL = setOf(EXPLICIT, OWNER_DIED, PIPE_ENDED, REPLACED, SERVICE_CLOSED, OPEN_FAILED)
}
