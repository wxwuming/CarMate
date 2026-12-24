/** 用真实MotionEvent构造验证多指坐标、pointer index、显示屏隔离及取消。 */
package com.wxwuming.carmate.shizuku

import android.app.Application
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 系统触摸对象适配回归，不向真实Android输入服务注入。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TouchFrameInjectorTest {
    /** 双指移动及第一指先抬保留ID、坐标和downTime；无入参、无返回值。 */
    @Test
    fun motionEventsContainBothPointersAndStableGestureTime() {
        val events = mutableListOf<MotionEvent>()
        val displays = mutableListOf<Int>()
        val injector =
            TouchFrameInjector { event, display ->
                events.add(event)
                displays.add(display)
                true
            }
        try {
            assertTrue(injector.update(APP_DISPLAY, intArrayOf(0, 1), intArrayOf(10, 90), intArrayOf(20, 80)))
            assertTrue(injector.update(APP_DISPLAY, intArrayOf(0, 1), intArrayOf(20, 80), intArrayOf(30, 70)))
            assertTrue(injector.update(APP_DISPLAY, intArrayOf(1), intArrayOf(70), intArrayOf(60)))
            val move = events[2]
            assertEquals(2, move.pointerCount)
            assertEquals(0, move.getPointerId(0))
            assertEquals(1, move.getPointerId(1))
            assertEquals(80f, move.getX(1))
            assertEquals(70f, move.getY(1))
            assertEquals(MotionEvent.ACTION_POINTER_UP, events[3].actionMasked)
            assertEquals(0, events[3].actionIndex)
            assertTrue(events.all { it.downTime == events.first().downTime })
            assertTrue(displays.all { it == APP_DISPLAY })
            injector.cancel(APP_DISPLAY)
            assertEquals(MotionEvent.ACTION_CANCEL, events.last().actionMasked)
            assertEquals(1, events.last().getPointerId(0))
        } finally {
            events.forEach { it.recycle() }
        }
    }

    /** 两块屏分别持有手势；非法数组只取消对应屏；无入参、无返回值。 */
    @Test
    fun malformedFrameCancelsItsDisplayWithoutTouchingAnother() {
        val cancelled = mutableListOf<Int>()
        val injector =
            TouchFrameInjector { event, display ->
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) cancelled.add(display)
                event.recycle()
                true
            }
        injector.update(APP_DISPLAY, intArrayOf(0), intArrayOf(10), intArrayOf(20))
        injector.update(DASHBOARD_DISPLAY, intArrayOf(0), intArrayOf(10), intArrayOf(20))
        try {
            injector.update(APP_DISPLAY, intArrayOf(0, 1), intArrayOf(10), intArrayOf(20))
            throw AssertionError("Invalid arrays must be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(listOf(APP_DISPLAY), cancelled)
        }
        injector.cancel(DASHBOARD_DISPLAY)
        assertEquals(listOf(APP_DISPLAY, DASHBOARD_DISPLAY), cancelled)
    }

    companion object {
        /** 合成地图屏ID，不对应手机主屏。 */
        private const val APP_DISPLAY = 7

        /** 合成dashboard屏ID，与地图屏隔离。 */
        private const val DASHBOARD_DISPLAY = 8
    }
}
