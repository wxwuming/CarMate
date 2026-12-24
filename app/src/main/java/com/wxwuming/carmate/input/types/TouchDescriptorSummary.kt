/** 保存现有固定布局扫描器可确认的触控结构，不包含描述符原文或设备身份。 */
package com.wxwuming.carmate.input.types

import com.wxwuming.carmate.input.TouchReports

/**
 * 固定布局解析和事件路由共用的描述符摘要。
 * @constructor 保存一次描述符扫描结果。
 * @param format 当前扫描器推断的固定报告格式。
 * @param range 首个有效绝对坐标范围。
 */
internal class TouchDescriptorSummary(
    /** 当前固定布局判据的格式；未知时为空。 */
    val format: TouchReports.Format?,
    /** 描述符的首个有效坐标范围。 */
    val range: TouchReports.CoordinateRange?,
)
