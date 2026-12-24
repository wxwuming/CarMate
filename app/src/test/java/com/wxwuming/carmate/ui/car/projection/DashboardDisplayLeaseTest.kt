/** 回归应用屏在纹理重建、失败和迟到回调下的真实资源生命周期，不依赖 Android 静态桩。 */
package com.wxwuming.carmate.ui.car.projection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证会话显示屏不会因正常视图重建而迁移地图任务。 */
class DashboardDisplayLeaseTest {
    /** 未知及不同品牌接收端均保留同一地图显示屏；正常重复绑定不额外创建，无入参、无返回值。 */
    @Test
    fun temporaryViewRecreationPreservesTasksAcrossReceiverIdentities() {
        for (receiver in listOf("unknown", "Mercedes-Benz", "Volkswagen")) {
            val port = FakePort()
            val lease = DashboardDisplayLease(port)
            val first = Any()
            val replacement = Any()
            val display = lease.attach(first, INITIAL_SIZE)
            lease.attach(first, INITIAL_SIZE)
            assertTrue(receiver, lease.retire(first))
            assertEquals(receiver, display.id, lease.current?.id)
            assertEquals(receiver, 0, port.releasedDisplays.size)
            assertNull(lease.target)
            assertSame(replacement, lease.attach(replacement, INITIAL_SIZE).let { lease.target })
            assertEquals(receiver, display.id, lease.current?.id)
            assertEquals(receiver, 1, port.created)
            assertEquals(receiver, listOf(first), port.disposed)
        }
    }

