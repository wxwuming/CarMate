/** 验证地图双指所需的完整Android事件序列、稳定ID、局部抬指和失败取消。 */
package com.wxwuming.carmate.input

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 整帧触点状态机的纯JVM回归。 */
class TouchGestureTest {
    /** 首帧双指必须先DOWN再POINTER_DOWN，移动携带两指，全抬逐个结束；无入参、无返回值。 */
    @Test
    fun pinchCarriesBothPointersFromDownThroughUp() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                true
            }
        assertTrue(gesture.update(listOf(point(0), point(1)), START))
        assertTrue(gesture.update(listOf(point(0, MOVED_X), point(1, SECOND_X)), MOVE))
        assertTrue(gesture.update(emptyList(), END))
        assertEquals(
            listOf(
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_POINTER_UP,
                MotionEvent.ACTION_UP,
            ),
            motions.map { it.action and MotionEvent.ACTION_MASK },
        )
        assertEquals(listOf(0, 1), motions[1].points.map { it.id })
        assertEquals(1, motions[1].action shr MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        assertEquals(listOf(MOVED_X, SECOND_X), motions[2].points.map { it.x })
        assertEquals(listOf(0, 1), motions[3].points.map { it.id })
        assertTrue(motions.all { it.downTimeMillis == START })
    }

    /** 第一指先抬时，另一指保持原ID和手势起点，不重新DOWN；无入参、无返回值。 */
    @Test
    fun liftingSlotZeroPreservesTheOtherFingerAndDownTime() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                true
            }
        gesture.update(listOf(point(0)), START)
        gesture.update(listOf(point(0), point(1)), MOVE)
        gesture.update(listOf(point(1, MOVED_X)), END)
        gesture.update(listOf(point(1, SECOND_X)), AFTER)
        assertEquals(MotionEvent.ACTION_POINTER_UP, motions[2].action)
        assertEquals(listOf(0, 1), motions[2].points.map { it.id })
        assertEquals(MotionEvent.ACTION_MOVE, motions[3].action)
        assertEquals(listOf(1), motions[3].points.map { it.id })
        assertEquals(START, motions[3].downTimeMillis)
    }

    /** 报文数组重排不改变Android触点顺序或ID；无入参、无返回值。 */
    @Test
    fun changingInputOrderDoesNotChangePointerIdentity() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                true
            }
        gesture.update(listOf(point(4), point(9)), START)
        gesture.update(listOf(point(9, SECOND_X), point(4, MOVED_X)), MOVE)
        assertEquals(listOf(4, 9), motions.last().points.map { it.id })
        assertEquals(listOf(MOVED_X, SECOND_X), motions.last().points.map { it.x })
        gesture.update(listOf(point(4, MOVED_X)), END)
        assertEquals(MotionEvent.ACTION_POINTER_UP, motions.last().action and MotionEvent.ACTION_MASK)
        assertEquals(1, motions.last().action shr MotionEvent.ACTION_POINTER_INDEX_SHIFT)
    }

    /** 加第二指失败，只取消系统已接受的第一指，不带失败触点；无入参、无返回值。 */
    @Test
    fun failedPointerDownCancelsOnlyPreviouslyInjectedState() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                it.action and MotionEvent.ACTION_MASK != MotionEvent.ACTION_POINTER_DOWN
            }
        assertFalse(gesture.update(listOf(point(0), point(1)), START))
        assertEquals(MotionEvent.ACTION_CANCEL, motions.last().action)
        assertEquals(listOf(0), motions.last().points.map { it.id })
        assertFalse(gesture.update(emptyList(), MOVE))
        assertTrue(gesture.update(listOf(point(2)), END))
        assertEquals(END, motions.last().downTimeMillis)
    }

    /** 首次抬指成功、最后UP失败时，只取消系统仍按下的触点；无入参、无返回值。 */
    @Test
    fun failedFinalUpCancelsOnlyTheRemainingFinger() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                it.action != MotionEvent.ACTION_UP
            }
        assertTrue(gesture.update(listOf(point(0), point(1)), START))
        assertFalse(gesture.update(emptyList(), MOVE))
        assertEquals(MotionEvent.ACTION_CANCEL, motions.last().action)
        assertEquals(listOf(1), motions.last().points.map { it.id })
    }

    /** 重复ID是整帧错误，同时取消已注入手势，不静默丢指；无入参、无返回值。 */
    @Test(expected = IllegalArgumentException::class)
    fun duplicateIdsCancelBeforeRejectingFrame() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                true
            }
        gesture.update(listOf(point(0)), START)
        try {
            gesture.update(listOf(point(0), point(0)), MOVE)
        } finally {
            assertEquals(MotionEvent.ACTION_CANCEL, motions.last().action)
        }
    }

    /** 单指保留普通DOWN/MOVE/UP，取消是幂等操作；无入参、无返回值。 */
    @Test
    fun singleFingerAndRepeatedCancelRemainValid() {
        val motions = mutableListOf<TouchMotion>()
        val gesture =
            TouchGesture {
                motions.add(it)
                true
            }
        gesture.update(listOf(point(0)), START)
        gesture.update(listOf(point(0, MOVED_X)), MOVE)
        gesture.update(emptyList(), END)
        gesture.cancel(AFTER)
        gesture.cancel(AFTER)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), motions.map { it.action })
    }

    /** 创建合成触点；@param id 稳定ID；@param x 横坐标；@return 无用户数据的触点。 */
    private fun point(
        id: Int,
        x: Int = FIRST_X,
    ): TouchPoint = TouchPoint(id, x, FIRST_X)

    companion object {
        /** 测试手势起点及后续采样uptime，单位毫秒。 */
        private const val START = 100L

        /** 加指或移动的uptime，单位毫秒。 */
        private const val MOVE = 200L

        /** 抬指uptime，单位毫秒。 */
        private const val END = 300L

        /** 后续动作uptime，单位毫秒。 */
        private const val AFTER = 400L

        /** 初始触点坐标，单位像素。 */
        private const val FIRST_X = 10

        /** 第一指移动坐标，单位像素。 */
        private const val MOVED_X = 20

        /** 第二指移动坐标，单位像素。 */
        private const val SECOND_X = 80
    }
}
