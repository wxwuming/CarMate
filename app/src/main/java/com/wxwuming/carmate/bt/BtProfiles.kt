/** 蓝牙配置文件查询与有界释放；检测/连接交接仅操作目标HFP/A2DP并逐次复核通话守卫。 */
package com.wxwuming.carmate.bt

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 查询与操作蓝牙音频配置文件；兼容交接默认保留连接，只有显式对照或用户选择才尝试释放。
 * HFP/A2DP隐藏释放API可能被系统拒绝，必须以状态读回为准。查询和代理等待在应用后台线程执行。
 */
object BtProfiles {
    /** Android日志标签。 */
    private const val TAG = "BT-PROFILE"

    /** 关心的配置文件（按断开优先级排列）。 */
    private val profiles: List<Int> =
        listOf(
            BluetoothProfile.HEADSET,
            BluetoothProfile.A2DP,
            BluetoothProfile.LE_AUDIO,
        )

    /** 配置文件名称；@param profile Android配置文件ID；@return 固定可读名称。 */
    private fun profileName(profile: Int): String =
        when (profile) {
            BluetoothProfile.HEADSET -> "通话(HFP)"
            BluetoothProfile.A2DP -> "音频(A2DP)"
            BluetoothProfile.LE_AUDIO -> "低功耗音频(LE)"
            else -> "profile#$profile"
        }

    /** profile id → 已获取的代理（进程内复用；代理本身无会话状态）。 */
    private val proxies = HashMap<Int, BluetoothProfile>()

    /**
     * 一次经过读回核验的配置文件交接结果。
     * @constructor 保存前后状态。
     * @param known 查询是否完整可靠。
     * @param before 释放前在线配置文件。
     * @param remaining 释放后仍在线配置文件。
     * @param blocked 守卫拒绝原因。
     */
    data class DisconnectResult(
        /** 查询是否可靠。 */
        val known: Boolean,
        /** 释放前配置文件名称。 */
        val before: List<String>,
        /** 释放后配置文件名称。 */
        val remaining: List<String>,
        /** 守卫拒绝的固定原因，未拒绝为空。 */
        val blocked: String? = null,
    ) {
        /** 状态完整且确认没有剩余连接，同时没有守卫拒绝。 */
        val disconnected: Boolean get() = known && remaining.isEmpty() && blocked == null
    }

    /**
     * 仅释放目标经典配置文件；查询失败不能当作「原本未连接」。
     * @param context 应用上下文，必须在后台线程调用。
     * @param device 已明确选择的目标车机。
     * @param canDisconnect 每次实际释放前复核电话、目标和轮次，返回固定原因。
     * @return 已核验的前后状态与守卫拒绝原因；不采用设备级断开兜底。
     */
    fun disconnectChecked(
        context: Context,
        device: BluetoothDevice,
        canDisconnect: () -> String,
    ): DisconnectResult {
        val address = runCatching { device.address }.getOrNull() ?: return DisconnectResult(false, emptyList(), emptyList())
        val before = checkedState(context, address)
        if (!before.first) return DisconnectResult(false, before.second, before.second, ProfileHandoffGuard.UNKNOWN)
        for (id in profiles.filter { it != BluetoothProfile.LE_AUDIO }) {
            if (profileName(id) !in before.second) continue
            val service = proxy(context, id) ?: return DisconnectResult(false, before.second, before.second, ProfileHandoffGuard.UNKNOWN)
            val guarded = canDisconnect()
            if (guarded != ProfileHandoffGuard.READY) {
                return DisconnectResult(false, before.second, checkedState(context, address).second, guarded)
            }
            disconnectProfile(service, device)
        }
        val deadline = SystemClock.uptimeMillis() + 1_500L
        var after = checkedState(context, address)
        while (after.second.isNotEmpty() && SystemClock.uptimeMillis() < deadline) {
            try {
                Thread.sleep(120)
            } catch (_: InterruptedException) {
                return DisconnectResult(false, before.second, after.second)
            }
            after = checkedState(context, address)
        }
        return DisconnectResult(before.first && after.first, before.second, after.second)
    }

    /** 查询当前目标SCO；@param context 应用上下文；@param device 明确目标；@return 语音音频状态，无法核验为空。 */
    internal fun scoActive(
        context: Context,
        device: BluetoothDevice,
    ): Boolean? {
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching { (proxy(context, BluetoothProfile.HEADSET) as? BluetoothHeadset)?.isAudioConnected(device) }.getOrNull()
    }

