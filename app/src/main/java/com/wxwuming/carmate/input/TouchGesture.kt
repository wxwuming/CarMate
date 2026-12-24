/** 将整帧活动触点转换为合法的多指Android手势，保持ID、下标和downTime一致。 */
package com.wxwuming.carmate.input

import android.view.MotionEvent

/**
 * 单个显示屏的手势生命周期，不按品牌或地图应用选择行为。
 * @constructor 创建尚未按下的手势。
 * @param inject 将完整动作交给系统，返回是否成功。
 */
internal class TouchGesture(
    /** 注入完整动作的操作边界。 */
    private val inject: (TouchMotion) -> Boolean,
) {
    /** 当前触点的稳定顺序，数组位置变化不会改变其ID。 */
    private val active = linkedMapOf<Int, TouchPoint>()

    /** 本手势首次按下的uptime，单位毫秒。 */
    private var downTimeMillis = 0L

    /** 最近一次系统实际接受的活动触点，用于中间动作失败时正确取消。 */
    private var injectedPoints = emptyList<TouchPoint>()

    /**
     * 接收一帧活动触点，依次处理抬指、加指和整体移动。
     * @param points 当前仍按下的全部触点；空列表结束手势。
     * @param nowMillis 当前系统uptime，单位毫秒。
     * @return 所需动作全部成功时为true；空闲释放或注入失败时为false。
     */
    @Synchronized
    fun update(
        points: List<TouchPoint>,
        nowMillis: Long,
    ): Boolean {
        require(nowMillis >= 0L) { "Touch event time must not be negative" }
        val valid =
            points.size <= MAX_POINTERS &&
                points.map { it.id }.distinct().size == points.size &&
                points.all { it.id in 0 until MAX_POINTERS && it.x >= 0 && it.y >= 0 }
        if (!valid) cancel(nowMillis)
        require(valid) { "Invalid touch pointer set or coordinates" }
        val incoming = points.associateBy { it.id }
        val before = active.values.toList()
        active.keys.toList().forEach { id -> incoming[id]?.let { active[id] = it } }
        var changed = false
        for (id in active.keys.toList().filter { it !in incoming }) {
            val index = active.keys.indexOf(id)
            val action = if (active.size == SINGLE_POINTER) MotionEvent.ACTION_UP else pointerAction(MotionEvent.ACTION_POINTER_UP, index)
            if (!send(action, nowMillis)) return cancelAfterFailure(nowMillis)
            active.remove(id)
            injectedPoints = active.values.toList()
            changed = true
        }
        for (point in points.filter { it.id !in active }) {
            if (active.isEmpty()) downTimeMillis = nowMillis
            active[point.id] = point
            val action =
                if (active.size ==
                    SINGLE_POINTER
                ) {
                    MotionEvent.ACTION_DOWN
                } else {
                    pointerAction(MotionEvent.ACTION_POINTER_DOWN, active.size - 1)
                }
            if (!send(action, nowMillis)) return cancelAfterFailure(nowMillis)
            changed = true
        }
        if (!changed && active.isNotEmpty() && before != active.values.toList()) {
            if (!send(MotionEvent.ACTION_MOVE, nowMillis)) return cancelAfterFailure(nowMillis)
            changed = true
        }
        return changed || active.isNotEmpty()
    }

    /**
     * 取消并清除整段手势，重复取消不发额外动作。
     * @param nowMillis 当前系统uptime，单位毫秒。
     * @return 无活动触点或取消成功时为true。
     */
    @Synchronized
    fun cancel(nowMillis: Long): Boolean =
        try {
            injectedPoints.isEmpty() || inject(TouchMotion(MotionEvent.ACTION_CANCEL, downTimeMillis, nowMillis, injectedPoints))
        } finally {
            active.clear()
            injectedPoints = emptyList()
            downTimeMillis = 0L
        }

    /** 注入失败后清空本地手势；@param nowMillis 当前uptime；@return 始终false，向调用者暴露失败。 */
    private fun cancelAfterFailure(nowMillis: Long): Boolean {
        cancel(nowMillis)
        return false
    }

    /**
     * 按当前稳定顺序发送完整动作。
     * @param action 包含pointer index位的Android动作。
     * @param nowMillis 当前uptime，单位毫秒。
     * @return 系统是否接受本次动作。
     */
    private fun send(
        action: Int,
        nowMillis: Long,
    ): Boolean {
        val points = active.values.toList()
        if (!inject(TouchMotion(action, downTimeMillis, nowMillis, points))) return false
        injectedPoints = if (action == MotionEvent.ACTION_UP) emptyList() else points
        return true
    }

    /** 组合多指动作；@param action 基础动作；@param index 本次变化触点的数组下标；@return 完整动作值。 */
    private fun pointerAction(
        action: Int,
        index: Int,
    ): Int = action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    companion object {
        /** Android触点ID位图支持的上限，单位触点；不据此假定车机支持同等触点数。 */
        const val MAX_POINTERS = 32

        /** 仅有一个触点时使用DOWN/UP而非POINTER_DOWN/UP，单位触点。 */
        private const val SINGLE_POINTER = 1
    }
}
