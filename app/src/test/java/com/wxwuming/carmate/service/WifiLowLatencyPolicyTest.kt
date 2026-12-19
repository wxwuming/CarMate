package com.wxwuming.carmate.service

import com.wxwuming.carmate.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiLowLatencyPolicyTest {
    @Test
    fun onlyStandardVariantMayControlDeviceWideMode() {
        assertTrue(WifiLowLatencyPolicy.supportsForce("standard"))
        assertFalse(WifiLowLatencyPolicy.supportsForce("remote"))
        assertFalse(WifiLowLatencyPolicy.supportsForce("other"))
        assertTrue(WifiLowLatencyPolicy.supportsForce(BuildConfig.FLAVOR))
    }

    @Test
    fun zeroExitCodeDoesNotMaskAospFailureOutput() {
        assertTrue(WifiLowLatencyPolicy.commandSucceeded(0, ""))
        assertFalse(WifiLowLatencyPolicy.commandSucceeded(1, ""))
        assertFalse(WifiLowLatencyPolicy.commandSucceeded(0, "Command execution failed"))
        assertFalse(WifiLowLatencyPolicy.commandSucceeded(0, "command execution failed\n"))
    }

    @Test
    fun recognizesShellPermissionDenial() {
        assertTrue(
            WifiLowLatencyPolicy.isPermissionDenied(
                255,
                "Exception occurred while executing 'force-low-latency-mode':\njava.lang.SecurityException: Uid 2000 does not have access",
            ),
        )
        assertTrue(WifiLowLatencyPolicy.isPermissionDenied(1, "Permission Denial: force-low-latency-mode"))
        assertFalse(WifiLowLatencyPolicy.isPermissionDenied(0, "SecurityException"))
        assertFalse(WifiLowLatencyPolicy.isPermissionDenied(1, "Command execution failed"))
    }
}