    /** 读取HFP/A2DP状态；@param context 应用上下文；@param address 目标地址；@return 是否完整与在线名称列表。 */
    private fun checkedState(
        context: Context,
        address: String,
    ): Pair<Boolean, List<String>> {
        var known = true
        val connected =
            profiles.filter { it != BluetoothProfile.LE_AUDIO }.mapNotNull { id ->
                val service = proxy(context, id)
                if (service == null) {
                    known = false
                    return@mapNotNull null
                }
                try {
                    if (service.connectedDevices.any { it.address.equals(address, ignoreCase = true) }) profileName(id) else null
                } catch (_: Exception) {
                    known = false
                    null
                }
            }
        return known to connected
    }

    /** 该地址当前在线（已连接）的配置文件名称。 */
    fun connectedNames(
        context: Context,
        address: String,
    ): List<String> =
        profiles.mapNotNull { id ->
            val p = proxy(context, id) ?: return@mapNotNull null
            val connected =
                try {
                    @Suppress("DEPRECATION")
                    p.connectedDevices.any { it.address.equals(address, ignoreCase = true) }
                } catch (_: Throwable) {
                    false
                }
            if (connected) profileName(id) else null
        }

    /**
     * 尽力断开该设备的全部配置文件连接。
     *
     * @return 断开前在线的配置文件（空 = 本来就没连接，无需任何动作）
     */
    fun disconnect(
        context: Context,
        device: BluetoothDevice,
    ): List<String> {
        val address =
            try {
                device.address
            } catch (_: SecurityException) {
                return emptyList()
            }
        val before = connectedNames(context, address)
        if (before.isEmpty()) return emptyList()
        for (id in profiles) {
            if (profileName(id) !in before) continue
            proxy(context, id)?.let { disconnectProfile(it, device) }
        }
        if (!awaitDisconnected(context, address, 1_500L)) {
            // 配置级断开未生效（个别 ROM 限流）：设备级断开兜底（@hide，同样只要求
            // BLUETOOTH_CONNECT）。车载/耳机当前连接的设备可能被一并断开，属预期。
            runCatching { BluetoothDevice::class.java.getMethod("disconnect").invoke(device) }
            awaitDisconnected(context, address, 500L)
        }
        return before
    }

    /** 断开后仍在线的配置文件（用于日志判断是否真的断开）。 */
    fun stillConnected(
        context: Context,
        address: String,
    ): List<String> = connectedNames(context, address)

    /** 媒体释放的固定结果；私有无参构造，不创建动态状态。 */
    class MediaDisconnect private constructor() {
        companion object {
            /** 原本未连接。 */
            val ALREADY_DISCONNECTED = MediaDisconnect()

            /** 已核验释放成功。 */
            val DISCONNECTED = MediaDisconnect()

            /** 释放失败。 */
            val FAILED = MediaDisconnect()

            /** 轮次已取消。 */
            val CANCELLED = MediaDisconnect()
        }
    }

    /** Only disconnect an active A2DP link after its recovery marker can be persisted. */
    internal fun disconnectMedia(
        context: Context,
        address: String,
        isActive: () -> Boolean,
        recordRecovery: () -> Boolean,
        clearRecovery: () -> Unit,
    ): MediaDisconnect =
        withMediaProxy(context) media@{ media, _ ->
            if (!isActive()) return@media MediaDisconnect.CANCELLED
            val device =
                media.connectedDevices.firstOrNull { it.address.equals(address, ignoreCase = true) }
                    ?: return@media MediaDisconnect.ALREADY_DISCONNECTED
            if (!isActive()) return@media MediaDisconnect.CANCELLED
            if (!recordRecovery()) return@media MediaDisconnect.FAILED
            if (!isActive()) return@media MediaDisconnect.CANCELLED
            if (!disconnectProfile(media, device)) {
                clearRecovery()
                return@media MediaDisconnect.FAILED
            }
            val deadline = SystemClock.elapsedRealtime() + 1_000L
            while (isActive()) {
                if (media.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED) return@media MediaDisconnect.DISCONNECTED
                if (SystemClock.elapsedRealtime() >= deadline) return@media MediaDisconnect.FAILED
                Thread.sleep(60L)
            }
            MediaDisconnect.CANCELLED
        } ?: if (isActive()) MediaDisconnect.FAILED else MediaDisconnect.CANCELLED

