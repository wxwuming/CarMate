package com.wxwuming.carmate.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturePrefsLogicTest {
    @Test
    fun defaultAudioModeParsesKnownAndUnknownIds() {
        assertEquals(MediaPrefs.DefaultAudioMode.ASK, MediaPrefs.DefaultAudioMode.fromId(null))
        assertEquals(MediaPrefs.DefaultAudioMode.ASK, MediaPrefs.DefaultAudioMode.fromId("unknown"))
        assertEquals(MediaPrefs.DefaultAudioMode.ASK, MediaPrefs.DefaultAudioMode.fromId("ask"))
        assertEquals(MediaPrefs.DefaultAudioMode.ENABLE, MediaPrefs.DefaultAudioMode.fromId("enable"))
        assertEquals(MediaPrefs.DefaultAudioMode.VIDEO_ONLY, MediaPrefs.DefaultAudioMode.fromId("video_only"))
    }

    @Test
    fun dashboardThemeModeParsesKnownAndUnknownIds() {
        assertEquals(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, DisplayPrefs.DashboardThemeMode.fromId(null))
        assertEquals(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, DisplayPrefs.DashboardThemeMode.fromId("invalid"))
        assertEquals(DisplayPrefs.DashboardThemeMode.FOLLOW_PHONE, DisplayPrefs.DashboardThemeMode.fromId("follow_phone"))
        assertEquals(DisplayPrefs.DashboardThemeMode.LIGHT, DisplayPrefs.DashboardThemeMode.fromId("light"))
        assertEquals(DisplayPrefs.DashboardThemeMode.DARK, DisplayPrefs.DashboardThemeMode.fromId("dark"))
    }

    @Test
    fun resolveDashboardNightModeRespectsAllModes() {
        assertTrue(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, true, false))
        assertFalse(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, false, true))
        assertTrue(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, null, true))
        assertFalse(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_VEHICLE, null, false))

        assertTrue(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_PHONE, false, true))
        assertFalse(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.FOLLOW_PHONE, true, false))

        assertFalse(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.LIGHT, true, true))
        assertTrue(DisplayPrefs.resolveDashboardNightMode(DisplayPrefs.DashboardThemeMode.DARK, false, false))
    }
}
