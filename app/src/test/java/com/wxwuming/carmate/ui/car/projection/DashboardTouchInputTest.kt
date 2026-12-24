/** 验证完整双指的地图坐标映射、固定目标及页面和服务变化后的取消。 */
package com.wxwuming.carmate.ui.car.projection

import android.app.Application
import android.graphics.Rect
import com.wxwuming.carmate.input.TouchReports
import com.wxwuming.carmate.shizuku.ICarInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** 不创建真实显示屏的地图输入路由回归。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DashboardTouchInputTest {
    /** 两指共用同一显示屏快照，第一指抬起不丢另一指；无入参、无返回值。 */
    @Test
    fun pinchMapsBothFingersAndKeepsItsOriginalDisplay() {
        val service = ServiceFixture()
        var destination = target(APP_DISPLAY)
        val logs = mutableListOf<String>()
        val router = DashboardTouchInput(Any(), { service.proxy }, { _, _ -> destination }, { true }, logs::add)
        assertTrue(router.send(listOf(contact(0, 150, 50), contact(1, 250, 150))))
        assertEquals(APP_DISPLAY, service.frames.last().display)
        assertEquals(listOf(0, 1), service.frames.last().ids)
        assertEquals(listOf(100, 300), service.frames.last().xs)
        assertEquals(listOf(100, 300), service.frames.last().ys)
        destination = target(DASHBOARD_DISPLAY)
        assertTrue(router.send(listOf(contact(0, 150, 50, false), contact(1, 250, 150))))
        assertEquals(APP_DISPLAY, service.frames.last().display)
        assertEquals(listOf(1), service.frames.last().ids)
        assertTrue(router.send(listOf(contact(1, 250, 150, false))))
        assertTrue(router.send(listOf(contact(0, 150, 50))))
        assertEquals(DASHBOARD_DISPLAY, service.frames.last().display)
        router.cancel()
        assertTrue("正常双指、抬指及主动取消均不记录操作", logs.isEmpty())
    }

    /** 页面更新只入队，旧取消任务不清新手势，取消后须真实抬指；无入参、无返回值。 */
    @Test
    fun pageInvalidationIsDeferredAndCannotRestartHeldFingers() {
        val service = ServiceFixture()
        val pending = mutableListOf<() -> Unit>()
        val router =
            DashboardTouchInput(Any(), { service.proxy }, { _, _ -> target(APP_DISPLAY) }, {
                pending.add(it)
                true
            }, {})
        router.send(listOf(contact(0, 150, 50)))
        router.invalidate()
        assertTrue(service.cancelled.isEmpty())
        pending.removeAt(0).invoke()
        assertEquals(listOf(APP_DISPLAY), service.cancelled)
        assertFalse(router.send(listOf(contact(0, 160, 50))))
        assertFalse(router.send(listOf(contact(0, 160, 50, false))))
        assertTrue(router.send(listOf(contact(0, 160, 50))))
        assertEquals(2, service.frames.size)
    }

    /** 服务重绑后取消旧服务手势，不把旧MOVE发给新服务；无入参、无返回值。 */
    @Test
    fun serviceReplacementCancelsTheOldOwnerBeforeAcceptingNewDown() {
        val previous = ServiceFixture()
        val replacement = ServiceFixture()
        var service = previous.proxy
        val router = DashboardTouchInput(Any(), { service }, { _, _ -> target(APP_DISPLAY) }, { true }, {})
        router.send(listOf(contact(0, 150, 50)))
        service = replacement.proxy
        assertFalse(router.send(listOf(contact(0, 160, 50), contact(1, 250, 150))))
        assertEquals(listOf(APP_DISPLAY), previous.cancelled)
        assertTrue(replacement.frames.isEmpty())
        router.send(emptyList())
        assertTrue(router.send(listOf(contact(0, 160, 50))))
        assertEquals(1, replacement.frames.size)
    }

    /** 重复取消仍等待真实全抬，不能把同一根按住的手指重建为新DOWN；无入参、无返回值。 */
    @Test
    fun repeatedCancellationKeepsTheReleaseBarrier() {
        val service = ServiceFixture()
        val router = DashboardTouchInput(Any(), { service.proxy }, { _, _ -> target(APP_DISPLAY) }, { true }, {})
        router.send(listOf(contact(0, 150, 50)))
        router.cancel()
        router.cancel()
        assertFalse(router.send(listOf(contact(0, 160, 50))))
        assertEquals(1, service.frames.size)
        router.send(emptyList())
        assertTrue(router.send(listOf(contact(0, 160, 50))))
    }

    /** 地图指先抬后，仍在控制栏按着的第二指不能跨屏重建手势；无入参、无返回值。 */
    @Test
    fun fingerOutsideTheInitialRegionCannotBecomeANewGestureUntilAllRelease() {
        val service = ServiceFixture()
        val router =
            DashboardTouchInput(
                Any(),
                { service.proxy },
                { x, _ -> if (x >= 100) target(APP_DISPLAY) else DashboardTouchTarget(DASHBOARD_DISPLAY, Rect(0, 0, 100, 200), 100, 200) },
                { true },
                {},
            )
        router.send(listOf(contact(0, 150, 50), contact(1, 50, 50)))
        assertEquals(listOf(0), service.frames.last().ids)
        router.send(listOf(contact(0, 150, 50, false), contact(1, 50, 50)))
        assertTrue(
            service.frames
                .last()
                .ids
                .isEmpty(),
        )
        assertFalse(router.send(listOf(contact(1, 50, 50))))
        assertEquals(2, service.frames.size)
        router.send(emptyList())
        assertTrue(router.send(listOf(contact(1, 50, 50))))
        assertEquals(DASHBOARD_DISPLAY, service.frames.last().display)
    }

    /** 创建地图屏坐标快照；@param display 合成屏ID；@return 独立内容区域。 */
    private fun target(display: Int): DashboardTouchTarget = DashboardTouchTarget(display, Rect(100, 0, 300, 200), 400, 400)

    /** 创建编码车屏触点；@param slot 稳定槽号；@param x 横坐标；@param y 纵坐标；@param down 是否按下；@return 触点。 */
    private fun contact(
        slot: Int,
        x: Int,
        y: Int,
        down: Boolean = true,
    ): TouchReports.Contact = TouchReports.Contact(slot, x, y, down)

    /**
     * 记录一帧AIDL参数，使用值拷贝避免观察后续数组修改。
     * @constructor 保存整帧参数。
     * @param display 目标显示屏ID。
     * @param ids 全部稳定触点ID。
     * @param xs 全部横坐标，单位像素。
     * @param ys 全部纵坐标，单位像素。
     */
    private class Frame(
        /** 目标显示屏。 */
        val display: Int,
        /** 稳定触点ID集合。 */
        val ids: List<Int>,
        /** 横坐标集合，单位像素。 */
        val xs: List<Int>,
        /** 纵坐标集合，单位像素。 */
        val ys: List<Int>,
    )

    /** 假系统输入服务；@constructor 创建空记录，无入参。 */
    private class ServiceFixture {
        /** 真实调用所携带的完整触点帧。 */
        val frames = mutableListOf<Frame>()

        /** 已取消手势的显示屏。 */
        val cancelled = mutableListOf<Int>()

        /** 本地AIDL代理，只接受本测试需要的多指操作。 */
        val proxy =
            Proxy.newProxyInstance(ICarInput::class.java.classLoader, arrayOf(ICarInput::class.java)) { _, method, args ->
                when (method.name) {
                    "touchFrame" -> {
                        frames.add(
                            Frame(
                                args[0] as Int,
                                (args[1] as IntArray).toList(),
                                (args[2] as IntArray).toList(),
                                (args[3] as IntArray).toList(),
                            ),
                        )
                        true
                    }
                    "cancelTouchFrame" -> {
                        cancelled.add(args[0] as Int)
                        true
                    }
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as ICarInput
    }

    companion object {
        /** 合成地图显示屏ID。 */
        private const val APP_DISPLAY = 7

        /** 合成车屏ID，不对应手机主屏。 */
        private const val DASHBOARD_DISPLAY = 8
    }
}
