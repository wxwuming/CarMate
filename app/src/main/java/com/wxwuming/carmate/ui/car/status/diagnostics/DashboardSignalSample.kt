/** 保存信号采样的非身份诊断事实，不包含订阅 ID、手机号、运营商或小区标识。 */
package com.wxwuming.carmate.ui.car.status.diagnostics

import com.wxwuming.carmate.ui.car.status.DashboardSignalReading

/**
 * 一次系统测量与当前展示值的对照。
 * @constructor 创建只含数值和布尔事实的诊断采样。
 * @param slot 从零开始的卡槽序号。
 * @param systemLevel 系统本次返回的整体格数；没有测量时为 null。
 * @param displayedLevel 通过时间仲裁后实际展示的格数。
 * @param measuredAtMillis 系统测量时间，单位为开机后的毫秒；没有测量时为 null。
 * @param signalRegistered 信号回调是否已成功注册。
 * @param displayRegistered 网络代际回调是否已成功注册。
 * @param fromCallback 是否来自系统信号回调；false 表示补偿轮询。
 * @param lteLevels 本次测量中全部 LTE 分量的格数，不据此替换系统整体格数。
 * @param nrLevels 本次测量中全部 NR 分量的格数，不据此替换系统整体格数。
 * @param systemUiLevel 当前状态栏快照的格数；格式不可识别或快照过期时为 null。
 */
internal class DashboardSignalSample(
    /** 从零开始的卡槽序号。 */
    val slot: Int,
    /** 系统本次返回的整体格数。 */
    val systemLevel: Int?,
    /** 当前实际展示的格数。 */
    val displayedLevel: Int?,
    /** 系统测量时间，单位为开机后的毫秒。 */
    val measuredAtMillis: Long?,
    /** 信号回调是否已成功注册。 */
    val signalRegistered: Boolean,
    /** 网络代际回调是否已成功注册。 */
    val displayRegistered: Boolean,
    /** 是否来自系统信号回调。 */
    val fromCallback: Boolean,
    /** 本次测量内的 LTE 分量格数。 */
    val lteLevels: List<Int>,
    /** 本次测量内的 NR 分量格数。 */
    val nrLevels: List<Int>,
    /** 当前可识别的状态栏显示等级，不是调制解调器的新测量。 */
    val systemUiLevel: Int? = null,
) {
    init {
        require(slot >= 0) { "Signal diagnostic slot must not be negative" }
        require(measuredAtMillis == null || measuredAtMillis >= 0L) { "Signal diagnostic timestamp must not be negative" }
        val range = DashboardSignalReading.MIN_LEVEL..DashboardSignalReading.MAX_LEVEL
        require((listOfNotNull(systemLevel, displayedLevel, systemUiLevel) + lteLevels + nrLevels).all { it in range }) {
            "Signal diagnostic levels must be between 0 and 4"
        }
    }
}
