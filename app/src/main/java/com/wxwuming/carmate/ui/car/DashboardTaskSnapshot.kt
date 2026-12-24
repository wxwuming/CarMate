/** 解析 Shell 任务快照中的目标包可见性，只返回事实，不输出完整应用任务列表。 */
package com.wxwuming.carmate.ui.car

/** 显示屏 ID 字段；不收集其他设备标识。 */
private val rootDisplay = Regex("\\bdisplayId=(\\d+)\\b")

/** Android 任务行的明确可见性字段。 */
private val taskVisibility = Regex("\\bvisible=(true|false)\\b")

/** 存在顶部 Activity 时，以其包名判断实际前台应用。 */
private val topActivityPackage = Regex("""\btopActivity=ComponentInfo\{([\w.]+)/""")

/** 没有顶部 Activity 字段时，使用任务的包名字段。 */
private val taskPackage = Regex("""^taskId=\d+:\s+([\w.]+)/""")

/**
 * 判断指定应用是否在指定显示屏可见，不猜测无法解析的系统输出。
 * @param snapshot 已在后台读取的 `cmd activity stack list` 文本，不得原样记录。
 * @param displayId 需要检查的 Android 显示屏 ID。
 * @param packageName 要检查的包名；为空时检查该屏是否有任意可见任务。
 * @return 明确可见为 true、明确不可见为 false；无法确认时为 null。
 */
internal fun hasVisibleDashboardTask(
    snapshot: String,
    displayId: Int,
    packageName: String? = null,
): Boolean? {
    var hasRootTask = false
    var onAppDisplay = false
    var unknownTask = false
    for (line in snapshot.lineSequence().map(String::trimStart)) {
        if (line.startsWith("RootTask id=")) {
            val id =
                rootDisplay
                    .find(line)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull() ?: return null
            hasRootTask = true
            onAppDisplay = id == displayId
        } else if (onAppDisplay && line.startsWith("taskId=")) {
            when (taskVisibility.find(line)?.groupValues?.get(1)) {
                "true" -> {
                    if (packageName == null) return true
                    val visiblePackage = topActivityPackage.find(line) ?: taskPackage.find(line)
                    if (visiblePackage?.groupValues?.get(1) == packageName) return true
                    if (visiblePackage == null) unknownTask = true
                }

                "false" -> Unit
                else -> unknownTask = true
            }
        }
    }
    return if (hasRootTask && !unknownTask) false else null
}
