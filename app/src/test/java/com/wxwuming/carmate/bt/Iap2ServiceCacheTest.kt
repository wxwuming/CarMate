/** 回归 SDP 超时、迟到公告及跨设备缓存隔离，不依赖真实蓝牙适配器。 */
package com.wxwuming.carmate.bt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证能力缓存由本轮事实决定，不使用品牌或型号门控。 */
class Iap2ServiceCacheTest {
    /** 超时后的新公告对未知接收端和其他品牌都立即生效，无入参、无返回值。 */
    @Test
    fun lateAdvertisementOverridesNegativeForEveryReceiver() {
        for (receiver in listOf("unknown-receiver", "audi-receiver", "headset")) {
            val cache = Iap2ServiceCache()
            assertFalse(cache.resolve(receiver, false, 0L) { false to false })
            assertTrue(cache.resolve(receiver, true, 1L) { error("Fresh advertisement must bypass probing") })
        }
    }

    /** 未完成查询允许有界重试，无入参、无返回值。 */
    @Test
    fun incompleteQueryRetriesAfterBackoff() {
        val cache = Iap2ServiceCache()
        assertFalse(cache.resolve("unknown", false, 0L) { false to false })
        assertFalse(cache.resolve("unknown", false, 4_999L) { error("Backoff must avoid repeated SDP") })
        assertTrue(cache.resolve("unknown", false, 5_000L) { true to true })
    }

    /** 明确不提供服务的正常设备不忙轮询，也不永久被否决，无入参、无返回值。 */
    @Test
    fun completedNegativeRemainsStableUntilExpiry() {
        val cache = Iap2ServiceCache()
        assertFalse(cache.resolve("headset", false, 0L) { true to false })
        assertFalse(cache.resolve("headset", false, 29_999L) { error("Completed negative should be cached") })
        assertTrue(cache.resolve("headset", false, 30_000L) { true to true })
    }

    /** 地址大小写统一，同轮设备互不污染，重新启动清空旧结论，无入参、无返回值。 */
    @Test
    fun isolatesPeersAndClearsBetweenRuns() {
        val cache = Iap2ServiceCache()
        var probes = 0
        assertFalse(cache.resolve("aa", false, 0L) { true to false })
        assertFalse(cache.resolve("AA", false, 1L) { error("Same device should reuse its entry") })
        assertTrue(
            cache.resolve("bb", false, 1L) {
                probes++
                true to true
            },
        )
        cache.clear()
        assertTrue(
            cache.resolve("aa", false, 2L) {
                probes++
                true to true
            },
        )
        assertEquals(2, probes)
    }
}
