/** CarMate 简约轻盈（Airy Minimalist）基础可复用 Compose 组件库。 */
package com.wxwuming.carmate.ui.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.ui.compose.theme.CarMateColors
import kotlin.math.PI
import kotlin.math.sin

/** 语义色调。 */
enum class AiryTone {
    NEUTRAL,
    ACCENT,
    OK,
    WARN,
    ERROR,
}

/** 轻盈留白卡片：微细 1dp 边框 + 纯净表面，无厚重阴影。 */
@Composable
fun AiryCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    containerColor: Color = CarMateColors.current.card,
    borderColor: Color = CarMateColors.current.border,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content,
        )
    }
}

/** 分组小节标题：克制留白、低噪引导。 */
@Composable
fun AirySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = CarMateColors.current.textSecondary,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CarMateColors.current.textMuted,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 轻柔卡片内分隔线。 */
@Composable
fun AiryDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(vertical = 4.dp),
        thickness = 1.dp,
        color = CarMateColors.current.border.copy(alpha = 0.7f),
    )
}

/** 状态胶囊：轻底色 + 高对比文字。 */
@Composable
fun AiryPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: AiryTone = AiryTone.NEUTRAL,
    dot: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val palette = CarMateColors.current
    val (bg, fg, dotColor) =
        when (tone) {
            AiryTone.NEUTRAL -> Triple(palette.field, palette.textSecondary, palette.textMuted)
            AiryTone.ACCENT -> Triple(palette.accentTint, palette.accentText, palette.accent)
            AiryTone.OK -> Triple(palette.okTint, palette.okText, palette.ok)
            AiryTone.WARN -> Triple(palette.warnTint, palette.warnText, palette.warn)
            AiryTone.ERROR -> Triple(palette.errorTint, palette.errorText, palette.error)
        }
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier =
            modifier
                .clip(shape)
                .background(bg)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) {
            Box(
                modifier =
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 轻盈图标徽章（用于设置项与车库卡片左侧）。 */
@Composable
fun AiryIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: AiryTone = AiryTone.NEUTRAL,
    size: Dp = 38.dp,
) {
    val palette = CarMateColors.current
    val (bg, tint) =
        when (tone) {
            AiryTone.NEUTRAL -> palette.field to palette.textSecondary
            AiryTone.ACCENT -> palette.accentTint to palette.accentText
            AiryTone.OK -> palette.okTint to palette.okText
            AiryTone.WARN -> palette.warnTint to palette.warnText
            AiryTone.ERROR -> palette.errorTint to palette.errorText
        }
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 通用导航/操作列表行。 */
@Composable
fun AiryNavRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTone: AiryTone = AiryTone.NEUTRAL,
    badgeText: String? = null,
    badgeTone: AiryTone = AiryTone.NEUTRAL,
    trailingText: String? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = CarMateColors.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AiryIconBadge(icon = icon, tone = iconTone)
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!badgeText.isNullOrBlank()) {
                    AiryPill(text = badgeText, tone = badgeTone)
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = palette.accentText,
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 开关设置行：人话标题 + 简明说明 + M3 轻盈开关。 */
@Composable
fun AirySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTone: AiryTone = if (checked) AiryTone.ACCENT else AiryTone.NEUTRAL,
    enabled: Boolean = true,
) {
    val palette = CarMateColors.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 4.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AiryIconBadge(icon = icon, tone = iconTone)
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) palette.text else palette.textMuted,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accentFill,
                    uncheckedThumbColor = palette.card,
                    uncheckedTrackColor = palette.field,
                    uncheckedBorderColor = palette.border,
                ),
        )
    }
}

