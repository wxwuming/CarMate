/** 仅提取 SystemUI 移动信号控制器的当前格数，不保留运营商、号码或历史状态。 */
package com.wxwuming.carmate.ui.car.status

/** 对已核对的 AOSP 当前状态文本进行严格能力识别；未知格式返回空快照。 */
internal object DashboardSystemSignalParser {
    /** 当前移动信号控制器的区块头；括号中为订阅 ID，不是卡槽。 */
    private val header = Regex("^\\s*-\\s+(?:NetworkController\\.)?MobileSignalController\\((\\d+)\\)\\s+-+\\s*$")

    /** 只识别紧随控制器区块头的当前状态行。 */
    private val current = Regex("^\\s*Current State:\\s*(.*)$")

    /** 当前状态的整体等级字段，不匹配历史或其他名称相似的字段。 */
    private val level = Regex("(?:^|,)\\s*level=(\\d+)(?=,|$)")

    /** 当前卡启用且有服务时才接受该显示来源。 */
    private val enabled = Regex("(?:^|,)\\s*enabled=true(?=,|$)")

    /** 当前连接状态字段，避免把无服务时的旧等级当作有效信号。 */
    private val connected = Regex("(?:^|,)\\s*connected=true(?=,|$)")

    /**
     * 解析当前活动订阅的 SystemUI 格数，拒绝重复、越界或不识别的状态。
     * @param output 本次内存中的系统输出，调用方不得写日志或持久化。
     * @param subscriptions 当前活动订阅集合，仅用于本地精确匹配。
     * @return 已验证的订阅到格数映射；未识别卡不填充或借用其他卡的值。
     */
    fun parse(
        output: String,
        subscriptions: Set<Int>,
    ): Map<Int, Int> {
        val result = mutableMapOf<Int, Int>()
        val seen = mutableSetOf<Int>()
        var pending: Int? = null
        for (line in output.lineSequence()) {
            val section = header.matchEntire(line)
            if (section != null) {
                pending = section.groupValues[1].toIntOrNull()?.takeIf { it in subscriptions }
                continue
            }
            val id = pending ?: continue
            pending = null
            if (!seen.add(id)) {
                result.remove(id)
                continue
            }
            val state = current.matchEntire(line)?.groupValues?.get(1) ?: continue
            val levels = level.findAll(state).toList()
            if (!enabled.containsMatchIn(state) || !connected.containsMatchIn(state) || levels.size != SINGLE_LEVEL_FIELD) continue
            val value = levels.single().groupValues[1].toIntOrNull() ?: continue
            if (value in DashboardSignalReading.MIN_LEVEL..DashboardSignalReading.MAX_LEVEL) result[id] = value
        }
        return result
    }

    /** 当前状态只能包含一个等级字段，单位个。 */
    private const val SINGLE_LEVEL_FIELD = 1
}
