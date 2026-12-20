/** 限时保存远端 iAP2 能力查询，避免一次 SDP 超时永久屏蔽本轮设备。 */
package com.wxwuming.carmate.bt

import java.util.Locale

/**
 * 以地址隔离 SDP 查询结果；实时公告优先于缓存，未完成查询只作短暂退避。
 * @constructor 创建空的本轮能力缓存，无入参。
 */
internal class Iap2ServiceCache {
    /** 每个设备最近一次查询结论与到期时刻。 */
    private val entries = mutableMapOf<String, Entry>()

    /**
     * 单个查询结果。
     * @constructor 保存查询结果及有效期。
     * @param available 查询时是否提供 iAP2。
     * @param expiresAtMillis 结论到期的单调时钟时间，单位毫秒。
     */
    private class Entry(
        /** 查询时是否提供 iAP2。 */
        val available: Boolean,
        /** 单调时钟下的到期时间，单位毫秒。 */
        val expiresAtMillis: Long,
    )

    /** 清空本轮的所有设备结论，无入参、无返回值。 */
    @Synchronized
    fun clear() = entries.clear()

    /**
     * 读取最新公告，必要时重新查询；错误由查询方显式报告。
     * @param address 设备地址，仅作缓存隔离，不决定接收端适用范围。
     * @param advertised 最新系统 UUID 缓存是否包含 iAP2 服务。
     * @param nowMillis 当前单调时钟时间，单位毫秒。
     * @param probe 查询函数，返回“查询已完成”和“提供 iAP2”两个事实。
     * @return 当前是否发现 iAP2；false 不代表永远不支持。
     */
    @Synchronized
    fun resolve(
        address: String,
        advertised: Boolean,
        nowMillis: Long,
        probe: () -> Pair<Boolean, Boolean>,
    ): Boolean {
        require(address.isNotBlank()) { "SDP cache requires a device address" }
        val key = address.uppercase(Locale.ROOT)
        if (advertised) {
            entries.remove(key)
            return true
        }
        entries[key]?.takeIf { nowMillis < it.expiresAtMillis }?.let { return it.available }
        val (completed, available) = probe()
        val lifetime = if (completed) COMPLETED_CACHE_MILLIS else INCOMPLETE_RETRY_MILLIS
        entries[key] = Entry(available, nowMillis + lifetime)
        return available
    }

    private companion object {
        /** 已完成查询的缓存寿命，单位毫秒；服务变化最迟在下一次到期查询被发现。 */
        const val COMPLETED_CACHE_MILLIS = 30_000L

        /** 超时、未开始或错误查询的重试间隔，单位毫秒；避免每轮查询离线设备。 */
        const val INCOMPLETE_RETRY_MILLIS = 5_000L
    }
}
