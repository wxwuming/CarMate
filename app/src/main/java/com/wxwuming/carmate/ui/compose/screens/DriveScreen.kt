/** 驾驶台主屏（Drive）：极简轻盈的单焦点连接体验，零配置干扰。 */
package com.wxwuming.carmate.ui.compose.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.R
import com.wxwuming.carmate.diagnostics.ConnectionProgress
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryDivider
import com.wxwuming.carmate.ui.compose.components.AiryPill
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.components.LinkOrbState
import com.wxwuming.carmate.ui.compose.components.LiveLinkOrbCanvas
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateDestination
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.state.ConnectionStepItem
import com.wxwuming.carmate.ui.compose.state.DriveConnectionState
import com.wxwuming.carmate.ui.compose.theme.CarMateColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveScreen(
    state: CarMateUiState,
    actions: CarMateActions,
    modifier: Modifier = Modifier,
) {
    var showReadinessSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= 660.dp
        if (wide) {
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .weight(0.95f)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DriveTopBar(
                        state = state,
                        onOpenTarget = actions::onPickTargetDevice,
                        onOpenReadiness = { showReadinessSheet = true },
                    )
                    DriveHeroStage(state = state, actions = actions, compact = true)
                    DrivePrimaryButton(state = state, onClick = actions::onPrimaryAction)
                }
                Column(
                    modifier =
                        Modifier
                            .weight(1.05f)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DriveDynamicDetails(state = state, actions = actions)
                    Spacer(Modifier.height(12.dp))
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DriveTopBar(
                    state = state,
                    onOpenTarget = actions::onPickTargetDevice,
                    onOpenReadiness = { showReadinessSheet = true },
                )
                DriveHeroStage(state = state, actions = actions, compact = false)
                DrivePrimaryButton(state = state, onClick = actions::onPrimaryAction)
                DriveDynamicDetails(state = state, actions = actions)
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showReadinessSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showReadinessSheet = false },
            sheetState = sheetState,
            containerColor = CarMateColors.current.card,
            contentColor = CarMateColors.current.text,
        ) {
            ReadinessSheetContent(
                state = state,
                onDismiss = { showReadinessSheet = false },
                onAction = { itemId ->
                    showReadinessSheet = false
                    when (itemId) {
                        "source" -> if (state.usesCarWith) actions.onOpenCarWithSettings() else actions.onOpenShizuku()
                        "bt" -> actions.onPickTargetDevice()
                        "wifi" -> actions.onSelectDestination(CarMateDestination.GARAGE)
                        "audio" -> actions.onAudioAction()
                    }
                },
            )
        }
    }
}

@Composable
private fun DriveTopBar(
    state: CarMateUiState,
    onOpenTarget: () -> Unit,
    onOpenReadiness: () -> Unit,
) {
    val palette = CarMateColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.border),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_carmate_badge),
                    contentDescription = stringResource(R.string.app_name),
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.padding(6.dp).size(22.dp),
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.text,
                )
                if (state.deviceSubtitle.isNotBlank()) {
                    Text(
                        text = state.deviceSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        AiryPill(
            text = stringResource(R.string.drive_ready_badge, state.readyCount),
            tone = if (state.readyCount >= 4) AiryTone.OK else AiryTone.WARN,
            dot = true,
            onClick = onOpenReadiness,
        )
    }

    Spacer(Modifier.height(4.dp))

    // 轻量当前车机目标胶囊
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val targetLabel = state.targetDeviceName ?: stringResource(R.string.drive_target_unselected)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onOpenTarget),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = if (state.targetDeviceName != null) palette.accentText else palette.textMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (state.connectionState == DriveConnectionState.IDLE && state.videoSourceLabel.isNotBlank()) {
            AiryPill(
                text = stringResource(R.string.drive_source_pill, state.videoSourceLabel),
                tone = AiryTone.NEUTRAL,
                onClick = {},
            )
        }
    }
}

