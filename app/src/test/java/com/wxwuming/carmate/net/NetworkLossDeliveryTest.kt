/** 确定性回放网络失效提交与后继绑定交错，验证锁外旧资源收尾不会误伤恢复或新请求。 */
package com.wxwuming.carmate.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 网络回调归属与两阶段处理的并发回归；无构造入参，不依赖Android网络服务或接收端身份。 */
class NetworkLossDeliveryTest {
    /** A的快速提交阻塞B换代，A的锁外延迟收尾只关闭A。无入参、无返回值。 */
    @Test
    fun successorCannotBindBetweenLossValidationAndStateCommit() {
        for (receiver in RECEIVER_CASES) {
            val binding = binding()
            val owner = Request(receiver)
            val successor = Request("successor")
            val oldNetwork = Any()
            val newNetwork = Any()
            val oldClient = Client()
            val newClient = Client()
            var currentClient = oldClient
            var capturedClient: Client? = null
            var phase = "connected-a"
            val enteredCommit = CountDownLatch(1)
            val finishCommit = CountDownLatch(1)
            val successorStarted = CountDownLatch(1)
            val successorBound = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(WORKERS)
            binding.replaceRequest(owner)
            assertTrue(binding.bind(owner, oldNetwork))
            val effects =
                NetworkLossEffects(
                    commit = {
                        assertTrue(Thread.holdsLock(binding))
                        capturedClient = currentClient.also { it.cancelled = true }
                        enteredCommit.countDown()
                        assertTrue(finishCommit.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                        phase = "lost-a"
                    },
                    afterCommit = { stillLost ->
                        assertFalse(Thread.holdsLock(binding))
                        requireNotNull(capturedClient).closed = true
                        if (stillLost()) phase = "lost-a-hint"
                    },
                )
            try {
                val loss = executor.submit<NetworkBindingStamp?> { binding.dispatchLost(owner, oldNetwork, effects.commit) }
                assertTrue(enteredCommit.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                val replacement =
                    executor.submit {
                        successorStarted.countDown()
                        binding.replaceRequest(successor)
                        assertTrue(binding.bind(successor, newNetwork))
                        currentClient = newClient
                        phase = "connected-b"
                        successorBound.countDown()
                    }
                assertTrue(successorStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertFalse("${owner.receiver}: 后继不能越过A的状态提交", successorBound.await(BLOCK_CHECK_MS, TimeUnit.MILLISECONDS))
                finishCommit.countDown()
                val stamp = requireNotNull(loss.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                replacement.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                effects.afterCommit { binding.stillLost(stamp) }
                assertTrue(oldClient.cancelled)
                assertTrue(oldClient.closed)
                assertFalse(newClient.cancelled)
                assertFalse(newClient.closed)
                assertSame(newClient, currentClient)
                assertSame(newNetwork, binding.current())
                assertEquals("connected-b", phase)
            } finally {
                finishCommit.countDown()
                executor.shutdownNow()
                assertTrue(executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            }
        }
    }

    /** 未知/奔驰/其他品牌的过期请求与无关网络均不能清后继状态，正常重复可用不换代。无入参、无返回值。 */
    @Test
    fun retiredOrUnrelatedLossDoesNotDeliverEffectsForAnyReceiverIdentity() {
        for (receiver in RECEIVER_CASES) {
            val binding = binding()
            val oldOwner = Request(receiver)
            val nextOwner = Request(receiver)
            val oldNetwork = Any()
            val nextNetwork = Any()
            binding.replaceRequest(oldOwner)
            binding.bind(oldOwner, oldNetwork)
            binding.replaceRequest(nextOwner)
            val before = requireNotNull(binding.bindAndSnapshot(nextOwner, nextNetwork))
            assertNull(binding.dispatchLost(oldOwner, oldNetwork) { error("旧请求不应提交") })
            assertNull(binding.dispatchLost(oldOwner, nextNetwork) { error("旧请求不能清新网") })
            assertNull(binding.dispatchLost(nextOwner, oldNetwork) { error("其他网络不应提交") })
            assertSame(nextNetwork, binding.current())
            assertEquals(before, binding.bindAndSnapshot(nextOwner, nextNetwork))
            assertEquals(before, binding.snapshot())
        }
    }

    /** 失效只交付一次；同句柄恢复必须换绑定代次，并使旧提示失效。无入参、无返回值。 */
    @Test
    fun recoveryWithSameNetworkHandleInvalidatesDeferredLoss() {
        val binding = binding()
        val owner = Request(null)
        val network = Any()
        binding.replaceRequest(owner, "projection")
        val before = requireNotNull(binding.bindAndSnapshot(owner, network))
        var commits = 0
        val loss = requireNotNull(binding.dispatchLost(owner, network) { commits++ })
        assertFalse(loss.bound)
        assertTrue(binding.stillLost(loss))
        assertNull(binding.dispatchLost(owner, network) { error("重复失效不应提交") })
        val restored = requireNotNull(binding.bindAndSnapshot(owner, network))
        assertEquals(before.requestId, restored.requestId)
        assertTrue(restored.bindingId > before.bindingId)
        assertTrue(restored.bound)
        assertFalse(binding.stillLost(loss))
        assertEquals(1, commits)
    }

    /** 用户释放请求后，旧提示和迟到网络不能重启该请求。无入参、无返回值。 */
    @Test
    fun explicitReleaseInvalidatesPendingLossEffectsAndLateAvailability() {
        val binding = binding()
        val owner = Request("Volkswagen")
        val network = Any()
        binding.replaceRequest(owner)
        binding.bind(owner, network)
        val loss = requireNotNull(binding.dispatchLost(owner, network) {})
        binding.replaceRequest(null)
        assertFalse(binding.stillLost(loss))
        assertNull(binding.dispatchLost(owner, network) { error("退役请求不能交付") })
        assertNull(binding.bindAndSnapshot(owner, network))
        assertNull(binding.current())
    }

    /** 主动可用性检查先发现失效时，真实onLost仍须原子交付一次。无入参、无返回值。 */
    @Test
    fun proactiveInvalidationStillCommitsOneAcceptedLoss() {
        var live = true
        val binding = NetworkBinding<Any, Request>({ true }, { live }, { _, _ -> })
        val owner = Request("Mercedes-Benz")
        val network = Any()
        binding.replaceRequest(owner)
        binding.bind(owner, network)
        live = false
        assertNull(binding.current())
        var commits = 0
        assertNotNull(binding.dispatchLost(owner, network) { commits++ })
        assertNull(binding.dispatchLost(owner, network) { commits++ })
        assertEquals(1, commits)
    }

    /** 锁外处理可立即发起后继请求，不持绑定锁阻塞其他线程。无入参、无返回值。 */
    @Test
    fun deferredWorkCanWaitForAnotherThreadToBind() {
        val binding = binding()
        val owner = Request(null)
        val network = Any()
        val next = Request("other")
        binding.replaceRequest(owner)
        binding.bind(owner, network)
        val executor = Executors.newSingleThreadExecutor()
        val effects =
            NetworkLossEffects(
                commit = { assertTrue(Thread.holdsLock(binding)) },
                afterCommit = { stillLost ->
                    assertTrue(stillLost())
                    executor
                        .submit {
                            binding.replaceRequest(next)
                            assertTrue(binding.bind(next, network))
                        }.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    assertFalse(stillLost())
                },
            )
        try {
            val stamp = requireNotNull(binding.dispatchLost(owner, network, effects.commit))
            effects.afterCommit { binding.stillLost(stamp) }
        } finally {
            executor.shutdownNow()
            assertTrue(executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        }
    }

    /** 发现主动退役必须带真实旧代次，在锁外注销；注销期间后继换代不污染旧日志。无入参、无返回值。 */
    @Test
    fun discoveryRetirementReportsItsCapturedOwnerBeforeSuccessorReplacement() {
        val owner = Request(null)
        val successor = Request("Volkswagen")
        val network = Any()
        var releasedOwner: Request? = null
        var releasedStamp: NetworkBindingStamp? = null
        lateinit var binding: NetworkBinding<Any, Request>
        binding =
            NetworkBinding({ true }, { true }, { retired, stamp ->
                assertFalse(Thread.holdsLock(binding))
                releasedOwner = retired
                binding.replaceRequest(successor)
                assertTrue(binding.bind(successor, network))
                releasedStamp = stamp
            })
        binding.replaceRequest(owner, "projection")
        binding.bind(owner, network)
        val lease = binding.discoveryLease()
        val loss = requireNotNull(binding.dispatchLost(owner, network) {})
        assertTrue(lease.retireIfLost())
        assertSame(owner, releasedOwner)
        assertEquals(loss, releasedStamp)
        assertTrue(binding.snapshot().requestId > requireNotNull(releasedStamp).requestId)
        assertFalse(binding.bind(owner, network))
        assertSame(network, binding.current())
        assertFalse(lease.retireIfLost())
    }

    /** 原子替换返回确切旧请求及快照；空槽没有待注销owner。无入参、无返回值。 */
    @Test
    fun replacementSnapshotDoesNotBecomeTheSuccessorStateDuringDeferredUnregistration() {
        val binding = binding()
        val owner = Request("Mercedes-Benz")
        val successor = Request(null)
        val network = Any()
        assertNull(binding.replaceAndSnapshot(owner).previousRequest)
        val before = requireNotNull(binding.bindAndSnapshot(owner, network))
        val change = binding.replaceAndSnapshot(successor)
        binding.bind(successor, network)
        binding.replaceRequest(Request("Volkswagen"))
        assertSame(owner, change.previousRequest)
        assertEquals(before, change.previousStamp)
        assertTrue(change.currentStamp.requestId > before.requestId)
        assertFalse(change.currentStamp.bound)
        assertTrue(binding.snapshot().requestId > change.currentStamp.requestId)
        binding.replaceRequest(null)
        assertNull(binding.replaceAndSnapshot(null).previousRequest)
    }

    /** 创建只保存绑定状态的测试槽。无入参；@return 不调用Android的网络绑定容器。 */
    private fun binding(): NetworkBinding<Any, Request> = NetworkBinding({ true }, { true }, { _, _ -> })

    /**
     * 用不同身份输入证明绑定归属决策不读取接收端品牌。
     * @constructor 保存测试身份。
     * @param receiver 接收端品牌，null代表未知。
     */
    private class Request(
        /** 测试标签，不参与NetworkBinding决策。 */
        val receiver: String?,
    )

    /** 无构造入参的可关闭资源替身；验证延迟关闭的对象身份。 */
    private class Client {
        /** 快速提交设置的取消状态。 */
        var cancelled = false

        /** 锁外收尾设置的关闭状态。 */
        var closed = false
    }

    /** 只控制测试同步窗口的常量，不参与生产超时。 */
    private companion object {
        /** 两个线程分别执行失效提交和后继绑定。 */
        const val WORKERS = 2

        /** latch/future等待上限，单位秒，防止回归死锁挂住测试。 */
        const val TIMEOUT_SECONDS = 5L

        /** 验证后继仍阻塞的短观察窗口，单位毫秒。 */
        const val BLOCK_CHECK_MS = 100L

        /** 未知、报告中的品牌和另一品牌使用同一回放。 */
        val RECEIVER_CASES = listOf(null, "Mercedes-Benz", "Volkswagen")
    }
}
