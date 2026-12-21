/** 将网络失效的短状态提交与锁外诊断、提示和资源收尾分开。 */
package com.wxwuming.carmate.net

/**
 * 单次网络失效的两阶段副作用。
 * @constructor 准备处理操作；资源本地化等系统调用应在构造前完成。
 * @param commit 在绑定锁内提交内存状态，不得写日志、调用外部钩子、等待或关闭socket。
 * @param afterCommit 在锁外输出诊断、一次性提示并异步关闭确切旧资源。
 */
internal class NetworkLossEffects(
    /** 仅清缓存/字段、设置已准备好的阶段文字并捕获旧资源。 */
    val commit: () -> Unit,
    /** 参数用于判断原失效状态是否仍未恢复或换代；不得重新读取全局客户端来关闭。 */
    val afterCommit: (() -> Boolean) -> Unit,
)
