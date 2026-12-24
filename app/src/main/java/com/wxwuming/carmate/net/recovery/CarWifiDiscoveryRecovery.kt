/** 在发现阶段恢复失效的车机网络，只在本次明确确认后采用现有系统 Wi-Fi。 */
package com.wxwuming.carmate.net.recovery

import com.wxwuming.carmate.R
import com.wxwuming.carmate.net.CarWifiDialogPrompt
import com.wxwuming.carmate.net.WifiDiscoveryLease
import com.wxwuming.carmate.net.WifiIdentity

/**
 * 原专属请求恢复优先；否则在一次确认后重试专属连接或绑定所示的现有 Wi-Fi。
 * @constructor 注入本轮连接和既有网络绑定端口，不保存热点凭据，无显式返回值。
 * @param bindingLock 与其他入网及终态清理共用的锁。
 * @param cancelled 轮次、目标、连接器或手机流量偏好已变化时返回 true。
 * @param currentNetwork 当前可确认的 Wi-Fi 句柄。
 * @param boundNetwork 当前实际绑定且仍可用的网络。
 * @param readSsid 读取现有 Wi-Fi 名称；不可读时返回 null。
 * @param captureToken 捕获确认时的网络身份。
 * @param matchesToken 验证身份令牌仍对应指定网络与名称。
 * @param choose 每次独立询问，禁止复用其他恢复操作的答案。
 * @param text 本地化资源格式化端口。
 * @param bindCurrent 只绑定给定网络并捕获该次绑定的真实租约；null 表示未接入此能力。
 * @param retryPrivate 只重新申请原车机的专属网络并返回其租约。
 * @param markJoined 发布本轮车机网络已就绪。
 * @param log 不含凭据或网络名称的诊断输出。
 */
