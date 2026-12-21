/** 生成不含热点身份及凭据的Wi-Fi请求生命周期日志，关联请求退役、绑定和系统失效。 */
package com.wxwuming.carmate.net

/** Wi-Fi请求来源的固定诊断值，不参与接收端兼容决策。 */
internal object WifiRequestSource {
    /** 应用专属WifiNetworkSpecifier请求。 */
    const val PRIVATE = "private"

    /** 绑定已连接的系统Wi-Fi。 */
    const val EXISTING = "existing"

    /** 绑定调用方已经核验的具体网络。 */
    const val VERIFIED = "verified"

    /** 本地主动释放请求，不代表系统热点关闭。 */
    const val RELEASE = "release"

    /** 新请求替换旧请求时退役旧回调。 */
    const val REPLACED = "replace"

    /** 发现恢复放弃原失效专属请求时退役旧回调。 */
    const val DISCOVERY = "discovery"
}

/** Wi-Fi请求生命周期的固定事件值。 */
internal object WifiRequestEvent {
    /** 新请求取得本地所有权，尚不代表Android已接受或网络可用。 */
    const val REQUEST = "request"

    /** 当前请求已成功绑定具体网络。 */
    const val BOUND = "bound"

    /** Android报告当前绑定失效，已提交本次清理。 */
    const val LOST = "lost"

    /** 应用先使当前请求退役，再注销回调。 */
    const val RELEASE = "release"
}

/**
 * 格式化固定字段；同一连接器内的request/binding单调递增，不能跨进程比较。
 * @param event 请求生命周期事件，必须使用WifiRequestEvent中的值。
 * @param source 请求来源，必须使用WifiRequestSource中的值。
 * @param stamp 原子捕获的状态代次。
 * @param networkHandle Android网络数值句柄，不是SSID、BSSID或地址；本事件未采集句柄时为null。
 * @return 可由现有日志导出链路保存的无凭据诊断行。
 */
internal fun wifiRequestDiagnostic(
    event: String,
    source: String,
    stamp: NetworkBindingStamp,
    networkHandle: Long? = null,
): String {
    require(event in setOf(WifiRequestEvent.REQUEST, WifiRequestEvent.BOUND, WifiRequestEvent.LOST, WifiRequestEvent.RELEASE))
    require(
        source in
            setOf(
                WifiRequestSource.PRIVATE,
                WifiRequestSource.EXISTING,
                WifiRequestSource.VERIFIED,
                WifiRequestSource.RELEASE,
                WifiRequestSource.REPLACED,
                WifiRequestSource.DISCOVERY,
            ),
    )
    return "WiFi: REQUEST schema=1 event=$event source=$source request=${stamp.requestId} " +
        "linkGeneration=${stamp.bindingId} bound=${stamp.bound} networkHandle=${networkHandle ?: "none"}"
}