    /** 新纹理先绑定时，旧纹理迟到销毁不能解绑新 Surface，无入参、无返回值。 */
    @Test
    fun lateOldTextureDestructionCannotDetachReplacement() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val first = Any()
        val replacement = Any()
        lease.attach(first, INITIAL_SIZE)
        lease.attach(replacement, INITIAL_SIZE)
        val bindings = port.bindings.size
        assertFalse(lease.retire(first))
        assertSame(replacement, lease.target)
        assertSame(replacement, port.bound)
        assertEquals(bindings, port.bindings.size)
        assertEquals(listOf(first), port.disposed)
        assertFalse(lease.retire(first))
        assertEquals(listOf(first), port.disposed)
    }

    /** 尺寸变化只调整原显示屏，重复尺寸通知与旧纹理通知没有副作用，无入参、无返回值。 */
    @Test
    fun resizingKeepsTaskIdentityAndIgnoresStaleTargets() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val texture = Any()
        val display = lease.attach(texture, INITIAL_SIZE)
        assertTrue(lease.resize(texture, RESIZED_SIZE))
        assertEquals(display.id, lease.current?.id)
        assertEquals(RESIZED_SIZE, lease.current?.size)
        assertTrue(lease.resize(texture, RESIZED_SIZE))
        assertFalse(lease.resize(Any(), INITIAL_SIZE))
        assertEquals(listOf(RESIZED_SIZE), port.resizes)
        assertEquals(1, port.created)
        assertTrue(port.releasedDisplays.isEmpty())
    }

    /** 新纹理重绑同时调整尺寸也保留原屏幕，无入参、无返回值。 */
    @Test
    fun rebindWithNewDimensionsDoesNotRecreateDisplay() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val first = Any()
        val replacement = Any()
        val display = lease.attach(first, INITIAL_SIZE)
        lease.retire(first)
        val rebound = lease.attach(replacement, RESIZED_SIZE)
        assertEquals(display.id, rebound.id)
        assertEquals(RESIZED_SIZE, rebound.size)
        assertSame(replacement, port.bound)
        assertEquals(1, port.created)
    }

    /** 重绑失败显式抛错，原任务、Surface 和显示屏身份保留，无入参、无返回值。 */
    @Test
    fun failedBindingNeverReleasesTheExistingNavigationTask() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val first = Any()
        val replacement = Any()
        val display = lease.attach(first, INITIAL_SIZE)
        port.bindSucceeds = false
        assertThrows(IllegalStateException::class.java) { lease.attach(replacement, INITIAL_SIZE) }
        assertSame(first, lease.target)
        assertSame(first, port.bound)
        assertEquals(display.id, lease.current?.id)
        assertTrue(port.releasedDisplays.isEmpty())
        assertTrue(port.disposed.isEmpty())
        port.bindSucceeds = true
        lease.attach(replacement, INITIAL_SIZE)
        assertSame(replacement, lease.target)
    }

    /** 解绑失败时不能释放还在使用的纹理，替换成功后再释放，无入参、无返回值。 */
    @Test
    fun failedDetachDefersTextureReleaseUntilAReplacementIsBound() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val first = Any()
        val replacement = Any()
        lease.attach(first, INITIAL_SIZE)
        port.bindSucceeds = false
        assertThrows(IllegalStateException::class.java) { lease.retire(first) }
        assertSame(first, lease.target)
        assertTrue(port.disposed.isEmpty())
        port.bindSucceeds = true
        lease.attach(replacement, INITIAL_SIZE)
        assertSame(replacement, port.bound)
        assertEquals(listOf(first), port.disposed)
        assertTrue(port.releasedDisplays.isEmpty())
    }

    /** 尺寸调整失败保留旧配置且不改建显示屏，无入参、无返回值。 */
    @Test
    fun failedResizePreservesTheLastSuccessfulConfiguration() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val texture = Any()
        val display = lease.attach(texture, INITIAL_SIZE)
        port.resizeSucceeds = false
        assertThrows(IllegalStateException::class.java) { lease.resize(texture, RESIZED_SIZE) }
        assertSame(display, lease.current)
        assertSame(texture, lease.target)
        assertEquals(INITIAL_SIZE, port.size)
        assertEquals(1, port.created)
        assertTrue(port.releasedDisplays.isEmpty())
    }

    /** 最终关闭仅释放一次屏幕，迟到尺寸/纹理通知不能创建新屏，无入参、无返回值。 */
    @Test
    fun finalCloseAndLateCallbacksAreIdempotent() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val texture = Any()
        val display = lease.attach(texture, INITIAL_SIZE)
        lease.close()
        lease.close()
        assertFalse(lease.resize(texture, RESIZED_SIZE))
        assertFalse(lease.retire(texture))
        assertFalse(lease.retire(texture))
        assertThrows(IllegalStateException::class.java) { lease.attach(Any(), INITIAL_SIZE) }
        assertNull(lease.current)
        assertNull(lease.target)
        assertEquals(listOf(display.id), port.releasedDisplays)
        assertEquals(listOf(texture), port.disposed)
        assertEquals(1, port.created)
    }

    /** 最终关闭可清理先前解绑失败的纹理，无入参、无返回值。 */
    @Test
    fun closeCleansUpADeferredFailedDetach() {
        val port = FakePort()
        val lease = DashboardDisplayLease(port)
        val texture = Any()
        lease.attach(texture, INITIAL_SIZE)
        port.bindSucceeds = false
        assertThrows(IllegalStateException::class.java) { lease.retire(texture) }
        lease.close()
        lease.retire(texture)
        assertEquals(listOf(texture), port.disposed)
        assertEquals(1, port.releasedDisplays.size)
    }

    /** 非法尺寸在进入底层显示操作前显式暴露，无入参、无返回值。 */
    @Test
    fun invalidDimensionsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { DashboardDisplaySize(0, INITIAL_SIZE.height, INITIAL_SIZE.dpi) }
        assertThrows(IllegalArgumentException::class.java) { DashboardDisplaySize(INITIAL_SIZE.width, 0, INITIAL_SIZE.dpi) }
        assertThrows(IllegalArgumentException::class.java) { DashboardDisplaySize(INITIAL_SIZE.width, INITIAL_SIZE.height, 0) }
    }

    /**
     * 记录显示资源操作的内存实现，模拟 Surface 是否仍被当前屏幕引用。
     * @constructor 创建一个尚未分配应用屏的测试端口，无入参。
     */
    private class FakePort : DashboardDisplayPort<Any> {
        /** 成功创建的显示屏数量。 */
        var created = 0

        /** 当前绑定的目标。 */
        var bound: Any? = null

        /** 当前生效的配置。 */
        var size: DashboardDisplaySize? = null

        /** 是否允许绑定或解绑。 */
        var bindSucceeds = true

        /** 是否允许原地尺寸调整。 */
        var resizeSucceeds = true

        /** 绑定操作记录，包含临时解绑。 */
        val bindings = mutableListOf<Any?>()

        /** 成功的尺寸调整记录。 */
        val resizes = mutableListOf<DashboardDisplaySize>()

        /** 已最终销毁的显示屏。 */
        val releasedDisplays = mutableListOf<Int>()

        /** 已安全释放的目标。 */
        val disposed = mutableListOf<Any>()

        /**
         * 创建测试显示屏。
         * @param target 初始目标。
         * @param size 初始配置。
         * @return 固定的有效显示屏 ID。
         */
        override fun create(
            target: Any,
            size: DashboardDisplaySize,
        ): Int {
            created++
            bound = target
            this.size = size
            return DISPLAY_ID
        }

        /**
         * 模拟原地调整，不改变任务的显示屏身份。
         * @param id 要调整的显示屏。
         * @param target 当前目标。
         * @param size 新配置。
         * @return 测试开关是否允许调整。
         */
        override fun resize(
            id: Int,
            target: Any?,
            size: DashboardDisplaySize,
        ): Boolean {
            assertEquals(DISPLAY_ID, id)
            assertSame(bound, target)
            if (!resizeSucceeds) return false
            this.size = size
            resizes += size
            return true
        }

        /**
         * 仅成功后替换目标。
         * @param id 已有显示屏。
         * @param target 新目标或临时解绑。
         * @param size 当前配置。
         * @return 测试开关是否允许绑定。
         */
        override fun bind(
            id: Int,
            target: Any?,
            size: DashboardDisplaySize,
        ): Boolean {
            assertEquals(DISPLAY_ID, id)
            assertEquals(this.size, size)
            bindings += target
            if (bindSucceeds) bound = target
            return bindSucceeds
        }

        /**
         * 模拟显示屏最终移除。
         * @param id 本会话屏幕。
         * @return 始终成功。
         */
        override fun release(id: Int): Boolean {
            releasedDisplays += id
            bound = null
            return true
        }

        /**
         * 记录不再被显示屏引用的纹理释放。
         * @param target 要释放的目标。
         * @return 无返回值。
         */
        override fun disposeTarget(target: Any) {
            assertTrue("A bound target must not be disposed", bound !== target)
            disposed += target
        }
    }

    private companion object {
        /** 测试中的应用屏 ID，不对应真实设备。 */
        const val DISPLAY_ID = 42

        /** 初始地图内容区像素尺寸与密度。 */
        val INITIAL_SIZE = DashboardDisplaySize(1173, 688, 196)

        /** 模拟窗口缩小后的内容区像素尺寸与密度。 */
        val RESIZED_SIZE = DashboardDisplaySize(1079, 600, 171)
    }
}
