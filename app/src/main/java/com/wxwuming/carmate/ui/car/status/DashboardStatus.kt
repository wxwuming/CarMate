/** 获取车机状态栏使用的默认网络与电池快照，不承担视图绘制。 */
package com.wxwuming.carmate.ui.car.status

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.SystemClock
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.wxwuming.carmate.R
import kotlin.math.roundToInt

/**
 * 互联网与电池系统快照；CarPlay 的本地 Wi-Fi 链路不是默认互联网的替代指标。
 * @constructor 创建不可变状态。
 * @param network 默认互联网类别。
 * @param signal 系统信号格数，未知时为 null。
 * @param battery 电池百分比，未知时为 null。
 * @param charging 当前是否充电。
 */
internal data class DashboardStatus(
    /** 默认互联网类别。 */
    val network: Network,
    /** 系统信号格数，范围 0–4。 */
    val signal: Int?,
    /** 电池百分比，范围 0–100。 */
    val battery: Int?,
    /** 当前是否充电。 */
    val charging: Boolean,
) {
    /**
     * 固定的网络展示类别，由私有构造限制实例集合。
     * @constructor 保存类别的本地化标签。
     * @param label 对应的字符串资源 ID。
     */
    class Network private constructor(
        /** 类别的本地化标签资源。 */
        val label: Int,
    ) {
        companion object {
            /** 系统默认互联网为已验证 Wi-Fi。 */
            val WIFI = Network(R.string.car_network_wifi)

            /** 系统默认互联网为已验证蜂窝网络。 */
            val CELLULAR = Network(R.string.car_network_cell)

            /** 系统默认互联网为其他已验证连接。 */
            val ONLINE = Network(R.string.car_network_online)

            /** 没有已验证的默认互联网。 */
            val OFFLINE = Network(R.string.car_network_offline)
        }
    }

    companion object {
        /** 读取系统电池快照使用的广播过滤器。 */
        private val batteryChanged = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

        /**
         * 读取默认互联网和电池，不将本地车机热点误认为互联网。
         * @param context 系统服务和电池广播的访问上下文。
         * @return 最新状态；系统没有数据时保留 null。
         */
        fun read(context: Context): DashboardStatus {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            // The default internet network may be cellular while the CarPlay sockets use a local Wi-Fi link.
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            val network =
                when {
                    capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true -> Network.OFFLINE
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Network.WIFI
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Network.CELLULAR
                    else -> Network.ONLINE
                }
            val signal =
                when (network) {
                    Network.WIFI -> {
                        val info = capabilities?.transportInfo as? WifiInfo
                        val wifi = context.getSystemService(WifiManager::class.java)
                        val rssi = info?.rssi?.takeIf { it in -126..0 }
                        if (wifi != null && rssi != null && wifi.maxSignalLevel > 0) {
                            (wifi.calculateSignalLevel(rssi) * 4f / wifi.maxSignalLevel).roundToInt().coerceIn(0, 4)
                        } else {
                            null
                        }
                    }

                    Network.CELLULAR ->
                        runCatching {
                            val subscription = SubscriptionManager.getActiveDataSubscriptionId()
                            if (!SubscriptionManager.isValidSubscriptionId(subscription)) return@runCatching null
                            context
                                .getSystemService(TelephonyManager::class.java)
                                ?.createForSubscriptionId(subscription)
                                ?.signalStrength
                                ?.let { sample ->
                                    DashboardSignalReading()
                                        .apply { update(sample.level, sample.timestampMillis) }
                                        .currentLevel(SystemClock.elapsedRealtime())
                                }
                        }.getOrNull()

                    else -> null
                }
            val battery = context.getSystemService(BatteryManager::class.java)
            val percentage = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            val snapshot = context.registerReceiver(null, batteryChanged)
            val status = snapshot?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val plugged = (snapshot?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) > 0
            val charging =
                when (status) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> true
                    BatteryManager.BATTERY_STATUS_FULL -> plugged
                    BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
                    else -> battery?.isCharging == true
                }
            return DashboardStatus(network, signal, percentage, charging)
        }
    }
}
