/** 保存一次完整的Android触摸动作及全部触点，不依赖可回收的MotionEvent对象。 */
package com.wxwuming.carmate.input

/**
 * 手势状态机输出的不可变动作快照。
 * @constructor 保存动作、时间和本动作必须携带的全部触点。
 * @param action 包含pointer index位的Android动作值。
 * @param downTimeMillis 整段手势第一次按下的系统uptime，单位毫秒。
 * @param eventTimeMillis 当前事件的系统uptime，单位毫秒。
 * @param points 本次动作携带的有序触点，POINTER_UP仍包含即将离开的触点。
 */
internal class TouchMotion(
    /** 包含动作下标的完整Android动作值。 */
    val action: Int,
    /** 整段手势的起始uptime，单位毫秒。 */
    val downTimeMillis: Long,
    /** 当前事件的uptime，单位毫秒。 */
    val eventTimeMillis: Long,
    /** 所有触点的独立有序快照。 */
    val points: List<TouchPoint>,
)
