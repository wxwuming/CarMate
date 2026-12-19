package com.wxwuming.carmate.bridge

import com.wxwuming.carmate.BuildConfig
import com.wxwuming.carmate.service.WifiLowLatencyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WifiLowLatencyFlavorTest {
    @Test
    fun remoteVariantNeverControlsDeviceWideWifiMode() {
        assertEquals("remote", BuildConfig.FLAVOR)
        assertFalse(WifiLowLatencyPolicy.supportsForce(BuildConfig.FLAVOR))
    }
}
