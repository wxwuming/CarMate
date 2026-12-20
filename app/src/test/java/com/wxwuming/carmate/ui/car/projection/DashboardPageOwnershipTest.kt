/** 验证 Activity 替换后旧纹理/旧页面的清理不能改变新页面输入或回调。 */
package com.wxwuming.carmate.ui.car.projection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页面共享状态的所有者竞争回归。 */
class DashboardPageOwnershipTest {
    /** 新页面已发布区域后，旧纹理销毁和旧页面清理不清除新区域，无入参、无返回值。 */
    @Test
    fun aLateOldTextureCleanupCannotClearTheReplacementInputRegion() {
        val regions = DashboardPageOwnership<String>()
        val oldPage = Any()
        val replacement = Any()
        regions.claim(oldPage, "old_bounds")
        regions.claim(replacement)
        assertTrue(regions.update(replacement, "new_bounds"))
        assertFalse(regions.update(oldPage, null))
        assertFalse(regions.release(oldPage))
        assertEquals("new_bounds", regions.value)
        assertFalse(regions.owns(oldPage))
        assertTrue(regions.owns(replacement))
    }

    /** 当前页面可以暂停及恢复自身输入，不影响所有权，无入参、无返回值。 */
    @Test
    fun theCurrentPageCanPauseAndResumeItsOwnInput() {
        val regions = DashboardPageOwnership<String>()
        val page = Any()
        regions.claim(page, "bounds")
        assertTrue(regions.update(page, null))
        assertNull(regions.value)
        assertTrue(regions.owns(page))
        assertTrue(regions.update(page, "resized_bounds"))
        assertEquals("resized_bounds", regions.value)
    }

    /** 当前页面退出或投影终结后，迟到更新不会重新获得所有权，无入参、无返回值。 */
    @Test
    fun releasedOrClosedPagesCannotRepublishState() {
        val regions = DashboardPageOwnership<String>()
        val page = Any()
        regions.claim(page, "bounds")
        assertTrue(regions.release(page))
        assertFalse(regions.update(page, "late"))
        regions.claim(page, "again")
        regions.clear()
        assertFalse(regions.update(page, "late_after_close"))
        assertNull(regions.value)
    }
}
