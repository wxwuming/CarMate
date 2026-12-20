/** 验证系统网络类型与 5G 显示覆盖的代际标签转换。 */
package com.wxwuming.carmate.ui.car.status

import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 网络代际映射回归。 */
class DashboardSimSignalsTest {
    /** 区分 LTE 与非独立组网 5G，无入参、无返回值。 */
    @Test
    fun distinguishesLteAndNonStandalone5G() {
        assertEquals("4G", networkGeneration(TelephonyManager.NETWORK_TYPE_LTE))
        assertEquals("5G", networkGeneration(TelephonyManager.NETWORK_TYPE_LTE, TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA))
        assertEquals("5G", networkGeneration(TelephonyManager.NETWORK_TYPE_NR))
    }

    /** 未知和 IWLAN 不推断代际，无入参、无返回值。 */
    @Test
    fun doesNotInventGenerationWhenUnknown() {
        assertNull(networkGeneration(TelephonyManager.NETWORK_TYPE_UNKNOWN))
        assertNull(networkGeneration(TelephonyManager.NETWORK_TYPE_IWLAN))
    }
}
