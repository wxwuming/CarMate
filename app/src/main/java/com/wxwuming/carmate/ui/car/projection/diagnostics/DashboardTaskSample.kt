/** 将任务快照立即转换为少量归属事实，不保存包名、Activity 名称或原始列表。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

import com.wxwuming.carmate.ui.car.hasVisibleDashboardTask

/**
 * 自绘与嵌入应用的显示归属观察。
 * @constructor 从后台 Shell 结果提取非身份字段。
 * @param reason 固定观察原因。
 * @param dashboardDisplayId 当前会话编码屏 ID。
 * @param appDisplayId 当前应用屏 ID，没有创建时为空。
 * @param snapshot 后台读取的任务快照，失败时为空；构造后不保留原文。
 * @param dashboardPackage 本构建自绘页面包名，仅用于匹配。
 * @param targetPackage 当前预期应用包名，仅用于匹配；没有目标时为空。
 */
internal class DashboardTaskSample(
    /** 已校验的固定触发原因。 */
    val reason: String,
    /** 当前会话编码屏 ID，不是设备身份。 */
    val dashboardDisplayId: Int,
    /** 当前会话应用屏 ID，不是设备身份。 */
    val appDisplayId: Int?,
    snapshot: String?,
    dashboardPackage: String,
    targetPackage: String?,
) {
    init {
        require(reason in DashboardTaskProbeReason.ALL) { "Unknown dashboard task probe reason" }
        require(dashboardDisplayId > 0 && (appDisplayId == null || appDisplayId > 0)) { "Invalid dashboard display identity" }
    }

    /** Shell 是否返回成功结果；不代表结果一定可解析。 */
    val readSucceeded = snapshot != null

    /** 自绘页面是否仍在其编码屏可见，未知时为空。 */
    val dashboardVisible = snapshot?.let { hasVisibleDashboardTask(it, dashboardDisplayId, dashboardPackage) }

    /** 预期应用是否在嵌入应用屏可见，未知时为空。 */
    val appOnTarget =
        if (snapshot != null && appDisplayId != null && targetPackage != null) {
            hasVisibleDashboardTask(snapshot, appDisplayId, targetPackage)
        } else {
            null
        }

    /** 预期应用是否出现在编码屏，未知时为空；不据此自动迁移或结束任务。 */
    val appOnDashboard =
        if (snapshot != null && targetPackage != null) hasVisibleDashboardTask(snapshot, dashboardDisplayId, targetPackage) else null

    /** 预期应用是否出现在手机主屏，未知时为空。 */
    val appOnPhone =
        if (snapshot != null && targetPackage != null) hasVisibleDashboardTask(snapshot, PHONE_DISPLAY_ID, targetPackage) else null

    private companion object {
        /** Android 手机默认显示屏 ID，用于区分地图意外回到手机屏。 */
        const val PHONE_DISPLAY_ID = 0
    }
}
