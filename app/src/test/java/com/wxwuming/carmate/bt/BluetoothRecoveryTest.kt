/** 用真实链路引擎验证跨身份静默探测，并核对配对提前准备的输入边界。 */
package com.wxwuming.carmate.bt

import android.bluetooth.BluetoothDevice
import com.wxwuming.carmate.compat.VehiclePreset
import com.wxwuming.carmate.compat.VehiclePresetRuntime
import com.wxwuming.carmate.diagnostics.DiagnosticExportPolicy
import com.wxwuming.carmate.transport.Iap2LinkChannel
import com.wxwuming.carmate.transport.InMemoryStreamPair
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 公共蓝牙恢复回归，不依赖真实设备或配对凭据。 */
class BluetoothRecoveryTest {
    /** 未知与其他品牌的响应方都能由显式单次探测推进；无入参、无返回值。 */
    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun optedInSilentReceiversCompleteNegotiationAcrossPresets() {
        val previous = VehiclePresetRuntime.current
        try {
            for (preset in listOf(VehiclePreset.AUTO, VehiclePreset.VOLKSWAGEN)) {
                VehiclePresetRuntime.current = preset
                val pair = InMemoryStreamPair()
                createIap2BluetoothLinkChannel(
                    pair.sideA,
                    name = "silent-phone",
                    role = Iap2LinkChannel.Role.RESPONDER,
                    silentResponderProbe = true,
                    log = {},
                ).use { phone ->
                    Iap2LinkChannel(pair.sideB, role = Iap2LinkChannel.Role.RESPONDER).use { peer ->
                        assertTrue(phone.awaitReady(READY_TIMEOUT_MILLIS))
                        assertTrue(peer.awaitReady(READY_TIMEOUT_MILLIS))
                    }
                }
            }
        } finally {
            VehiclePresetRuntime.current = previous
        }
    }

    /** 新配对只在进行中或完成时准备，删配对与非法状态不得拉起；无入参、无返回值。 */
    @Test
    fun pairingPreparationExcludesRemovalAndInvalidStates() {
        assertTrue(shouldPrepareDuringBond(BluetoothDevice.BOND_BONDING))
        assertTrue(shouldPrepareDuringBond(BluetoothDevice.BOND_BONDED))
        assertFalse(shouldPrepareDuringBond(BluetoothDevice.BOND_NONE))
        assertFalse(shouldPrepareDuringBond(BluetoothDevice.ERROR))
    }

    /** 正常主动链路不触发响应方实验，默认关闭的静默响应方也不发包；无入参、无返回值。 */
    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun normalInitiatorAndDefaultDisabledBehaviorRemainUnchanged() {
        val pair = InMemoryStreamPair()
        val lines = java.util.concurrent.CopyOnWriteArrayList<String>()
        Iap2LinkChannel(pair.sideA, role = Iap2LinkChannel.Role.INITIATOR, silentResponderProbe = true, log = lines::add).use { phone ->
            Iap2LinkChannel(pair.sideB).use { peer ->
                assertTrue(phone.awaitReady(READY_TIMEOUT_MILLIS))
                assertTrue(peer.awaitReady(READY_TIMEOUT_MILLIS))
                assertFalse(lines.any { it.contains("执行一次协商探测") })
                assertTrue("协商仍保留链路摘要", lines.any { it.startsWith("LINK rx:") })
                assertTrue("原始链路报文仅限远程调试包", lines.any { it.startsWith("RAW ") } == DiagnosticExportPolicy.unredacted)
            }
        }
        val silent = InMemoryStreamPair()
        Iap2LinkChannel(silent.sideA, role = Iap2LinkChannel.Role.RESPONDER).use { phone ->
            Iap2LinkChannel(silent.sideB, role = Iap2LinkChannel.Role.RESPONDER).use {
                assertFalse(phone.awaitReady(READY_TIMEOUT_MILLIS))
            }
        }
    }

    companion object {
        /** 包含两个跨身份协商的测试总期限，单位毫秒。 */
        private const val TEST_TIMEOUT_MILLIS = 10_000L

        /** 单次内存链路协商期限，单位毫秒。 */
        private const val READY_TIMEOUT_MILLIS = 3_000L
    }
}
