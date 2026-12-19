package com.wxwuming.carmate.settings

import android.content.SharedPreferences
import com.wxwuming.carmate.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardPrefsTest {
    private class MemoryPrefs : SharedPreferences {
        private val values = LinkedHashMap<String, Any?>()
        var commitCount = 0

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(values)

        override fun getString(
            key: String?,
            defValue: String?,
        ): String? = (values[key] as? String) ?: defValue

        override fun getStringSet(
            key: String?,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? = defValues

        override fun getInt(
            key: String?,
            defValue: Int,
        ): Int = (values[key] as? Int) ?: defValue

        override fun getLong(
            key: String?,
            defValue: Long,
        ): Long = (values[key] as? Long) ?: defValue

        override fun getFloat(
            key: String?,
            defValue: Float,
        ): Float = (values[key] as? Float) ?: defValue

        override fun getBoolean(
            key: String?,
            defValue: Boolean,
        ): Boolean = (values[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor =
            object : SharedPreferences.Editor {
                private val pending = LinkedHashMap<String, Any?>()
                private val removed = LinkedHashSet<String>()
                private var cleared = false

                override fun putString(
                    key: String?,
                    value: String?,
                ) = apply { if (key != null) pending[key] = value }

                override fun putStringSet(
                    key: String?,
                    values: MutableSet<String>?,
                ) = apply { if (key != null) pending[key] = values }

                override fun putInt(
                    key: String?,
                    value: Int,
                ) = apply { if (key != null) pending[key] = value }

                override fun putLong(
                    key: String?,
                    value: Long,
                ) = apply { if (key != null) pending[key] = value }

                override fun putFloat(
                    key: String?,
                    value: Float,
                ) = apply { if (key != null) pending[key] = value }

                override fun putBoolean(
                    key: String?,
                    value: Boolean,
                ) = apply { if (key != null) pending[key] = value }

                override fun remove(key: String?) = apply { if (key != null) removed += key }

                override fun clear() = apply { cleared = true }

                override fun commit(): Boolean {
                    flush()
                    commitCount++
                    return true
                }

                override fun apply() {
                    flush()
                }

                private fun flush() {
                    if (cleared) values.clear()
                    removed.forEach(values::remove)
                    values.putAll(pending)
                }
            }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    @Test
    fun writeSyncCommitsAndSurvivesReconnectAndMigratesLegacyPrefs() {
        val primary = MemoryPrefs()
        val legacy = MemoryPrefs()
        legacy.edit().putString("home_map", "com.baidu.BaiduMap").apply()

        assertEquals("com.baidu.BaiduMap", DashboardPrefs.readWithLegacyFallback(primary, legacy, "home_map"))
        assertEquals("Migrated value is synchronously committed into primary store", 1, primary.commitCount)
        assertEquals("com.baidu.BaiduMap", primary.getString("home_map", null))

        assertTrue(DashboardPrefs.writeSync(primary, "home_map", "com.autonavi.minimap"))
        assertEquals(2, primary.commitCount)
        assertEquals("com.autonavi.minimap", DashboardPrefs.readWithLegacyFallback(primary, legacy, "home_map"))
    }

    @Test
    fun resolveHomeMapPrefersSavedBaiduOverDefaultAmap() {
        val amap = "com.autonavi.minimap"
        val baidu = "com.baidu.BaiduMap"
        val installed = listOf(R.string.car_amap to amap, R.string.car_baidu_map to baidu)

        assertEquals(baidu, DashboardPrefs.resolveHomeMap("com.baidu.BaiduMap", installed) { it })
        assertEquals(amap, DashboardPrefs.resolveHomeMap(null, installed) { it })
        assertEquals(amap, DashboardPrefs.resolveHomeMap("com.uninstalled.map", installed) { it })
        assertEquals(baidu, DashboardPrefs.resolveHomeMap(null, listOf(R.string.car_baidu_map to baidu)) { it })
        assertNull(DashboardPrefs.resolveHomeMap("com.baidu.BaiduMap", emptyList<Pair<Int, String>>()) { it })
    }
}
