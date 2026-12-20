/** 管理车机播放操作的单次应用唤起和有界重试，不拥有页面或协议连接。 */
package com.wxwuming.carmate.ui.car

import com.wxwuming.carmate.media.PlayerResumeStatus

/**
 * 一次自绘车机播放请求，回调和重试由 UI 线程串行执行。
 * @constructor 关联媒体探测、应用启动和调度操作。
 * @param tryPlay 尝试向指定播放器发送播放操作，附带有效性检查和探测结果回调。
 * @param launch 无媒体会话时启动指定播放器，附带有效性检查和启动结果回调。
 * @param schedule 在指定毫秒延迟后调度下一次探测。
 * @param onFinished 最终播放结果通知。
 */
internal class DashboardPlayerResume(
    /** 不切换到其他播放器的播放探测。 */
    private val tryPlay: (String, () -> Boolean, (PlayerResumeStatus) -> Unit) -> Unit,
    /** 最多启动一次目标播放器。 */
    private val launch: (String, () -> Boolean, (Boolean) -> Unit) -> Unit,
    /** 调用方提供的 UI 线程有界延迟调度。 */
    private val schedule: (delayMs: Long, task: () -> Unit) -> Unit,
    /** 当前请求的最终结果通知。 */
    private val onFinished: (Result) -> Unit,
) {
    /**
     * 由固定单例限定的播放结果，不使用 enum。
     * @constructor 仅由本类型创建固定结果，无入参。
     */
    class Result private constructor() {
        companion object {
            /** 已向播放器发送播放指令。 */
            val PLAY_SENT = Result()

            /** 目标播放器无法启动。 */
            val LAUNCH_FAILED = Result()

            /** 重试次数耗尽。 */
            val TIMED_OUT = Result()

            /** 没有读取或控制媒体会话的访问权限。 */
            val NO_ACCESS = Result()
        }
    }

    /**
     * 一次播放操作的可取消状态。
     * @constructor 关联唯一目标播放器。
     * @param packageName 目标播放器包名。
     */
    private class Request(
        /** 本次操作唯一允许控制的播放器包名。 */
        val packageName: String,
    ) {
        /** 允许后台媒体探测读取的有效性标记。 */
        @Volatile
        var active = true

        /** 是否已经尝试过一次应用启动。 */
        var launchAttempted = false

        /** 已执行的延迟重试次数。 */
        var retries = 0
    }

    /** 当前请求；新请求替换时使旧异步工作失效。 */
    private var pending: Request? = null

    /**
     * 请求恢复指定播放器；相同在途请求不重复提交。
     * @param packageName 已选定的播放器包名，不得为空白。
     * @return 无返回值。
     */
    fun play(packageName: String) {
        require(packageName.isNotBlank()) { "Dashboard player package must not be blank" }
        if (pending?.packageName == packageName) return
        cancel()
        val request = Request(packageName)
        pending = request
        probe(request)
    }

    /** 使旧后台探测与延迟回调失效，无入参、无返回值。 */
    fun cancel() {
        pending?.active = false
        pending = null
    }

    /**
     * 对仍有效的请求尝试一次播放，并决定是否唤起或重试。
     * @param request 当前请求身份。
     * @return 无返回值。
     */
    private fun probe(request: Request) {
        if (!request.active) return
        tryPlay(request.packageName, { request.active }) { status ->
            if (!request.active) return@tryPlay
            when (status) {
                PlayerResumeStatus.PLAY_SENT -> finish(request, Result.PLAY_SENT)
                PlayerResumeStatus.NO_ACCESS -> finish(request, Result.NO_ACCESS)
                PlayerResumeStatus.NO_SESSION -> {
                    if (request.launchAttempted) {
                        retry(request)
                    } else {
                        request.launchAttempted = true
                        launch(request.packageName, { request.active }) { ok ->
                            if (!request.active) return@launch
                            if (ok) retry(request) else finish(request, Result.LAUNCH_FAILED)
                        }
                    }
                }

                PlayerResumeStatus.NOT_READY -> retry(request)
            }
        }
    }

    /**
     * 在次数上限内安排下一次探测。
     * @param request 当前播放请求。
     * @return 无返回值。
     */
    private fun retry(request: Request) {
        if (request.retries >= MAX_RETRIES) {
            finish(request, Result.TIMED_OUT)
            return
        }
        request.retries++
        schedule(RETRY_DELAY_MS) { probe(request) }
    }

    /**
     * 仅结束仍属于当前身份的请求。
     * @param request 准备结束的请求。
     * @param result 最终播放状态。
     * @return 无返回值。
     */
    private fun finish(
        request: Request,
        result: Result,
    ) {
        if (pending !== request) return
        cancel()
        onFinished(result)
    }

    private companion object {
        /** 初次探测之后最多延迟重试的次数。 */
        const val MAX_RETRIES = 12

        /** 相邻播放探测间隔，单位毫秒。 */
        const val RETRY_DELAY_MS = 500L
    }
}
