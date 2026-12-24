/** 用真实请求租约验证一次性现有 Wi-Fi 确认、取消及网络替换，不依赖 Android 网络服务。 */
package com.wxwuming.carmate.net.recovery

import com.wxwuming.carmate.R
import com.wxwuming.carmate.WifiNetworkToken
import com.wxwuming.carmate.net.CarWifiDialogPrompt
import com.wxwuming.carmate.net.NetworkBinding
import com.wxwuming.carmate.net.WifiDiscoveryLease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** 同一行为矩阵覆盖未知、原报告及其他品牌的目标名。@constructor 创建回归集合，无入参、无显式返回值。 */
class CarWifiDiscoveryRecoveryTest {
    /** 无实睡眠的恢复夹具。@constructor 建立已失去专属网络的请求，无显式返回值。@param hotspot 车机热点名。 */
    private class Harness(
        /** 本轮接收端明确提供的目标名称。 */
        val hotspot: String = DEFAULT_HOTSPOT,
    ) {
        /** 与其他绑定操作共用的监视器。 */
        val lock = Any()

        /** 本轮目标或作用域是否已失效。 */
        var cancelled = false

        /** 当前网络偏好是否仍为手机流量。 */
        var phoneMode = true

        /** 本轮是否仍使用同一个连接器。 */
        var currentLink = true

        /** 系统已经连接的 Wi-Fi 句柄；null 表示没有现有网络。 */
        var activeNetwork: String? = SYSTEM_NETWORK

        /** 可读系统热点名称；null 对应未授予定位的报告环境。 */
        var readableSsid: String? = null

        /** 下一次选择，true 采用现有网络，false 重试专属，null 关闭。 */
        var answer: Boolean? = true

        /** 弹窗中可注入网络变化，参数用于检查本次询问是否已过期。 */
        var duringChoice: ((() -> Boolean) -> Unit)? = null

        /** 绑定捕获租约后可注入真实请求替换。 */
        var afterBind: (() -> Unit)? = null

        /** 可取消等待期间注入原请求恢复。 */
        var duringWait: (() -> Unit)? = null

        /** 撤回旧系统请求时注入Wi-Fi切换，覆盖跨系统调用的确认失效。 */
        var duringRetirement: (() -> Unit)? = null

        /** 记录实际展示的选择文案。 */
        val prompts = mutableListOf<CarWifiDialogPrompt>()

        /** 记录恢复过程的无载荷日志。 */
        val logs = mutableListOf<String>()

        /** 采用现有网络的次数。 */
        var binds = 0

        /** 重新申请专属网络的次数。 */
        var privateRetries = 0

        /** 发布有效恢复结果的次数。 */
        var joined = 0

        /** 最近一次精确绑定的请求所有者。 */
        var adoptedOwner: Any? = null

        /** 最近一次绑定操作捕获的租约。 */
        var adoptedLease: WifiDiscoveryLease? = null

        /** 使用生产绑定管理器核对 owner 身份和网络失效。 */
        val binding = NetworkBinding<String, Any>({ true }, { true }, { duringRetirement?.invoke() })

        /** 原专属请求的唯一所有者。 */
        val originalOwner = Any()

        /** 发现开始时捕获、随后中断的专属租约。 */
        val originalLease = createInterruptedLease()

        /** 只接入中性端口的实际恢复组件。 */
        val recovery =
            CarWifiDiscoveryRecovery(
                bindingLock = lock,
                cancelled = { cancelled || !phoneMode || !currentLink },
                currentNetwork = ::currentNetwork,
                boundNetwork = binding::current,
                readSsid = { readableSsid },
                captureToken = { WifiNetworkToken(currentNetwork(), readableSsid).takeIf { it.hasIdentity } },
                matchesToken = { token, network, ssid -> token.matches(network, ssid) },
                choose = { prompt, expired ->
                    assertFalse("等待用户不能持有网络清理锁", Thread.holdsLock(lock))
                    prompts += prompt
                    duringChoice?.invoke(expired)
                    answer
                },
                text = { id, _ -> id.toString() },
                bindCurrent = { network, stopped ->
                    assertTrue("绑定前核对和原请求撤回必须串行化", Thread.holdsLock(lock))
                    assertFalse("合法替换后不能继续把旧 owner 作为取消条件", stopped())
                    binds++
                    val owner = Any()
                    adoptedOwner = owner
                    binding.replaceRequest(owner)
                    assertTrue(binding.bind(owner, network))
                    val lease = binding.discoveryLease()
                    adoptedLease = lease
                    afterBind?.invoke()
                    assertFalse("释放旧请求本身不能取消合法的新绑定", stopped())
                    lease
                },
                retryPrivate = {
                    assertTrue(Thread.holdsLock(lock))
                    privateRetries++
                    val owner = Any()
                    binding.replaceRequest(owner, hotspot)
                    assertTrue(binding.bind(owner, PRIVATE_NETWORK))
                    binding.discoveryLease()
                },
                markJoined = { joined++ },
                log = logs::add,
            )

        /** 建立本轮失效租约。无入参。@return 丢网前捕获的真实专属请求快照。 */
        private fun createInterruptedLease(): WifiDiscoveryLease {
            binding.replaceRequest(originalOwner, hotspot)
            assertTrue(binding.bind(originalOwner, PRIVATE_NETWORK))
            val lease = binding.discoveryLease()
            assertTrue(binding.lost(originalOwner, PRIVATE_NETWORK))
            return lease
        }

        /** 查询绑定优先的当前 Wi-Fi。无入参。@return 有效绑定或系统已连接句柄。 */
        private fun currentNetwork(): String? = binding.current() ?: activeNetwork

        /**
         * 使用可控等待执行恢复。
         * @param lease 本次发现的确切租约。
         * @param ssid 本轮车机目标名称。
         * @return 有效恢复结果，失败时为 null。
         */
        fun recover(
            lease: WifiDiscoveryLease = originalLease,
            ssid: String = hotspot,
        ): WifiDiscoveryLease? =
            recovery.recover(lease, ssid) {
                duringWait?.invoke()
                !cancelled
            }
    }

