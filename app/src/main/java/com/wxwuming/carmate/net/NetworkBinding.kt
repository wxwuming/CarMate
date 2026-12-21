/** 维护当前 Wi-Fi 请求与进程绑定的归属，隔离退役回调和旧发现结果。 */
package com.wxwuming.carmate.net

/**
 * 按请求身份和网络值管理绑定。
 * @constructor 建立单请求绑定槽。
 * @param bindProcess 绑定进程到指定网络，null 表示解绑，返回是否成功。
 * @param isUsable 判断网络是否仍可用于车机通信。
 * @param unregister 发现放弃失效请求后，在绑定锁外注销确切原回调并记录其退役快照。
 */
internal class NetworkBinding<N : Any, R : Any>(
    /** 系统进程绑定端口；null表示撤回现有绑定。 */
    private val bindProcess: (N?) -> Boolean,
    /** 显式读取当前网络时的可用性复核端口，失效通知不调用它。 */
    private val isUsable: (N) -> Boolean,
    /** 发现放弃失效请求后的锁外注销和诊断端口。 */
    private val unregister: (R, NetworkBindingStamp) -> Unit,
) {
    /** 当前请求回调，以对象身份比较。 */
    private var request: R? = null

    /** 当前绑定的网络句柄，允许回调重建等值对象。 */
    private var network: N? = null

    /** 只有专属网络请求才可在发现中断后重试同一目标。 */
    private var privateSsid: String? = null

    /** 每次失去绑定或换网时使旧快照失效，避免轮询期间反复调用 Android 网络服务。 */
    @Volatile
    private var link: Any? = null

    /** current() 主动清掉、但同一请求的 onLost 尚未到达的网络；onLost 到达时仍需通知一次。 */
    private var invalidated: N? = null

    /** 当前请求的本进程代次，不使用对象地址充当诊断标识。 */
    private var requestId = 0L

    /** 最近一次有效绑定的代次，同句柄重新出现也必须换代。 */
    private var bindingId = 0L

    /** 替换请求并清理原绑定。@param next 新回调或 null。@param localSsid 专属请求目标。@return 原回调。 */
    fun replaceRequest(
        next: R?,
        localSsid: String? = null,
    ): R? = replaceAndSnapshot(next, localSsid).previousRequest

    /**
     * 换代并原子捕获新旧快照；所有注销、日志及外部钩子均由调用方在本方法返回后执行。
     * @param next 新回调或null。
     * @param localSsid 专属请求目标，其他路径为null。
     * @return 包含确切退役回调和新旧代次的替换结果。
     */
    @Synchronized
    fun replaceAndSnapshot(
        next: R?,
        localSsid: String? = null,
    ): NetworkRequestChange<R> {
        val before = snapshot()
        val previous = request
        requestId = Math.incrementExact(requestId)
        request = next
        privateSsid = localSsid
        clearNetwork()
        invalidated = null
        return NetworkRequestChange(previous, before, snapshot())
    }

    /** 判断请求归属。@param owner 待核验回调。@return 是否为当前请求。 */
    @Synchronized
    fun isCurrent(owner: R): Boolean = request === owner

    /** 捕获当前发现的绑定，不把同一请求后来获得的新网络视为原链路。@return 本次发现快照。 */
    @Synchronized
    fun discoveryLease(): WifiDiscoveryLease {
        val owner = request
        val initial = link
        return WifiDiscoveryLease(
            privateSsid = privateSsid,
            ownsRequest = { owner != null && isCurrent(owner) },
            renewed = {
                synchronized(this) {
                    if (owner != null && request === owner && current() != null) discoveryLease() else null
                }
            },
            interrupted = { initial == null || link !== initial },
            retireIfLost = { owner != null && retireLostRequest(owner) },
        )
    }

    /** 先作废失效请求再注销，防止旧回调重新绑定。@param owner 发现所属请求。@return 是否已撤回。 */
    private fun retireLostRequest(owner: R): Boolean {
        val change =
            synchronized(this) {
                if (request !== owner || privateSsid == null || network != null) return false
                replaceAndSnapshot(null)
            }
        unregister(owner, change.previousStamp)
        return true
    }

    /** 绑定新网络。@param owner 请求回调。@param candidate 候选网络。@return 是否成功绑定当前请求。 */
    fun bind(
        owner: R,
        candidate: N,
    ): Boolean = bindAndSnapshot(owner, candidate) != null

    /**
     * 绑定并在同一临界区捕获诊断代次，避免日志把后继请求记作本次成功。
     * @param owner 请求回调。
     * @param candidate 候选网络。
     * @return 成功绑定时的快照；请求过期或系统拒绝绑定时返回null。
     */
    @Synchronized
    fun bindAndSnapshot(
        owner: R,
        candidate: N,
    ): NetworkBindingStamp? {
        if (request !== owner || !bindProcess(candidate)) return null
        if (network != candidate) {
            link = Any()
            bindingId = Math.incrementExact(bindingId)
        }
        network = candidate
        invalidated = null
        return snapshot()
    }

    /**
     * 处理纯绑定状态断开；生产回调必须用dispatchLost原子提交会话状态，不能在本方法返回后修改全局会话。
     * @param owner 请求回调。
     * @param lost 丢失的网络。
     * @return 是否需要上报本次丢网。
     */
    @Synchronized
    fun lost(
        owner: R,
        lost: N,
    ): Boolean {
        if (request !== owner) return false
        if (network == lost) {
            clearNetwork()
            return true
        }
        if (invalidated == lost) {
            invalidated = null
            return true
        }
        return false
    }

    /**
     * 原子提交当前网络失效及对应会话的快速状态变化，消除验证与交付之间的换代窗口。
     * @param owner Android回调所属请求。
     * @param lost 回调报告丢失的网络。
     * @param commit 只允许内存状态提交，不得查询网络、日志落盘、取得交接锁或关闭socket。
     * @return 实际接收失效时的代次；过期/重复/其他网络事件返回null。
     */
    @Synchronized
    fun dispatchLost(
        owner: R,
        lost: N,
        commit: () -> Unit,
    ): NetworkBindingStamp? {
        if (!this.lost(owner, lost)) return null
        val stamp = snapshot()
        commit()
        return stamp
    }

    /** 捕获纯内存代次；无入参；@return 不查询Android网络服务的状态快照。 */
    @Synchronized
    fun snapshot(): NetworkBindingStamp = NetworkBindingStamp(requestId, bindingId, network != null)

    /**
     * 检查锁外收尾是否仍对应原失效状态，不把同句柄恢复当作旧绑定。
     * @param stamp 原失效事件代次。
     * @return 请求仍存在、代次未变且尚未恢复时为true。
     */
    @Synchronized
    fun stillLost(stamp: NetworkBindingStamp): Boolean =
        request != null && requestId == stamp.requestId && bindingId == stamp.bindingId && network == null

    /** 复核网络可用性。@return 仍有效的绑定；无绑定时返回 null。 */
    @Synchronized
    fun current(): N? {
        val current = network ?: return null
        if (!isUsable(current)) {
            clearNetwork()
            invalidated = current
            return null
        }
        return current
    }

    /** 清除进程绑定与发现代次。@return 无返回值。 */
    private fun clearNetwork() {
        if (network == null) return
        link = null
        network = null
        bindProcess(null)
    }
}
