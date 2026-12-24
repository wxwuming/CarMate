/** 按 SIM 订阅系统信号，并用周期快照补偿回调失败或遗漏；所有入口在主线程执行。 */
package com.wxwuming.carmate.ui.car.status

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import com.wxwuming.carmate.ui.car.status.diagnostics.DashboardSignalReporter
import com.wxwuming.carmate.ui.car.status.diagnostics.DashboardSignalSample

/**
 * 各张 SIM 独立观察；信号和网络代际分开注册，避免一个监听失败拖累另一个。
 * @constructor 创建尚未启动的订阅观察器。
 * @param context 用于系统服务、权限核对和主线程执行器的应用上下文。
 * @param onDiagnostic 诊断回调，提供固定操作、异常类型或非身份的测量对照。
 * @param onChanged 按卡槽排序的最新 SIM 状态回调。
 */
internal class DashboardSimSignals(
    /** 系统服务和权限的访问上下文。 */
    private val context: Context,
    /** 向会话诊断提供失败及系统/展示格数对照，不包含用户身份。 */
    private val onDiagnostic: (String) -> Unit,
    /** 向状态栏发布不可变快照。 */
    private val onChanged: (List<DashboardSimSignal>) -> Unit,
) {
    /** 活动 SIM 订阅服务，不具备电话能力的设备可能没有此服务。 */
    private val subscriptions = context.getSystemService(SubscriptionManager::class.java)

    /** 用于创建按订阅隔离的电话服务。 */
    private val phones = context.getSystemService(TelephonyManager::class.java)

    /** 当前订阅 ID 对应的观察实例。 */
    private val watched = mutableMapOf<Int, SimCallback>()

    /** 可识别时与系统状态栏使用同一显示等级，陈旧电话缓存不能压过当前显示快照。 */
    private val systemSignals = DashboardSystemSignals(context, ::publish, onDiagnostic)

    /** 是否仍处于可见页面的观察周期。 */
    private var started = false

    /** 活动订阅监听是否已经注册。 */
    private var subscriptionsRegistered = false

    /** 同一观察周期内已报告的错误，防止每五秒刷屏。 */
    private val reportedFailures = mutableSetOf<String>()

    /** 系统订阅变化回调。 */
    private val listener =
        object : SubscriptionManager.OnSubscriptionsChangedListener() {
            /** 同步最新活动卡槽，无入参、无返回值。 */
            override fun onSubscriptionsChanged() = refresh()
        }

    /** 开始观察并立即读取快照，无入参、无返回值；重复调用不会重复注册。 */
    fun start() {
        if (started) return
        reportedFailures.clear()
        started = true
        refresh()
    }

    /** 释放监听并清除展示状态，无入参、无返回值。 */
    fun stop() {
        started = false
        systemSignals.clear()
        if (subscriptionsRegistered) attempt("remove subscriptions") { subscriptions?.removeOnSubscriptionsChangedListener(listener) }
        subscriptionsRegistered = false
        watched.values.forEach { it.unregister() }
        watched.clear()
        onChanged(emptyList())
    }

    /** 重读系统快照并重试尚未成功的监听，无入参、无返回值；由状态定时器调用。 */
    @SuppressLint("MissingPermission")
    fun refresh() {
        if (!started) return
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            systemSignals.clear()
            report("permission", "READ_PHONE_STATE unavailable")
            watched.values.forEach { it.unregister() }
            watched.clear()
            onChanged(emptyList())
            return
        }
        val manager = phones
        val subscriptionManager = subscriptions
        if (manager == null || subscriptionManager == null) {
            report("services", "telephony unavailable")
            onChanged(emptyList())
            return
        }
        if (!subscriptionsRegistered) {
            subscriptionsRegistered =
                attempt("register subscriptions") {
                    subscriptionManager.addOnSubscriptionsChangedListener(context.mainExecutor, listener)
                }
        }
        val active =
            try {
                subscriptionManager.activeSubscriptionInfoList.orEmpty()
            } catch (error: RuntimeException) {
                report("read subscriptions", error.javaClass.simpleName)
                watched.values.forEach { it.unregister() }
                watched.clear()
                onChanged(emptyList())
                return
            }
        val ids = active.map { it.subscriptionId }.toSet()
        systemSignals.refresh(ids)
        (watched.keys - ids).forEach { watched.remove(it)?.unregister() }
        for (subscription in active) {
            val id = subscription.subscriptionId
            val existing = watched[id]
            val callback =
                if (existing?.slot == subscription.simSlotIndex) {
                    existing
                } else {
                    watched.remove(id)?.unregister()
                    SimCallback(id, subscription.simSlotIndex, manager.createForSubscriptionId(id)).also { watched[id] = it }
                }
            callback.refresh()
        }
        publish()
    }

    /** 发布当前卡槽状态，无入参、无返回值；停止后不再发布迟到回调。 */
    private fun publish() {
        if (started) onChanged(watched.values.sortedBy { it.slot }.map { it.snapshot() })
    }

    /**
     * 执行系统 API 并报告失败。
     * @param operation 诊断使用的固定操作名。
     * @param block 要执行的系统调用。
     * @return 调用成功时为 true；失败会写诊断并允许后续重试。
     */
    private fun attempt(
        operation: String,
        block: () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (error: RuntimeException) {
            report(operation, error.javaClass.simpleName)
            false
        }

    /**
     * 每个观察周期只报告一次相同错误。
     * @param operation 固定操作名。
     * @param reason 固定原因或异常类名，不使用可能含用户内容的异常消息。
     * @return 无返回值。
     */
    private fun report(
        operation: String,
        reason: String,
    ) {
        val failure = "$operation: $reason"
        if (reportedFailures.add(failure)) onDiagnostic(failure)
    }

    /**
     * 单个订阅的信号监听和快照。
     * @constructor 创建独立的订阅观察实例。
     * @param id 系统订阅 ID，只用于回调实例归属。
     * @param slot 系统卡槽下标。
     * @param phone 绑定到该订阅的电话服务。
     */
    private inner class SimCallback(
        /** 系统订阅 ID。 */
        private val id: Int,
        /** 系统卡槽下标。 */
        val slot: Int,
        /** 该订阅专属的电话服务。 */
        private val phone: TelephonyManager,
    ) : TelephonyCallback(),
        TelephonyCallback.SignalStrengthsListener {
        /** 使用测量时间仲裁轮询与回调的信号。 */
        private val reading = DashboardSignalReading()

        /** 单个订阅周期的限频测量诊断，支持区分真实一格和显示滞留。 */
        private val signalReporter = DashboardSignalReporter(onDiagnostic)

        /** 最新已知网络代际。 */
        private var generation: String? = null

        /** 信号监听注册结果，失败时下次刷新重试。 */
        private var signalRegistered = false

        /** 代际监听注册结果，与信号监听互不阻塞。 */
        private var displayRegistered = false

        /** 系统显示代际观察器。 */
        private val displayCallback =
            object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
                /**
                 * 更新该订阅的显示网络代际。
                 * @param telephonyDisplayInfo 系统报告的网络类型及 5G 覆盖信息。
                 * @return 无返回值。
                 */
                override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                    if (!current()) return
                    generation = networkGeneration(telephonyDisplayInfo.networkType, telephonyDisplayInfo.overrideNetworkType)
                    publish()
                }
            }

        /** 返回此实例是否仍属于活动订阅，无入参。 */
        private fun current(): Boolean = started && watched[id] === this

        /** 重试注册并重读缓存，无入参、无返回值。 */
        @SuppressLint("MissingPermission")
        fun refresh() {
            if (!signalRegistered) {
                signalRegistered = attempt("register signal slot=$slot") { phone.registerTelephonyCallback(context.mainExecutor, this) }
            }
            if (!displayRegistered) {
                displayRegistered =
                    attempt("register display slot=$slot") {
                        phone.registerTelephonyCallback(context.mainExecutor, displayCallback)
                    }
            }
            var sample: SignalStrength? = null
            val signalRead =
                attempt("read signal slot=$slot") {
                    sample = phone.signalStrength
                    val signal = sample
                    if (signal != null) reading.update(signal.level, signal.timestampMillis) else reading.clear()
                }
            if (!signalRead) reading.clear()
            reportSample(sample, fromCallback = false)
            if (!displayRegistered || generation == null) {
                attempt("read network slot=$slot") {
                    generation = networkGeneration(phone.dataNetworkType) ?: networkGeneration(phone.voiceNetworkType)
                }
            }
        }

        /**
         * 接收最新信号读数，过期实例或测量不会覆盖新状态。
         * @param signalStrength 该订阅的系统信号强度。
         * @return 无返回值。
         */
        override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
            if (!current()) return
            reading.update(signalStrength.level, signalStrength.timestampMillis)
            reportSample(signalStrength, fromCallback = true)
            publish()
        }

        /**
         * 记录原系统格数、展示格数和测量年龄，不读取身份或改变显示算法。
         * @param signal 本次系统测量，不可读时为空。
         * @param fromCallback 本次是否来自系统回调。
         * @return 无返回值；诊断读取失败通过固定异常类型报告。
         */
        private fun reportSample(
            signal: SignalStrength?,
            fromCallback: Boolean,
        ) {
            attempt("describe signal slot=$slot") {
                val sample =
                    DashboardSignalSample(
                        slot = slot,
                        systemLevel = signal?.level,
                        displayedLevel = displayedLevel(),
                        measuredAtMillis = signal?.timestampMillis,
                        signalRegistered = signalRegistered,
                        displayRegistered = displayRegistered,
                        fromCallback = fromCallback,
                        lteLevels = signal?.getCellSignalStrengths(CellSignalStrengthLte::class.java)?.map { it.level }.orEmpty(),
                        nrLevels = signal?.getCellSignalStrengths(CellSignalStrengthNr::class.java)?.map { it.level }.orEmpty(),
                        systemUiLevel = systemSignals.level(id),
                    )
                signalReporter.report(sample, SystemClock.elapsedRealtime())
            }
        }

        /** 返回当前订阅的不可变展示快照，无入参。 */
        fun snapshot(): DashboardSimSignal = DashboardSimSignal(slot, displayedLevel(), generation)

        /** 返回新鲜的状态栏或电话等级，无入参；两者不可用时返回 null。 */
        private fun displayedLevel(): Int? = systemSignals.level(id) ?: reading.currentLevel(SystemClock.elapsedRealtime())

        /** 释放已成功注册的监听，无入参、无返回值。 */
        fun unregister() {
            if (signalRegistered) attempt("unregister signal slot=$slot") { phone.unregisterTelephonyCallback(this) }
            if (displayRegistered) attempt("unregister display slot=$slot") { phone.unregisterTelephonyCallback(displayCallback) }
            signalRegistered = false
            displayRegistered = false
        }
    }
}