    /** 明确同意可跨接收端名称采用同一行为路径。无入参，无返回值。 */
    @Test
    fun confirmedExistingNetworkWorksAcrossReceiverNames() {
        for (receiver in listOf("unknown", "Mercedes-Benz", "Volkswagen")) {
            val h = Harness("car-$receiver")
            val restored = h.recover()
            assertNotNull(receiver, restored)
            assertSame(h.adoptedLease, restored)
            assertTrue(restored!!.ownsRequest())
            assertFalse(restored.interrupted())
            assertFalse(restored.isPrivateFor(h.hotspot))
            assertEquals(SYSTEM_NETWORK, h.binding.current())
            assertEquals(1, h.binds)
            assertEquals(0, h.privateRetries)
            assertEquals(1, h.joined)
            assertTrue(h.phoneMode)
            assertTrue(h.logs.any { it.contains("用户确认本次采用现有车机 Wi-Fi") })
        }
    }

    /** 可读匹配名称与不可读名称均要求本次确认。无入参，无返回值。 */
    @Test
    fun readableAndUnreadableTargetsRequireCurrentConfirmation() {
        for (ssid in listOf(null, DEFAULT_HOTSPOT)) {
            val h = Harness()
            h.readableSsid = ssid
            assertNotNull(h.recover())
            assertEquals(R.string.sc_discovery_use_current.toString(), h.prompts.single().positive)
        }
    }

    /** 选择专属重试不采用系统现有 Wi-Fi。无入参，无返回值。 */
    @Test
    fun retryChoicePreservesPrivatePath() {
        val h = Harness()
        h.answer = false
        val restored = h.recover()
        assertTrue(restored!!.isPrivateFor(h.hotspot))
        assertEquals(0, h.binds)
        assertEquals(1, h.privateRetries)
        assertEquals(PRIVATE_NETWORK, h.binding.current())
    }

    /** 关闭确认框不产生绑定或重试。无入参，无返回值。 */
    @Test
    fun dismissedChoiceLeavesOriginalRequestAlone() {
        val h = Harness()
        h.answer = null
        assertNull(h.recover())
        assertEquals(0, h.binds + h.privateRetries)
        assertTrue(h.originalLease.ownsRequest())
        assertEquals(0, h.joined)
    }

    /** 反向名称证据不能被用户确认覆盖。无入参，无返回值。 */
    @Test
    fun differentReadableSsidOnlyOffersPrivateRetry() {
        val h = Harness()
        h.readableSsid = OTHER_NETWORK
        h.answer = false
        assertNull(h.recover())
        assertEquals(R.string.sc_retry.toString(), h.prompts.single().positive)
        assertEquals(0, h.binds + h.privateRetries)
    }