@Composable
private fun DriveHeroStage(
    state: CarMateUiState,
    actions: CarMateActions,
    compact: Boolean,
) {
    val palette = CarMateColors.current
    val orbState =
        when {
            state.heroWarning -> LinkOrbState.WARNING
            state.connectionState == DriveConnectionState.CONNECTED -> LinkOrbState.CONNECTED
            state.connectionState == DriveConnectionState.CONNECTING -> LinkOrbState.CONNECTING
            else -> LinkOrbState.IDLE
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, palette.border),
        color = palette.card,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(palette.heroGlowTop, palette.heroGlowBottom),
                        ),
                    ).padding(horizontal = 22.dp, vertical = if (compact) 18.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LiveLinkOrbCanvas(
                state = orbState,
                modifier = Modifier.size(if (compact) 128.dp else 164.dp),
            )

            Spacer(Modifier.height(if (compact) 10.dp else 16.dp))

            Text(
                text = state.heroTitle.ifBlank { stringResource(R.string.main_hero_idle) },
                style = MaterialTheme.typography.headlineSmall,
                color = if (state.heroWarning) palette.errorText else palette.text,
                textAlign = TextAlign.Center,
            )

            if (state.heroSubtitle.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.heroSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }

            if (state.connectionState == DriveConnectionState.CONNECTING || state.startupCheckRunning) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.65f)
                            .height(4.dp)
                            .clip(CircleShape),
                    color = palette.accent,
                    trackColor = palette.field,
                )
            }

            if (state.connectionState == DriveConnectionState.IDLE && state.videoSourceLabel.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.field,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = actions::onPickVideoSource),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = palette.accentText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.car_source_current, state.videoSourceLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.text,
                        )
                    }
                }
            }

            if (state.connectionState == DriveConnectionState.CONNECTED) {
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.liveStatsText.isNotBlank()) {
                        AiryPill(
                            text = state.liveStatsText,
                            tone = AiryTone.OK,
                            dot = true,
                        )
                    }
                    if (state.audioTagText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (state.audioActive) palette.okTint else palette.field,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.audioActive) Icons.Rounded.GraphicEq else Icons.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = if (state.audioActive) palette.okText else palette.textMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = state.audioTagText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (state.audioActive) palette.okText else palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivePrimaryButton(
    state: CarMateUiState,
    onClick: () -> Unit,
) {
    val palette = CarMateColors.current
    val shape = RoundedCornerShape(999.dp)
    when (state.connectionState) {
        DriveConnectionState.IDLE -> {
            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = shape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = palette.accentFill,
                        contentColor = palette.onAccent,
                    ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.main_cta_start),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        DriveConnectionState.CONNECTING -> {
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = shape,
                border = BorderStroke(1.2.dp, palette.accent),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.accentTint,
                        contentColor = palette.accentText,
                    ),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ma_cancel_connect),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        DriveConnectionState.CONNECTED -> {
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = shape,
                border = BorderStroke(1.2.dp, palette.error),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.errorTint,
                        contentColor = palette.errorText,
                    ),
            ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ma_cta_disconnect),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriveDynamicDetails(
    state: CarMateUiState,
    actions: CarMateActions,
) {
    val palette = CarMateColors.current

    // 车机借屏恢复条
    AnimatedVisibility(
        visible = state.connectionState == DriveConnectionState.CONNECTED && state.screenBorrowed,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        AiryCard(
            containerColor = palette.warnTint,
            borderColor = palette.warn.copy(alpha = 0.35f),
            onClick = actions::onReclaimScreen,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.warnText)
                Text(
                    text = stringResource(R.string.hero_screen_borrowed_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.warnText,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    // 自动重连熔断指引卡
    AnimatedVisibility(
        visible = state.showReconnectGuidance,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        AiryCard(
            containerColor = palette.warnTint,
            borderColor = palette.warn.copy(alpha = 0.35f),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = palette.warnText,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp),
                )
                Text(
                    text = stringResource(R.string.main_reconnect_guidance),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.warnText,
                )
            }
        }
    }

    // 快捷动作胶囊（已连接时：假息屏；有残留屏时：清理残留屏；有诊断记录时：快速导出）
    val showQuickRow =
        state.connectionState == DriveConnectionState.CONNECTED ||
            state.residualDisplayCount > 0 ||
            state.hasDiagnosticReport
    if (showQuickRow) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.connectionState == DriveConnectionState.CONNECTED) {
                QuickActionChip(
                    icon = Icons.Rounded.Brightness2,
                    label = stringResource(R.string.drive_quick_dim),
                    tone = AiryTone.NEUTRAL,
                    onClick = actions::onDimNow,
                )
            }
            if (state.residualDisplayCount > 0) {
                QuickActionChip(
                    icon = Icons.Rounded.LayersClear,
                    label = stringResource(R.string.drive_quick_cleanup),
                    tone = AiryTone.WARN,
                    onClick = actions::onCleanResidualDisplays,
                )
            }
            if (state.hasDiagnosticReport) {
                QuickActionChip(
                    icon = Icons.Rounded.FileUpload,
                    label = stringResource(R.string.drive_quick_export),
                    tone = AiryTone.ACCENT,
                    onClick = { actions.onExportDiagnostics(false) },
                )
            }
        }
    }

    // 7 阶段连接进度卡（仅在有进度快照时展示）
    if (state.progressSteps.isNotEmpty()) {
        AiryCard(padding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.drive_stage_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textSecondary,
                )
                if (state.diagnosticSummary.isNotBlank()) {
                    Text(
                        text = state.diagnosticSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ConnectionStepperBar(steps = state.progressSteps)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.progressSteps.forEach { step ->
                    val tone =
                        when (step.state) {
                            ConnectionProgress.StepState.DONE -> AiryTone.OK
                            ConnectionProgress.StepState.ACTIVE -> AiryTone.ACCENT
                            ConnectionProgress.StepState.FAILED -> AiryTone.ERROR
                            ConnectionProgress.StepState.STOPPED -> AiryTone.WARN
                            ConnectionProgress.StepState.PENDING -> AiryTone.NEUTRAL
                        }
                    AiryPill(
                        text = step.label,
                        tone = tone,
                        dot = step.state == ConnectionProgress.StepState.ACTIVE || step.state == ConnectionProgress.StepState.FAILED,
                    )
                }
            }
            if (state.progressDetail.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.progressDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ConnectionStepperBar(steps: List<ConnectionStepItem>) {
    val palette = CarMateColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        steps.forEach { step ->
            val targetColor =
                when (step.state) {
                    ConnectionProgress.StepState.DONE -> palette.ok
                    ConnectionProgress.StepState.ACTIVE -> palette.accent
                    ConnectionProgress.StepState.FAILED -> palette.error
                    ConnectionProgress.StepState.STOPPED -> palette.warn
                    ConnectionProgress.StepState.PENDING -> palette.border
                }
            val color by animateColorAsState(targetColor, tween(240), label = "stepBar")
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(color),
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tone: AiryTone,
    onClick: () -> Unit,
) {
    val palette = CarMateColors.current
    val (bg, border, fg) =
        when (tone) {
            AiryTone.ACCENT -> Triple(palette.accentTint, palette.accent.copy(alpha = 0.25f), palette.accentText)
            AiryTone.WARN -> Triple(palette.warnTint, palette.warn.copy(alpha = 0.28f), palette.warnText)
            else -> Triple(palette.card, palette.border, palette.text)
        }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
private fun ReadinessSheetContent(
    state: CarMateUiState,
    onDismiss: () -> Unit,
    onAction: (String) -> Unit,
) {
    val palette = CarMateColors.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.drive_ready_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            AiryPill(
                text = "${state.readyCount}/4",
                tone = if (state.readyCount >= 4) AiryTone.OK else AiryTone.WARN,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.drive_ready_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        state.readinessItems.forEachIndexed { index, item ->
            if (index > 0) AiryDivider()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onAction(item.id) }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (item.ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (item.ready) palette.ok else palette.warn,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    if (item.detail.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                AiryPill(
                    text = stringResource(if (item.ready) R.string.drive_status_done else R.string.drive_status_pending),
                    tone = if (item.ready) AiryTone.OK else AiryTone.WARN,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, palette.border),
        ) {
            Text(text = stringResource(R.string.action_close), color = palette.text)
        }
    }
}
