/** 为每个投影显示屏建立独立多指手势，并构建完整的系统MotionEvent。 */
package com.wxwuming.carmate.shizuku

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import com.wxwuming.carmate.input.TouchGesture
import com.wxwuming.carmate.input.TouchMotion
import com.wxwuming.carmate.input.TouchPoint
import java.util.concurrent.ConcurrentHashMap

/**
 * Shizuku的整帧触摸注入适配器；手势状态仅属于目标显示屏。
 * @constructor 保存系统注入回调。
 * @param inject 将MotionEvent送到目标显示屏，并负责回收事件。
 */
internal class TouchFrameInjector(
    /** 与既有输入服务共用的注入与回收边界。 */
    private val inject: (MotionEvent, Int) -> Boolean,
) {
    /** 各显示屏独立的手势状态，移除显示屏时取消并释放。 */
    private val gestures = ConcurrentHashMap<Int, TouchGesture>()

    /**
     * 把本帧全部活动触点送到指定显示屏。
     * @param displayId 目标显示屏，不允许默认手机主屏。
     * @param ids 稳定触点ID集合。
     * @param xs 与ID一一对应的目标横坐标，单位像素。
     * @param ys 与ID一一对应的目标纵坐标，单位像素。
     * @return 系统是否接受本次手势更新。
     */
    fun update(
        displayId: Int,
        ids: IntArray,
        xs: IntArray,
        ys: IntArray,
    ): Boolean {
        require(displayId > 0) { "Projected touch requires a secondary display" }
        if (ids.size != xs.size || ids.size != ys.size) {
            cancel(displayId)
            throw IllegalArgumentException("Touch coordinate arrays must have equal lengths")
        }
        var accepted = false
        gestures.compute(displayId) { _, existing ->
            val gesture = existing ?: TouchGesture { motion -> inject(build(motion), displayId) }
            accepted = gesture.update(ids.indices.map { TouchPoint(ids[it], xs[it], ys[it]) }, SystemClock.uptimeMillis())
            gesture
        }
        return accepted
    }

    /** 取消并释放指定显示屏的手势；@param displayId 要释放的显示屏；@return 是否成功取消。 */
    fun cancel(displayId: Int): Boolean {
        var accepted = true
        gestures.computeIfPresent(displayId) { _, gesture ->
            accepted = gesture.cancel(SystemClock.uptimeMillis())
            null
        }
        return accepted
    }

    /**
     * 根据完整手势快照构建Android事件。
     * @param motion 动作、稳定ID、目标坐标与统一时间。
     * @return 包含所有触点的触屏MotionEvent，交由注入回调回收。
     */
    private fun build(motion: TouchMotion): MotionEvent {
        val properties =
            motion.points
                .map { point ->
                    MotionEvent.PointerProperties().apply {
                        id = point.id
                        toolType = MotionEvent.TOOL_TYPE_FINGER
                    }
                }.toTypedArray()
        val coordinates =
            motion.points
                .map { point ->
                    MotionEvent.PointerCoords().apply {
                        x = point.x.toFloat()
                        y = point.y.toFloat()
                        pressure = CONTACT_PRESSURE
                        size = CONTACT_SIZE
                    }
                }.toTypedArray()
        return MotionEvent.obtain(
            motion.downTimeMillis,
            motion.eventTimeMillis,
            motion.action,
            motion.points.size,
            properties,
            coordinates,
            NO_FLAGS,
            NO_FLAGS,
            PIXEL_PRECISION,
            PIXEL_PRECISION,
            NO_FLAGS,
            NO_FLAGS,
            InputDevice.SOURCE_TOUCHSCREEN,
            NO_FLAGS,
        )
    }

    companion object {
        /** 普通触点的归一化压力，无单位。 */
        private const val CONTACT_PRESSURE = 1f

        /** 普通触点的归一化面积，无单位。 */
        private const val CONTACT_SIZE = 1f

        /** 坐标精度，单位像素。 */
        private const val PIXEL_PRECISION = 1f

        /** 未使用的输入设备标志、按钮和元状态。 */
        private const val NO_FLAGS = 0
    }
}
