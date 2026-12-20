/** 统一生成应用组件和地图切换所需的 Shell 参数，禁止未经校验的组件或包名进入命令。 */
package com.wxwuming.carmate.ui.car

/** Android 包名允许的字符，用于拒绝 Shell 元字符。 */
private val validPackageName = Regex("[a-zA-Z0-9_.]+")

/**
 * 生成切换地图前停止其他已安装地图的命令。
 * @param packageName 已由地图清单选出的包名。
 * @return 安全命令；包名不合法时返回明确的空结果。
 */
internal fun dashboardForceStopCommand(packageName: String): String? =
    packageName.takeIf { validPackageName.matches(it) }?.let { "am force-stop '$it'" }