internal class CarWifiDiscoveryRecovery<N : Any, T : Any>(
    /** 串行化绑定和旧请求撤回。 */
    private val bindingLock: Any,
    /** 只检查本轮连接状态，不能在合法替换后继续要求旧请求存活。 */
    private val cancelled: () -> Boolean,
    /** 确认前及绑定前读取当前 Wi-Fi。 */
    private val currentNetwork: () -> N?,
    /** 绑定后核对实际网络。 */
    private val boundNetwork: () -> N?,
    /** 可读名称提供反向身份校验，不能用用户确认覆盖明确的不匹配。 */
    private val readSsid: () -> String?,
    /** 弹窗期间保留的身份快照。 */
    private val captureToken: () -> T?,
    /** 复用既有网络身份比较。 */
    private val matchesToken: (T, N?, String?) -> Boolean,
    /** 不缓存本次授权的选择端口。 */
    private val choose: (CarWifiDialogPrompt, () -> Boolean) -> Boolean?,
    /** 资源文案格式化端口。 */
    private val text: (Int, Array<out Any>) -> String,
    /** 明确确认后进行精确绑定，返回该绑定的租约。 */
    private val bindCurrent: ((N, () -> Boolean) -> WifiDiscoveryLease?)?,
    /** 原有的有界专属重试端口。 */
    private val retryPrivate: () -> WifiDiscoveryLease?,
    /** 在最终复核成功后发布连接状态。 */
    private val markJoined: () -> Unit,
    /** 无敏感载荷的诊断端口。 */
    private val log: (String) -> Unit,
) {
    /**
     * 恢复一次已中断的专属请求，调用方成功后必须重新发现端点与邀请。
     * @param lease 发现开始时捕获的原专属请求租约。
     * @param ssid 本轮真实车机热点名。
     * @param sleep 可被当前作用域取消的毫秒等待。
     * @return 当前仍有效的确切绑定；取消、拒绝或换网时返回 null。
     */
    fun recover(
        lease: WifiDiscoveryLease,
        ssid: String,
        sleep: (Long) -> Boolean,
    ): WifiDiscoveryLease? {
        var confirmedBinding: (() -> WifiDiscoveryLease?)? = null
        var adopted: WifiDiscoveryLease? = null
        val restored =
            lease.recover(
                ssid = ssid,
                cancelled = cancelled,
                sleep = sleep,
                confirm = { expired ->
                    confirmRecovery(ssid, expired) { network, token ->
                        confirmedBinding = {
                            bindConfirmed(lease, ssid, network, token).also { adopted = it }
                        }
                    }
                },
                retry = {
                    synchronized(bindingLock) {
                        if (cancelled() || !lease.ownsRequest()) return@synchronized null
                        val confirmed = confirmedBinding
                        if (confirmed != null) return@synchronized confirmed()
                        if (!lease.retireIfLost()) return@synchronized lease.renewed()
                        log("WIFI: 用户确认仅重试一次投屏专属网络，不切换系统上网网络")
                        retryPrivate()
                    }
                },
            ) ?: return null
        return synchronized(bindingLock) {
            if (cancelled() ||
                (!restored.isPrivateFor(ssid) && restored !== adopted) ||
                !restored.ownsRequest() || restored.interrupted() || boundNetwork() == null
            ) {
                restored.retireIfLost()
                return@synchronized null
            }
            markJoined()
            restored
        }
    }

    /**
     * 询问本次恢复动作；等待用户时不持有绑定锁。
     * @param ssid 本轮目标热点名。
     * @param expired 原请求已恢复、被替换或本轮已取消时返回 true。
     * @param onCurrentConfirmed 仅明确确认后保存所示网络和令牌，不立即改绑定。
     * @return 是否允许执行所选动作；关闭弹窗时返回 false。
     */
    private fun confirmRecovery(
        ssid: String,
        expired: () -> Boolean,
        onCurrentConfirmed: (N, T) -> Unit,
    ): Boolean {
        val network = currentNetwork()
        val token = captureToken()
        if (bindCurrent != null && network != null && token != null && matchesCurrent(ssid, network, token)) {
            val choice =
                choose(
                    CarWifiDialogPrompt(
                        title = t(R.string.sc_discovery_current_title),
                        message = t(R.string.sc_discovery_current_body, ssid),
                        positive = t(R.string.sc_discovery_use_current),
                        negative = t(R.string.sc_discovery_retry_private),
                    ),
                    { expired() || currentNetwork() != network },
                )
            if (expired() || !matchesCurrent(ssid, network, token)) return false
            if (choice == true) onCurrentConfirmed(network, token)
            return choice != null
        }
        return choose(
            CarWifiDialogPrompt(
                title = t(R.string.sc_hotspot_lost, ssid),
                message = t(R.string.sc_discovery_wifi_retry),
                positive = t(R.string.sc_retry),
                negative = t(R.string.sc_cancel),
            ),
            expired,
        ) == true
    }

    /**
     * 在绑定锁内消费本次确认，以真实新租约取代原专属请求。
     * @param original 原请求租约，动作前仍须归属于当前恢复。
     * @param ssid 本轮目标热点名。
     * @param network 用户确认的确切 Wi-Fi 句柄。
     * @param token 弹窗时的网络身份。
     * @return 新绑定的租约，原请求自行恢复时返回其新租约，其他情况返回 null。
     */
    private fun bindConfirmed(
        original: WifiDiscoveryLease,
        ssid: String,
        network: N,
        token: T,
    ): WifiDiscoveryLease? {
        if (cancelled() || !original.ownsRequest()) {
            log("WIFI: 本次现有网络确认已失效，放弃采用")
            return null
        }
        original.renewed()?.let { return it }
        if (!matchesCurrent(ssid, network, token)) {
            log("WIFI: 本次现有网络确认已失效，放弃采用")
            return null
        }
        if (!original.retireIfLost()) return original.renewed()
        // 撤回请求会进入系统网络服务，返回后必须再次核验，不能消费撤回期间失效的确认。
        val bindingCancelled = { cancelled() || !matchesCurrent(ssid, network, token) }
        if (bindingCancelled()) {
            log("WIFI: 撤回专属请求后当前网络已变化，停止采用")
            return null
        }
        val restored = bindCurrent?.invoke(network, bindingCancelled)
        if (restored == null || bindingCancelled() || !restored.ownsRequest() || restored.interrupted() || boundNetwork() != network) {
            restored?.retireIfLost()
            log("WIFI: 已确认网络未取得有效绑定，停止本次恢复")
            return null
        }
        log("WIFI: 用户确认本次采用现有车机 Wi-Fi，网络偏好保持不变")
        return restored
    }

    /**
     * 核验句柄和可读热点名；不可读名称只能依靠本次明确确认。
     * @param ssid 本轮目标热点名。
     * @param network 弹窗所示的网络句柄。
     * @param token 弹窗时的身份令牌。
     * @return 句柄仍一致且没有明确名称冲突时返回 true。
     */
    private fun matchesCurrent(
        ssid: String,
        network: N,
        token: T,
    ): Boolean {
        if (currentNetwork() != network) return false
        val actualSsid = readSsid()
        return (actualSsid == null || WifiIdentity.matches(ssid, actualSsid)) &&
            matchesToken(token, network, actualSsid) && currentNetwork() == network
    }

    /** 格式化本地化文案。@param id 字符串资源。@param args 格式化参数。@return 本轮语言的文案。 */
    private fun t(
        id: Int,
        vararg args: Any,
    ): String = text(id, args)
}
