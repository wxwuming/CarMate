/** 校验Wi-Fi请求日志只接受固定事件来源，并准确保存无身份代次和句柄。 */
package com.wxwuming.carmate.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** 无构造入参的Wi-Fi固定诊断字段回归。 */
class WifiRequestDiagnosticsTest {
    /** 绑定与释放保存原子快照中的实际状态，不混入热点身份。无入参、无返回值。 */
    @Test
    fun formatsCapturedGenerationsAndOptionalNetworkHandle() {
        val stamp = NetworkBindingStamp(7L, 3L, false)
        assertEquals(
            "WiFi: REQUEST schema=1 event=lost source=private request=7 linkGeneration=3 bound=false networkHandle=414",
            wifiRequestDiagnostic(WifiRequestEvent.LOST, WifiRequestSource.PRIVATE, stamp, 414L),
        )
        assertEquals(
            "WiFi: REQUEST schema=1 event=release source=release request=7 linkGeneration=3 bound=false networkHandle=none",
            wifiRequestDiagnostic(WifiRequestEvent.RELEASE, WifiRequestSource.RELEASE, stamp),
        )
    }

    /** 拒绝把任意自由文本当事件/来源写入诊断。无入参、无返回值。 */
    @Test
    fun rejectsUnknownEventAndSource() {
        val stamp = NetworkBindingStamp(0L, 0L, false)
        assertThrows(IllegalArgumentException::class.java) { wifiRequestDiagnostic("SSID", WifiRequestSource.PRIVATE, stamp) }
        assertThrows(IllegalArgumentException::class.java) { wifiRequestDiagnostic(WifiRequestEvent.LOST, "Family Car", stamp) }
    }
}