    /** 无现有网络时保留原有的专属重试确认。无入参，无返回值。 */
    @Test
    fun absentCurrentNetworkRetainsPrivateRetry() {
        val h = Harness()
        h.activeNetwork = null
        assertTrue(h.recover()!!.isPrivateFor(h.hotspot))
        assertEquals(R.string.sc_retry.toString(), h.prompts.single().positive)
        assertEquals(0, h.binds)
        assertEquals(1, h.privateRetries)
    }

    /** 弹窗期间换句柄、失网或名称变为其他热点均拒绝采用。无入参，无返回值。 */
    @Test
    fun networkOrSsidChangesDuringChoiceRejectAdoption() {
        val changes: List<(Harness) -> Unit> =
            listOf({ it.activeNetwork = OTHER_NETWORK }, { it.activeNetwork = null }, { it.readableSsid = OTHER_NETWORK })
        for (change in changes) {
            val h = Harness()
            h.duringChoice = { change(h) }
            assertNull(h.recover())
            assertEquals(0, h.binds + h.privateRetries)
            assertTrue(h.originalLease.ownsRequest())
        }
    }

    /** 等待绑定锁期间换网不能把已确认的旧句柄套到新网络。无入参，无返回值。 */
    @Test
    fun networkChangeWhileWaitingForBindingLockRejectsConfirmation() {
        val h = Harness()
        val choiceEntered = CountDownLatch(1)
        val result = AtomicReference<WifiDiscoveryLease?>()
        val failure = AtomicReference<Throwable?>()
        h.duringChoice = { choiceEntered.countDown() }
        val worker =
            Thread {
                try {
                    result.set(h.recover())
                } catch (error: Throwable) {
                    failure.set(error)
                }
            }.apply { isDaemon = true }
        synchronized(h.lock) {
            worker.start()
            assertTrue(choiceEntered.await(THREAD_JOIN_MS, TimeUnit.MILLISECONDS))
            h.activeNetwork = OTHER_NETWORK
        }
        worker.join(THREAD_JOIN_MS)
        assertFalse(worker.isAlive)
        assertNull(failure.get())
        assertNull(result.get())
        assertEquals(0, h.binds + h.privateRetries)
        assertTrue(h.originalLease.ownsRequest())
    }

    /** 注销旧请求期间切网也不得使用先前的确认。无入参，无返回值。 */
    @Test
    fun networkChangeDuringOldRequestRetirementRejectsConfirmation() {
        val h = Harness()
        h.duringRetirement = { h.activeNetwork = OTHER_NETWORK }
        assertNull(h.recover())
        assertEquals(0, h.binds + h.privateRetries)
        assertEquals(0, h.joined)
        assertNull(h.binding.current())
        assertEquals(OTHER_NETWORK, h.activeNetwork)
    }

    /** 取消、切偏好或换连接器时不能消费先前同意。无入参，无返回值。 */
    @Test
    fun scopePreferenceOrConnectorChangeCancelsRecovery() {
        val changes: List<(Harness) -> Unit> = listOf({ it.cancelled = true }, { it.phoneMode = false }, { it.currentLink = false })
        for (change in changes) {
            val h = Harness()
            h.duringChoice = { change(h) }
            assertNull(h.recover())
            assertEquals(0, h.binds + h.privateRetries)
        }
    }

    /** 等值句柄的后继请求也不能被旧恢复绑定或清理。无入参，无返回值。 */
    @Test
    fun replacementDuringChoicePreservesSuccessorWithEqualNetwork() {
        val h = Harness()
        val successor = Any()
        h.duringChoice = {
            h.binding.replaceRequest(successor, h.hotspot)
            h.binding.bind(successor, SYSTEM_NETWORK)
        }
        assertNull(h.recover())
        assertTrue(h.binding.isCurrent(successor))
        assertEquals(SYSTEM_NETWORK, h.binding.current())
        assertEquals(0, h.binds + h.privateRetries)
    }