    /** Best effort: never change the Bluetooth connection policy or use a device-wide connect fallback. */
    internal fun restoreMedia(
        context: Context,
        address: String,
        canRestore: () -> Boolean,
    ): Boolean =
        withMediaProxy(context) media@{ media, adapter ->
            if (!adapter.isEnabled) return@media false
            val bondedDevices =
                try {
                    adapter.bondedDevices
                } catch (_: SecurityException) {
                    // If Bluetooth access was revoked, keep the marker for a later retry.
                    return@media false
                }
            val device = bondedDevices.firstOrNull { it.address.equals(address, ignoreCase = true) } ?: return@media true
            val state = media.getConnectionState(device)
            if (state == BluetoothProfile.STATE_CONNECTED) return@media true
            if (!canRestore() || media.connectedDevices.isNotEmpty()) return@media false
            if (state != BluetoothProfile.STATE_CONNECTING && !connectMediaProfile(media, device)) return@media false
            val deadline = SystemClock.elapsedRealtime() + 1_000L
            while (canRestore() && SystemClock.elapsedRealtime() < deadline) {
                if (media.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED) return@media true
                Thread.sleep(60L)
            }
            false
        } == true

    /** 请求恢复媒体配置文件；@param media 媒体代理；@param device 目标设备；@return 请求是否被系统接受。 */
    private fun connectMediaProfile(
        media: BluetoothProfile,
        device: BluetoothDevice,
    ): Boolean =
        runCatching { media.javaClass.getMethod("connect", BluetoothDevice::class.java).invoke(media, device) == true }
            .getOrDefault(false)

    /** Acquire a short-lived proxy without touching the shared iAP2 compatibility proxy cache. */
    private fun <T> withMediaProxy(
        context: Context,
        block: (BluetoothProfile, BluetoothAdapter) -> T,
    ): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        val ready = CompletableFuture<BluetoothProfile>()
        return try {
            if (!adapter.isEnabled) return null
            val requested =
                adapter.getProfileProxy(
                    context.applicationContext,
                    object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(
                            id: Int,
                            service: BluetoothProfile,
                        ) {
                            ready.complete(service)
                        }

                        override fun onServiceDisconnected(id: Int) = Unit
                    },
                    BluetoothProfile.A2DP,
                )
            if (!requested) return null
            block(ready.get(1_200L, TimeUnit.MILLISECONDS), adapter)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } catch (_: java.util.concurrent.TimeoutException) {
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            // If the callback arrives after a timeout/cancellation it still closes the proxy.
            ready.thenAccept { profile ->
                runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, profile) }
            }
        }
    }

    /** 有界等待释放；@param context 应用上下文；@param address 目标地址；@param timeoutMillis 等待毫秒；@return 是否已释放。 */
    private fun awaitDisconnected(
        context: Context,
        address: String,
        timeoutMillis: Long,
    ): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            if (connectedNames(context, address).isEmpty()) return true
            try {
                Thread.sleep(120)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return connectedNames(context, address).isEmpty()
    }

    /** 在后台取得配置文件代理；@param context 应用上下文；@param profile 配置文件ID；@return 代理或未知。 */
    private fun proxy(
        context: Context,
        profile: Int,
    ): BluetoothProfile? {
        synchronized(proxies) { proxies[profile]?.let { return it } }
        val adapter =
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
                ?.adapter
                ?: return null
        val latch = CountDownLatch(1)
        val ref = AtomicReference<BluetoothProfile?>(null)
        val requested =
            try {
                adapter.getProfileProxy(
                    context.applicationContext,
                    object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(
                            id: Int,
                            service: BluetoothProfile,
                        ) {
                            ref.set(service)
                            latch.countDown()
                        }

                        override fun onServiceDisconnected(id: Int) {
                            // 蓝牙服务重启后旧代理失效：清缓存，下次重新获取
                            synchronized(proxies) { proxies.remove(id) }
                            latch.countDown()
                        }
                    },
                    profile,
                )
            } catch (_: Throwable) {
                false
            }
        if (!requested) return null
        // `getProfileProxy` 的回调经**主线程 Handler** 投递：若本方法跑在主线程，
        // 回调永远无法执行 → 必然白等到超时（1.2s）并返回 null。宁可显式失败也不
        // 静默卡顿——调用方必须转到后台线程（本对象所有入口都是后台调用）。
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.w(TAG, "proxy() 在主线程调用——getProfileProxy 回调会被阻塞，返回 null")
            return null
        }
        if (!latch.await(1_200, TimeUnit.MILLISECONDS)) return null
        return ref.get()?.also { synchronized(proxies) { proxies[profile] = it } }
    }

    /**
     * 断开某配置文件的连接。`disconnect(BluetoothDevice)` 是 @SystemApi（编译期
     * 不可见），反射调用；失败不抛，由调用方按最终状态判定。
     */
    private fun disconnectProfile(
        proxy: BluetoothProfile,
        device: BluetoothDevice,
    ): Boolean =
        try {
            proxy.javaClass
                .getMethod("disconnect", BluetoothDevice::class.java)
                .invoke(proxy, device)
                ?.let { it as? Boolean }
                ?: true
        } catch (_: Throwable) {
            false
        }
}
