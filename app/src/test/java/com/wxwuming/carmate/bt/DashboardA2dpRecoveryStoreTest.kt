/** 使用真实 SharedPreferences 验证待恢复 A2DP 标记的持久化、重试和过期行为。 */
package com.wxwuming.carmate.bt

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** 偏好存储回归；使用已准备的 API 35，以加载 minSdk 31 的真实合并资源。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DashboardA2dpRecoveryStoreTest {
    /** 每个测试独立的系统偏好存储。 */
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("dashboard-a2dp-test", Context.MODE_PRIVATE)

    /** 模拟的单调时间锚点，单位毫秒。 */
    private var now = TimeUnit.DAYS.toMillis(7)

    /** 测试使用的合成蓝牙地址，不对应实际用户设备。 */
    private val peer = "00:11:22:33:44:55"

    /** 创建读取当前测试偏好和时钟的存储，无入参，返回新的存储实例。 */
    private fun openStore() = DashboardA2dpRecoveryStore(prefs) { now }

    /** 没有待恢复标记时不触发设备连接，无入参、无返回值。 */
    @Test
    fun noMarkerDoesNotAttemptToConnect() {
        assertEquals(DashboardA2dpRecoveryStore.Result.NOT_REQUIRED, openStore().restore(peer) { error("unexpected reconnect") })
    }

    /** 失败保留标记，新实例成功恢复后清除标记，无入参、无返回值。 */
    @Test
    fun aNewInstanceKeepsFailedRestoresPendingAndClearsAfterSuccess() {
        assertTrue(openStore().record(peer))
        assertEquals(setOf(peer), openStore().peers())
        assertEquals(DashboardA2dpRecoveryStore.Result.PENDING, openStore().restore(peer) { false })
        assertEquals(setOf(peer), openStore().peers())
        assertEquals(DashboardA2dpRecoveryStore.Result.RESTORED, openStore().restore(peer) { true })
        assertTrue(openStore().peers().isEmpty())
    }

    /** 过期标记不会重新连接设备，并从偏好中删除，无入参、无返回值。 */
    @Test
    fun expiredMarkerDoesNotAttemptToConnect() {
        assertTrue(openStore().record(peer))
        now += TimeUnit.DAYS.toMillis(2)
        assertEquals(DashboardA2dpRecoveryStore.Result.NOT_REQUIRED, openStore().restore(peer) { error("expired marker") })
        assertTrue(openStore().peers().isEmpty())
    }
}
