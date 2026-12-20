/** 车机状态栏矢量图标；坐标使用 26 单位视口，按实际控件边界等比缩放。 */
package com.wxwuming.carmate.ui.car.status

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * 根据真实系统测量绘制状态图标。
 * @constructor 保存图标绘图操作。
 * @param drawIcon 在26单位矢量视口内绘制的操作。
 */
private class DashboardStatusIcon(
    /** 图标绘制操作，不读取系统服务。 */
    private val drawIcon: (Canvas, Paint) -> Unit,
) : Drawable() {
    /** 当前图标使用的抗锯齿画笔。 */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 在控件边界内等比绘制状态图标。
     * @param canvas Android 提供的绘图画布。
     * @return 无返回值。
     */
    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        val size = minOf(bounds.width(), bounds.height()) / 26f
        canvas.translate((bounds.width() - 26 * size) / 2, (bounds.height() - 26 * size) / 2)
        canvas.scale(size, size)
        drawIcon(canvas, paint)
        canvas.restoreToCount(saved)
    }

    /**
     * 接收 Drawable 透明度设置。
     * @param alpha 0–255 的透明度。
     * @return 无返回值。
     */
    override fun setAlpha(alpha: Int) = Unit

    /**
     * 接收 Drawable 色彩过滤设置。
     * @param colorFilter 可为空的 Android 色彩过滤器。
     * @return 无返回值。
     */
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    /**
     * 返回图标使用透明像素格式。
     * 无入参。
     * @return PixelFormat.TRANSLUCENT。
     */

    @Deprecated("Android no longer uses drawable opacity")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * 按系统网络类别与格数创建矢量网络图标。
 * @param network 系统默认网络类别。
 * @param level 系统报告的 0–4 格数，未知时为空。
 * @param accent 有效测量的 ARGB 图标颜色。
 * @param track 未知或未填充部分的 ARGB 颜色。
 * @return 显示当前网络状态的矢量 Drawable。
 */
internal fun networkIcon(
    network: DashboardStatus.Network,
    level: Int?,
    accent: Int,
    track: Int,
): Drawable =
    DashboardStatusIcon { canvas, paint ->
        paint.style = Paint.Style.FILL
        when (network) {
            DashboardStatus.Network.CELLULAR ->
                repeat(4) { index ->
                    paint.color = if (level != null && index < level) accent else track
                    val start = 3f + index * 5
                    canvas.drawRoundRect(start, 17f - index * 4, start + 3.5f, 22f, 1f, 1f, paint)
                }

            DashboardStatus.Network.WIFI -> {
                paint.color = if (level == null || level == 0) track else accent
                canvas.drawCircle(13f, 20f, 1.6f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.3f
                paint.strokeCap = Paint.Cap.ROUND
                for (band in 1..3) {
                    val radius = 2f + band * 4f
                    paint.color = if (level != null && band < level) accent else track
                    canvas.drawArc(13f - radius, 20f - radius, 13f + radius, 20f + radius, -137f, 94f, false, paint)
                }
            }

            DashboardStatus.Network.ONLINE, DashboardStatus.Network.OFFLINE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.8f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = if (network == DashboardStatus.Network.ONLINE) accent else track
                canvas.drawCircle(13f, 13f, 8.5f, paint)
                if (network == DashboardStatus.Network.ONLINE) {
                    canvas.drawOval(9f, 4.5f, 17f, 21.5f, paint)
                    canvas.drawLine(4.5f, 13f, 21.5f, 13f, paint)
                } else {
                    canvas.drawLine(7f, 19f, 19f, 7f, paint)
                }
            }
        }
    }

/**
 * 按真实电量和充电状态创建电池图标。
 * @param status 本次操作使用的 status 参数。
 * @param fill 电量填充的 ARGB 颜色。
 * @param outline 电池轮廓的 ARGB 颜色。
 * @param boltColor 充电标识的 ARGB 颜色。
 * @return 显示电量及充电状态的矢量 Drawable。
 */
internal fun batteryIcon(
    status: DashboardStatus,
    fill: Int,
    outline: Int,
    boltColor: Int,
): Drawable {
    val bolt =
        Path().apply {
            moveTo(13.6f, 6.5f)
            lineTo(9f, 14f)
            lineTo(12.1f, 14f)
            lineTo(11.5f, 19.5f)
            lineTo(16.5f, 12f)
            lineTo(13.2f, 12f)
            close()
        }
    return DashboardStatusIcon { canvas, paint ->
        paint.color = outline
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        canvas.drawRoundRect(2.7f, 7.5f, 22.5f, 18.5f, 2.6f, 2.6f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(23.4f, 10.4f, 25.5f, 15.6f, 1f, 1f, paint)
        val level = status.battery ?: 0
        if (level > 0) {
            paint.color = fill
            canvas.drawRoundRect(4.5f, 9.3f, 4.5f + 16.2f * level / 100, 16.7f, 1.3f, 1.3f, paint)
        }
        if (status.charging) {
            paint.color = outline
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.4f
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(bolt, paint)
            paint.color = boltColor
            paint.style = Paint.Style.FILL
            canvas.drawPath(bolt, paint)
        }
    }
}
