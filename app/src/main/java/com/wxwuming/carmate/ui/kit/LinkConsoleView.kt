package com.wxwuming.carmate.ui.kit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.wxwuming.carmate.R

/**
 * 车载中控台实时桥接拓扑视图（Phone/CarWith ↔ CarMate Bridge ↔ Head Unit/CarPlay）。
 *
 * 严格映射真实连接状态（IDLE / CONNECTING / CONNECTED），无装饰性伪仪表。
 * 自动遵循系统 ANIMATOR_DURATION_SCALE（关闭动画时切为静态指示）。
 */
class LinkConsoleView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : View(context, attrs, defStyleAttr) {
        enum class LinkState { IDLE, CONNECTING, CONNECTED }

        private var linkState: LinkState = LinkState.IDLE
        private var pulsePhase = 0f
        private var animator: ValueAnimator? = null

        private val strokePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.SQUARE
                strokeJoin = Paint.Join.MITER
            }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val labelPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
        private val dashEffect = DashPathEffect(floatArrayOf(context.dp(5).toFloat(), context.dp(4).toFloat()), 0f)
        private val rect = RectF()
        private val arrowPath = Path()

        private val viewHeight = context.dp(64)

        fun setLinkState(state: LinkState) {
            if (linkState == state) return
            linkState = state
            updateAnimator()
            invalidate()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            updateAnimator()
        }

        override fun onDetachedFromWindow() {
            stopAnimator()
            super.onDetachedFromWindow()
        }

        override fun onVisibilityChanged(
            changedView: View,
            visibility: Int,
        ) {
            super.onVisibilityChanged(changedView, visibility)
            if (visibility == VISIBLE) updateAnimator() else stopAnimator()
        }

        private fun animationsEnabled(): Boolean =
            runCatching {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            }.getOrDefault(true)

        private fun updateAnimator() {
            if (!isAttachedToWindow || visibility != VISIBLE || linkState == LinkState.IDLE || !animationsEnabled()) {
                stopAnimator()
                return
            }
            if (animator?.isRunning == true) return
            animator =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = if (linkState == LinkState.CONNECTING) 1_400L else 2_400L
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        pulsePhase = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
        }

        private fun stopAnimator() {
            animator?.cancel()
            animator = null
            pulsePhase = 0f
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), viewHeight)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val padX = context.dp(2).toFloat()
            val cy = h * 0.42f
            val r = context.dp(4).toFloat()
            val strokeW = context.dp(2).toFloat()

            val textColor = context.getColor(R.color.ui_text)
            val secondaryColor = context.getColor(R.color.ui_text_secondary)
            val trackColor = context.getColor(R.color.ui_track)
            val fieldColor = context.getColor(R.color.ui_card)
            val accentColor = context.getColor(R.color.ui_accent)
            val okColor = context.getColor(R.color.ui_ok)

            val activeColor =
                when (linkState) {
                    LinkState.IDLE -> secondaryColor
                    LinkState.CONNECTING -> accentColor
                    LinkState.CONNECTED -> okColor
                }

            // Left hardware node: Phone / CarWith silhouette
            val phoneW = context.dp(26).toFloat()
            val phoneH = context.dp(36).toFloat()
            val phoneLeft = padX
            val phoneRight = phoneLeft + phoneW
            rect.set(phoneLeft, cy - phoneH / 2f, phoneRight, cy + phoneH / 2f)
            fillPaint.color = fieldColor
            canvas.drawRoundRect(rect, r, r, fillPaint)
            strokePaint.pathEffect = null
            strokePaint.strokeWidth = strokeW
            strokePaint.color = if (linkState == LinkState.IDLE) secondaryColor else textColor
            canvas.drawRoundRect(rect, r, r, strokePaint)
            // Tiny top speaker notch on phone
            strokePaint.strokeWidth = context.dp(2).toFloat()
            canvas.drawLine(
                phoneLeft + phoneW * 0.34f,
                rect.top + context.dp(5),
                phoneRight - phoneW * 0.34f,
                rect.top + context.dp(5),
                strokePaint,
            )

            // Right hardware node: Wide Head Unit / CarPlay Display silhouette
            val huW = context.dp(56).toFloat()
            val huH = context.dp(34).toFloat()
            val huRight = w - padX
            val huLeft = huRight - huW
            rect.set(huLeft, cy - huH / 2f, huRight, cy + huH / 2f)
            fillPaint.color = fieldColor
            canvas.drawRoundRect(rect, r, r, fillPaint)
            strokePaint.strokeWidth = strokeW
            strokePaint.color =
                if (linkState == LinkState.CONNECTED) {
                    okColor
                } else if (linkState == LinkState.CONNECTING) {
                    accentColor
                } else {
                    secondaryColor
                }
            canvas.drawRoundRect(rect, r, r, strokePaint)

            // Inside head-unit screen: minimal CarPlay dock + active canvas bar
            val innerPad = context.dp(5).toFloat()
            fillPaint.color = if (linkState == LinkState.CONNECTED) okColor else trackColor
            val dockW = context.dp(8).toFloat()
            canvas.drawRect(
                rect.left + innerPad,
                rect.top + innerPad,
                rect.left + innerPad + dockW,
                rect.bottom - innerPad,
                fillPaint,
            )
            fillPaint.color =
                if (linkState == LinkState.CONNECTED) context.getColor(R.color.ui_ok_tint) else context.getColor(R.color.ui_field)
            canvas.drawRect(
                rect.left + innerPad + dockW + context.dp(3),
                rect.top + innerPad,
                rect.right - innerPad,
                rect.bottom - innerPad,
                fillPaint,
            )

            // Center signal conduit between Phone and Head Unit
            val lineStart = phoneRight + context.dp(10)
            val lineEnd = huLeft - context.dp(10)
            if (lineEnd > lineStart + context.dp(12)) {
                strokePaint.strokeWidth = context.dp(2).toFloat()
                if (linkState == LinkState.IDLE) {
                    strokePaint.color = trackColor
                    strokePaint.pathEffect = dashEffect
                    canvas.drawLine(lineStart, cy, lineEnd, cy, strokePaint)
                    strokePaint.pathEffect = null
                } else {
                    // Base rail
                    strokePaint.color = trackColor
                    strokePaint.pathEffect = null
                    canvas.drawLine(lineStart, cy, lineEnd, cy, strokePaint)

                    // Active fill or traveling copper/emerald signal packet
                    if (linkState == LinkState.CONNECTED) {
                        strokePaint.color = okColor
                        canvas.drawLine(lineStart, cy, lineEnd, cy, strokePaint)
                    }
                    val span = lineEnd - lineStart
                    val pulseLen = (span * 0.28f).coerceAtLeast(context.dp(18).toFloat())
                    val headX = lineStart + (span + pulseLen) * pulsePhase
                    val segStart = (headX - pulseLen).coerceIn(lineStart, lineEnd)
                    val segEnd = headX.coerceIn(lineStart, lineEnd)
                    if (segEnd > segStart) {
                        strokePaint.color = if (linkState == LinkState.CONNECTED) textColor else accentColor
                        strokePaint.strokeWidth = context.dp(3).toFloat()
                        canvas.drawLine(segStart, cy, segEnd, cy, strokePaint)
                    }
                }

                // Precision directional chevron at receiving end
                val tipX = lineEnd + context.dp(2)
                val chev = context.dp(4).toFloat()
                arrowPath.reset()
                arrowPath.moveTo(tipX - chev, cy - chev)
                arrowPath.lineTo(tipX, cy)
                arrowPath.lineTo(tipX - chev, cy + chev)
                strokePaint.color = activeColor
                strokePaint.strokeWidth = context.dp(2).toFloat()
                strokePaint.pathEffect = null
                canvas.drawPath(arrowPath, strokePaint)

                // Center monospace bridge badge above/below conduit
                labelPaint.textSize = context.dp(9).toFloat()
                labelPaint.color = activeColor
                labelPaint.letterSpacing = 0.14f
                val protocolTag =
                    when (linkState) {
                        LinkState.IDLE -> "CARLIFE  ·  IAP2 / AIRPLAY"
                        LinkState.CONNECTING -> "HANDSHAKING  ·  BRIDGE ACTIVE"
                        LinkState.CONNECTED -> "LIVE STREAM  ·  AIRPLAY LINKED"
                    }
                canvas.drawText(protocolTag, (lineStart + lineEnd) / 2f, h - context.dp(4), labelPaint)
            }

            // Hardware node captions aligned under icons
            labelPaint.textSize = context.dp(9).toFloat()
            labelPaint.color = secondaryColor
            labelPaint.letterSpacing = 0.08f
            canvas.drawText("CARWITH", (phoneLeft + phoneRight) / 2f + context.dp(4), h - context.dp(4), labelPaint)
            canvas.drawText("CARPLAY", (huLeft + huRight) / 2f, h - context.dp(4), labelPaint)
        }
    }