/** 轻盈分段选择器：单行胶囊容器 + 平滑高亮切换。 */
@Composable
fun <T> AirySegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CarMateColors.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.field)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) palette.card else Color.Transparent,
                animationSpec = tween(180),
                label = "segBg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) palette.accentText else palette.textSecondary,
                animationSpec = tween(180),
                label = "segFg",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .then(
                            if (isSelected) {
                                Modifier.border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            },
                        ).clickable { onSelect(value) }
                        .padding(vertical = 9.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 带实时数值标签的滑条设置块。 */
@Composable
fun AirySliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    subtitle: String? = null,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val palette = CarMateColors.current
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
                modifier = Modifier.weight(1f),
            )
            AiryPill(text = valueLabel, tone = AiryTone.ACCENT)
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        Spacer(Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors =
                SliderDefaults.colors(
                    thumbColor = palette.accentFill,
                    activeTrackColor = palette.accentFill,
                    inactiveTrackColor = palette.border,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
        )
    }
}

/** 轻盈连接呼吸球可视化（首页视觉焦点）：待机静谧雾环、连接中地平线波纹、已连接青翠柔和呼吸光晕。 */
enum class LinkOrbState {
    IDLE,
    CONNECTING,
    CONNECTED,
    WARNING,
}

@Composable
fun LiveLinkOrbCanvas(
    state: LinkOrbState,
    modifier: Modifier = Modifier,
) {
    val palette = CarMateColors.current
    val targetCore =
        when (state) {
            LinkOrbState.IDLE -> palette.textMuted
            LinkOrbState.CONNECTING -> palette.accent
            LinkOrbState.CONNECTED -> palette.ok
            LinkOrbState.WARNING -> palette.error
        }
    val coreColor by animateColorAsState(targetCore, tween(380), label = "orbCore")
    val transition = rememberInfiniteTransition(label = "orbAnim")
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = if (state == LinkOrbState.CONNECTING) 1800 else 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "breathe",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        label = "phase",
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val minDim = size.minDimension
        val baseRadius = minDim * 0.23f

        // 柔和径向光晕
        val haloRadius = baseRadius * (2.15f + 0.25f * breathe)
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            coreColor.copy(alpha = if (state == LinkOrbState.IDLE) 0.10f else 0.20f),
                            coreColor.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                    center = Offset(cx, cy),
                    radius = haloRadius,
                ),
            radius = haloRadius,
            center = Offset(cx, cy),
        )

        // 连接中：两道扩散涟漪环
        if (state == LinkOrbState.CONNECTING) {
            listOf(phase, (phase + 0.5f) % 1f).forEach { p ->
                val r = baseRadius * (1.05f + p * 1.15f)
                drawCircle(
                    color = coreColor.copy(alpha = (1f - p) * 0.35f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
        }

        // 外轨道微细圆环
        drawCircle(
            color = palette.border.copy(alpha = if (state == LinkOrbState.IDLE) 0.9f else 0.55f),
            radius = baseRadius * 1.52f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )

        // 中层呼吸圆环
        drawCircle(
            color = coreColor.copy(alpha = if (state == LinkOrbState.IDLE) 0.20f else 0.38f),
            radius = baseRadius * (1.16f + 0.06f * breathe),
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx()),
        )

        // 中心通透球体
        drawCircle(
            color = palette.card,
            radius = baseRadius,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = coreColor.copy(alpha = 0.14f),
            radius = baseRadius,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = coreColor.copy(alpha = 0.85f),
            radius = baseRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx()),
        )

        // 中心桥接符号（简约圆弧 + 指向流线）
        val iconR = baseRadius * 0.44f
        drawArc(
            color = palette.text.copy(alpha = if (state == LinkOrbState.IDLE) 0.72f else 0.92f),
            startAngle = 115f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(cx - iconR, cy - iconR),
            size =
                androidx.compose.ui.geometry
                    .Size(iconR * 2f, iconR * 2f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
        val waveShift =
            if (state == LinkOrbState.CONNECTED) {
                sin(phase * 2f * PI.toFloat()) * 1.5.dp.toPx()
            } else {
                0f
            }
        drawLine(
            color = coreColor,
            start = Offset(cx - iconR * 0.15f, cy),
            end = Offset(cx + iconR * 0.78f + waveShift, cy),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = coreColor,
            radius = 2.6.dp.toPx(),
            center = Offset(cx - iconR * 0.22f, cy),
        )
    }
}
