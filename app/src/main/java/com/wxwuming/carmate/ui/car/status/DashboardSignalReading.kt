/** 保存可比较时间的系统信号读数，防止迟到回调覆盖较新的轮询结果。 */
package com.wxwuming.carmate.ui.car.status

/**
 * 单张 SIM 最近一次有效系统读数，不推算或补造信号格数。
 * @constructor 创建尚无读数的状态，无入参。
 */
internal class DashboardSignalReading {
    /** 最近的合法信号格数；null 表示没有可用测量。 */
    var level: Int? = null
        private set

    /** 最近一次接收测量的系统单调时间戳，单位毫秒。 */
    private var measuredAtMillis = Long.MIN_VALUE

    /**
     * 接受与现有数据一样新或更新的系统读数。
     * @param level Android 报告的 0–4 格，null 或越界值表示未知。
     * @param measuredAtMillis 调制解调器测量时间，单位毫秒。
     * @return 无返回值；过期的读数不会覆盖现有值。
     */
    fun update(
        level: Int?,
        measuredAtMillis: Long,
    ) {
        if (measuredAtMillis < this.measuredAtMillis) return
        this.measuredAtMillis = measuredAtMillis
        this.level = level?.takeIf { it in MIN_LEVEL..MAX_LEVEL }
    }

    /** 清除当前读数，供系统无法提供快照时显示未知，无入参、无返回值。 */
    fun clear() {
        level = null
    }

    /**
     * 只返回仍在有效期内的调制解调器读数，不把轮询时间冒充测量时间。
     * @param nowMillis 当前开机后的毫秒数。
     * @return 新鲜的合法格数；陈旧、未来或不可读时为 null。
     */
    fun currentLevel(nowMillis: Long): Int? =
        level?.takeIf { measuredAtMillis <= nowMillis && nowMillis - measuredAtMillis in 0..MAX_SAMPLE_AGE_MILLIS }

    companion object {
        /** 系统信号等级下界，单位格，0 表示极弱或无信号。 */
        const val MIN_LEVEL = 0

        /** 系统信号等级上界，单位格，4 表示最强。 */
        const val MAX_LEVEL = 4

        /** 公开电话缓存可展示的最大年龄，单位毫秒，超过后显示未知。 */
        const val MAX_SAMPLE_AGE_MILLIS = 60_000L
    }
}
