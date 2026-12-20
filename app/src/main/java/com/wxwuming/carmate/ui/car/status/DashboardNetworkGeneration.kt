/** 将系统网络类型转换为状态栏代际标签，不据连接速度推测网络类型。 */
package com.wxwuming.carmate.ui.car.status

import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager

/**
 * 解析 Android 的网络代际和 NSA 5G 显示覆盖。
 * @param networkType TelephonyManager 提供的网络类型。
 * @param overrideType TelephonyDisplayInfo 提供的显示覆盖类型。
 * @return 2G、3G、4G、5G 标签，或未知时的 null。
 */
@Suppress("DEPRECATION")
internal fun networkGeneration(
    networkType: Int,
    overrideType: Int = TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE,
): String? {
    if (overrideType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA ||
        overrideType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED ||
        overrideType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE
    ) {
        return "5G"
    }
    return when (networkType) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G"
        TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_TD_SCDMA,
        TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B,
        TelephonyManager.NETWORK_TYPE_EHRPD,
        -> "3G"
        TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GSM,
        TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT, TelephonyManager.NETWORK_TYPE_IDEN,
        -> "2G"
        else -> null
    }
}
