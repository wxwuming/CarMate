/** 统一生成应用组件和地图切换所需的 Shell 参数，禁止未经校验的组件或包名进入命令。 */
package com.wxwuming.carmate.ui.car

/** Android 包名允许的字符，用于拒绝 Shell 元字符。 */
private val validPackageName = Regex("[a-zA-Z0-9_.]+")

/** Android 扁平组件名允许的字符，集中供普通应用与自绘页面启动使用。 */
private val validComponentName = Regex("[a-zA-Z0-9_.$/]+")

/**
 * 生成指向指定虚拟屏的 Activity 启动命令。
 * @param component 已安装应用的扁平组件名，不得包含 Shell 元字符。
 * @param displayId 已创建的会话虚拟屏 ID。
 * @param flags 可选 Android Intent 标志位。
 * @return 参数经过校验的基础启动命令；非法输入显式抛错。
 */
internal fun dashboardActivityCommand(
    component: String,
    displayId: Int,
    flags: Int? = null,
): String {
    require(validComponentName.matches(component)) { "Invalid Android component" }
    require(displayId > 0) { "Expected a dashboard virtual display" }
    val flagArgument = flags?.let { " -f 0x${it.toString(16)}" }.orEmpty()
    return "am start --display $displayId$flagArgument -n '$component'"
}

/**
 * 生成切换地图前停止其他已安装地图的命令。
 * @param packageName 已由地图清单选出的包名。
 * @return 安全命令；包名不合法时返回明确的空结果。
 */
internal fun dashboardForceStopCommand(packageName: String): String? =
    packageName.takeIf { validPackageName.matches(it) }?.let { "am force-stop '$it'" }
