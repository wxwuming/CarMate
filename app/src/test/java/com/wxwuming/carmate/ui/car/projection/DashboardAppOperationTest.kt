/** 验证排队地图请求被替换、取消或延迟完成时不会继续副作用或重复通知。 */
package com.wxwuming.carmate.ui.car.projection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** 应用启动操作的取消边界和结果交付回归。 */
class DashboardAppOperationTest {
    /** 队列开始前取消，不创建显示屏、不停止地图也不启动应用，无入参、无返回值。 */
    @Test
    fun cancellationBeforeQueueExecutionPreventsAllSideEffects() {
        val active = AtomicBoolean(true)
        val events = mutableListOf<String>()
        val results = mutableListOf<Boolean>()
        val operation = DashboardAppOperation(active::get, results::add)
        val queued = {
            if (operation.proceed()) events += "create_display"
            if (operation.proceed()) events += "stop_previous_map"
            if (operation.proceed()) events += "launch_map"
            operation.complete(true)
        }
        active.set(false)
        queued()
        assertTrue(events.isEmpty())
        assertEquals(listOf(false), results)
    }

    /** 新请求或打开抽屉使旧代次失效，新请求仍可启动，无入参、无返回值。 */
    @Test
    fun replacingAGenerationLeavesOnlyTheNewestRequestRunnable() {
        val generation = AtomicInteger()
        val events = mutableListOf<String>()
        val oldResults = mutableListOf<Boolean>()
        val newResults = mutableListOf<Boolean>()
        val oldGeneration = generation.incrementAndGet()
        val old = DashboardAppOperation({ oldGeneration == generation.get() }, oldResults::add)
        val newestGeneration = generation.incrementAndGet()
        val newest = DashboardAppOperation({ newestGeneration == generation.get() }, newResults::add)
        if (old.proceed()) events += "old_map"
        if (newest.proceed()) events += "new_map"
        old.complete(true)
        newest.complete(true)
        assertEquals(listOf("new_map"), events)
        assertEquals(listOf(false), oldResults)
        assertEquals(listOf(true), newResults)
    }

    /** 底层动作之间取消时，后续动作不执行，无入参、无返回值。 */
    @Test
    fun cancellationBetweenDisplayPreparationAndLaunchStopsTheRemainingWork() {
        val active = AtomicBoolean(true)
        val results = mutableListOf<Boolean>()
        val operation = DashboardAppOperation(active::get, results::add)
        assertTrue(operation.proceed())
        active.set(false)
        assertFalse(operation.proceed())
        operation.complete(true)
        assertEquals(listOf(false), results)
    }

    /** 地图检查完成前已退出页面，迟到成功不能关闭新抽屉，无入参、无返回值。 */
    @Test
    fun aLateSuccessAfterCancellationIsDeliveredAsCancelled() {
        val active = AtomicBoolean(true)
        var drawerVisible = true
        val results = mutableListOf<Boolean>()
        val operation =
            DashboardAppOperation(active::get) { success ->
                results += success
                if (success) drawerVisible = false
            }
        assertTrue(operation.proceed())
        active.set(false)
        operation.complete(true)
        operation.complete(false)
        assertTrue(drawerVisible)
        assertEquals(listOf(false), results)
    }

    /** 已完成的请求不会因后续轮询再次继续或通知，无入参、无返回值。 */
    @Test
    fun successfulCompletionEndsFurtherChecks() {
        val results = mutableListOf<Boolean>()
        val operation = DashboardAppOperation({ true }, results::add)
        operation.complete(true)
        assertFalse(operation.proceed())
        operation.complete(false)
        assertEquals(listOf(true), results)
    }

    /** 并行关闭与完成最多交付一次，无入参、无返回值。 */
    @Test
    fun concurrentCompletionIsDeliveredOnlyOnce() {
        val delivered = AtomicInteger()
        val ready = CountDownLatch(COMPLETING_THREADS)
        val release = CountDownLatch(1)
        val operation = DashboardAppOperation({ true }) { delivered.incrementAndGet() }
        val workers =
            List(COMPLETING_THREADS) {
                Thread {
                    ready.countDown()
                    check(release.await(WAIT_SECONDS, TimeUnit.SECONDS))
                    operation.complete(true)
                }.apply { start() }
            }
        assertTrue(ready.await(WAIT_SECONDS, TimeUnit.SECONDS))
        release.countDown()
        workers.forEach { it.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS)) }
        assertTrue(workers.none { it.isAlive })
        assertEquals(1, delivered.get())
    }

    private companion object {
        /** 同时争用完成通知的线程数量。 */
        const val COMPLETING_THREADS = 2

        /** 防止并发回归无限等待的超时，单位秒。 */
        const val WAIT_SECONDS = 2L
    }
}
