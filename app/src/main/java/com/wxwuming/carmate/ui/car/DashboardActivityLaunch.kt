/** 为会话编码屏生成独立的 Activity 任务身份与安全启动命令。 */
package com.wxwuming.carmate.ui.car

import android.content.Intent
import java.util.UUID

/**
 * 新投影只接受本会话的独立车机页面任务。
 * @constructor 创建独立启动身份。
 * @param token 当前投影的随机身份，可由测试注入。
 */
internal class DashboardActivityLaunch(
    token: UUID = UUID.randomUUID(),
) {
    /** 用于拒绝旧会话延迟启动的随机标记。 */
    private val sessionId = token.toString()

    /**
     * 核对页面启动身份。
     * @param token 页面传入的会话标记，可为空。
     * @return 是否属于当前投影。
     */
    fun matches(token: String?): Boolean = token == sessionId

    /**
     * 请求在指定编码屏创建独立任务。
     * @param component 自绘 Activity 的扁平组件名。
     * @param displayId 当前编码屏 ID。
     * @return 参数经过校验的 Shell 启动命令。
     */
    fun command(
        component: String,
        displayId: Int,
    ): String {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        return "${dashboardActivityCommand(component, displayId, flags)} --es $EXTRA_SESSION $sessionId"
    }

    companion object {
        /** 自绘 Activity 用于核对会话启动身份的 extra 名称。 */
        const val EXTRA_SESSION = "carmate_dashboard_session"
    }
}
