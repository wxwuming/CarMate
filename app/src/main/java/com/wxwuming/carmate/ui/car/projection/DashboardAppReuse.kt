/** 区分已提交启动的导航与尚未启动的空应用屏，避免 unknown 被误当作启动成功。 */
package com.wxwuming.carmate.ui.car.projection

/**
 * 当前会话中应用启动与同屏复用的最小记忆，不跨连接持久化。
 * @constructor 创建没有成功启动记录的判定器，无入参。
 */
internal class DashboardAppReuse {
    /** 最近已成功提交启动的应用屏 ID。 */
    private var startedDisplayId: Int? = null

    /** 最近已成功提交启动的应用包名，不用于诊断输出。 */
    private var startedPackage: String? = null

    /**
     * 保存实际已经成功提交的启动，不把显示屏创建当作启动。
     * @param displayId 该应用的会话显示屏 ID。
     * @param packageName 已成功提交启动的目标包名。
     * @return 无返回值。
     */
    fun started(
        displayId: Int,
        packageName: String,
    ) {
        require(displayId > 0 && packageName.isNotBlank()) { "Invalid dashboard application launch identity" }
        startedDisplayId = displayId
        startedPackage = packageName
    }

    /**
     * 判断当前页面是否可复用已存在的应用。
     * @param displayId 当前会话应用显示屏 ID。
     * @param packageName 用户请求的目标包名。
     * @param visible 系统明确可见/不可见，查询失败时为空。
     * @return 明确可见或本屏本应用已有启动且未见退出时可复用；空屏 unknown 不可复用。
     */
    fun canReuse(
        displayId: Int,
        packageName: String,
        visible: Boolean?,
    ): Boolean {
        if (visible == true) {
            started(displayId, packageName)
            return true
        }
        val matches = startedDisplayId == displayId && startedPackage == packageName
        if (visible == false) {
            forget(displayId, packageName)
            return false
        }
        return matches
    }

    /**
     * 在返回已退出或启动检查最终失败时撤回记忆。
     * @param displayId 已确认退出的应用屏。
     * @param packageName 已退出的包名；该屏没有任何任务时为空。
     * @return 无返回值；其他显示屏或应用的记录不变。
     */
    fun forget(
        displayId: Int,
        packageName: String? = null,
    ) {
        if (startedDisplayId == displayId && (packageName == null || startedPackage == packageName)) {
            startedDisplayId = null
            startedPackage = null
        }
    }
}
