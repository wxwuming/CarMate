package com.wxwuming.carmate.ui.car

import com.wxwuming.carmate.settings.DashboardMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardAppSwitchTest {
    @Test
    fun otherMapPackagesExcludesSelectedAndIncludesAllCompetingMaps() {
        val othersWhenBaidu = DashboardMaps.otherPackages("com.baidu.BaiduMap")
        assertFalse(othersWhenBaidu.contains("com.baidu.BaiduMap"))
        assertTrue(othersWhenBaidu.contains("com.autonavi.minimap"))
        assertTrue(othersWhenBaidu.contains("com.autonavi.amapauto"))
        assertTrue(othersWhenBaidu.contains("com.google.android.apps.maps"))
        assertTrue(othersWhenBaidu.contains("com.waze"))

        val othersWhenAmap = DashboardMaps.otherPackages("com.autonavi.minimap")
        assertFalse(othersWhenAmap.contains("com.autonavi.minimap"))
        assertTrue(othersWhenAmap.contains("com.baidu.BaiduMap"))
        assertTrue(othersWhenAmap.contains("com.baidu.naviauto"))
    }

    @Test
    fun forceStopCommandValidatesPackageNames() {
        assertEquals("am force-stop 'com.autonavi.minimap'", dashboardForceStopCommand("com.autonavi.minimap"))
        assertEquals("am force-stop 'com.baidu.BaiduMap'", dashboardForceStopCommand("com.baidu.BaiduMap"))
        assertNull(dashboardForceStopCommand(""))
        assertNull(dashboardForceStopCommand("com.autonavi.minimap; rm -rf /"))
        assertNull(dashboardForceStopCommand("com.baidu.BaiduMap/Main"))
    }
}