    /** 询问期间原请求自行恢复时优先使用原专属连接。无入参，无返回值。 */
    @Test
    fun originalRequestReturningDuringChoiceWins() {
        val h = Harness()
        h.duringChoice = { expired ->
            h.binding.bind(h.originalOwner, PRIVATE_NETWORK)
            assertTrue(expired())
        }
        val restored = h.recover()
        assertTrue(restored!!.isPrivateFor(h.hotspot))
        assertEquals(PRIVATE_NETWORK, h.binding.current())
        assertEquals(0, h.binds + h.privateRetries)
    }

    /** 等待期间原请求恢复时不打扰用户。无入参，无返回值。 */
    @Test
    fun originalRequestReturningDuringWaitNeedsNoPrompt() {
        val h = Harness()
        h.duringWait = { h.binding.bind(h.originalOwner, PRIVATE_NETWORK) }
        assertNotNull(h.recover())
        assertTrue(h.prompts.isEmpty())
        assertEquals(0, h.binds + h.privateRetries)
    }

    /** 新绑定的旧租约不能跨请求放行或删除后继绑定。无入参，无返回值。 */
    @Test
    fun replacementAfterBindingRejectsRetiredLeaseWithoutReleasingSuccessor() {
        val h = Harness()
        val successor = Any()
        h.afterBind = {
            h.binding.replaceRequest(successor)
            h.binding.bind(successor, SYSTEM_NETWORK)
        }
        assertNull(h.recover())
        assertEquals(0, h.joined)
        assertTrue(h.binding.isCurrent(successor))
        assertEquals(SYSTEM_NETWORK, h.binding.current())
    }

    /** 返回前新绑定丢失时不得继续发现。无入参，无返回值。 */
    @Test
    fun lossDuringBindingRejectsInterruptedLease() {
        val h = Harness()
        h.afterBind = { h.binding.lost(h.adoptedOwner!!, SYSTEM_NETWORK) }
        assertNull(h.recover())
        assertEquals(0, h.joined)
        assertNull(h.binding.current())
    }

    /** 成功结果保留真实请求与网络的失效能力。无入参，无返回值。 */
    @Test
    fun laterNetworkLossInvalidatesReturnedLease() {
        val h = Harness()
        val restored = h.recover()!!
        assertTrue(h.binding.lost(h.adoptedOwner!!, SYSTEM_NETWORK))
        assertTrue(restored.interrupted())
    }

    /** 同一网络的后继专属请求必须再次询问，不沿用上次的动作状态。无入参，无返回值。 */
    @Test
    fun sameNetworkOnNextRecoveryNeedsFreshChoice() {
        val h = Harness()
        assertNotNull(h.recover())
        val nextOwner = Any()
        h.binding.replaceRequest(nextOwner, h.hotspot)
        h.binding.bind(nextOwner, PRIVATE_NETWORK)
        val nextLease = h.binding.discoveryLease()
        h.binding.lost(nextOwner, PRIVATE_NETWORK)
        h.answer = null
        assertNull(h.recover(nextLease))
        assertEquals(2, h.prompts.size)
        assertEquals(1, h.binds)
        assertTrue(h.binding.isCurrent(nextOwner))
    }

    /** 无中断、非目标或预先取消不弹出新的确认。无入参，无返回值。 */
    @Test
    fun healthyWrongTargetAndAlreadyCancelledNeverPrompt() {
        val healthy = Harness()
        healthy.binding.bind(healthy.originalOwner, PRIVATE_NETWORK)
        assertNull(healthy.recover(healthy.binding.discoveryLease()))
        assertTrue(healthy.prompts.isEmpty())
        val wrongTarget = Harness()
        assertNull(wrongTarget.recover(ssid = OTHER_NETWORK))
        assertTrue(wrongTarget.prompts.isEmpty())
        val cancelled = Harness()
        cancelled.cancelled = true
        assertNull(cancelled.recover())
        assertTrue(cancelled.prompts.isEmpty())
    }

    companion object {
        /** 测试车机热点名称，不是真实设备标识。 */
        private const val DEFAULT_HOTSPOT = "car-test"

        /** 测试系统已连接网络的等值句柄。 */
        private const val SYSTEM_NETWORK = "system-network"

        /** 测试专属网络的等值句柄。 */
        private const val PRIVATE_NETWORK = "private-network"

        /** 测试明确不属于目标的热点或句柄。 */
        private const val OTHER_NETWORK = "other-network"

        /** 并发回归等待线程完成的最大时间，单位毫秒，不参与网络算法。 */
        private const val THREAD_JOIN_MS = 5_000L
    }
}
