/** 诊断与日志工作台（Lab）：脱敏报告一键导出、专项探测、带过滤的实时 Compose 日志控制台与 Shell 状态。 */
package com.wxwuming.carmate.ui.compose.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryDivider
import com.wxwuming.carmate.ui.compose.components.AiryNavRow
import com.wxwuming.carmate.ui.compose.components.AiryPill
import com.wxwuming.carmate.ui.compose.components.AirySectionHeader
import com.wxwuming.carmate.ui.compose.components.AirySwitchRow
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.theme.CarMateColors

@Composable
fun LabScreen(
    state: CarMateUiState,
    actions: CarMateActions,
    modifier: Modifier = Modifier,
) {
    val palette = CarMateColors.current
    var selectedTag by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var followLatest by remember { mutableStateOf(true) }
    var shellExpanded by remember { mutableStateOf(false) }

    val filteredLines =
        remember(state.logLines, selectedTag, searchQuery) {
            state.logLines.filter { line ->
                val matchesTag =
                    when (selectedTag) {
                        "ALL" -> true
                        "ERR" ->
                            line.contains("ERROR", ignoreCase = true) ||
                                line.contains("FAIL", ignoreCase = true) ||
                                line.contains("失败") ||
                                line.contains("异常") ||
                                line.contains("✗")
                        else -> line.contains(selectedTag, ignoreCase = true)
                    }
                val matchesSearch = searchQuery.isBlank() || line.contains(searchQuery.trim(), ignoreCase = true)
                matchesTag && matchesSearch
            }
        }
    val logListState = rememberLazyListState()
    LaunchedEffect(filteredLines.size, followLatest) {
        if (followLatest && filteredLines.isNotEmpty()) {
            logListState.scrollToItem(filteredLines.lastIndex)
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = stringResource(R.string.lab_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.lab_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }

        // ---- 脱敏诊断报告导出主卡 ----
        AiryCard(
            containerColor = palette.card,
            borderColor = palette.accent.copy(alpha = 0.25f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = palette.accentText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lab_export_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.lab_export_card_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { actions.onExportDiagnostics(false) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccent,
                        ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                ) {
                    Text(stringResource(R.string.lab_export_recent), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { actions.onExportDiagnostics(true) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, palette.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                ) {
                    Text(stringResource(R.string.lab_export_all), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // ---- 专项探测 ----
        AirySectionHeader(title = stringResource(R.string.lab_section_probes))
        AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            AiryNavRow(
                title = stringResource(R.string.carlife_self_test_title),
                subtitle = state.carLifeSelfTestDesc,
                icon = Icons.Rounded.BugReport,
                iconTone = if (state.carLifeSelfTestRunning) AiryTone.OK else AiryTone.NEUTRAL,
                trailingText =
                    stringResource(
                        if (state.carLifeSelfTestRunning) R.string.carlife_self_test_stop else R.string.carlife_self_test_start,
                    ),
                showChevron = false,
                onClick = actions::onToggleCarLifeSelfTest,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.carlife_hu_bridge_title),
                subtitle = state.externalHuDesc,
                icon = Icons.Rounded.Sensors,
                iconTone = if (state.externalHuRunning) AiryTone.ACCENT else AiryTone.NEUTRAL,
                trailingText =
                    stringResource(
                        if (state.externalHuRunning) R.string.carlife_hu_bridge_stop else R.string.carlife_hu_bridge_start,
                    ),
                showChevron = false,
                onClick = actions::onToggleExternalHu,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.diag_notification_access_title),
                subtitle = state.notificationAccessDesc,
                icon = Icons.Rounded.NotificationsActive,
                iconTone = if (state.notificationAccessGranted) AiryTone.OK else AiryTone.WARN,
                badgeText =
                    stringResource(
                        if (state.notificationAccessGranted) R.string.main_badge_ready else R.string.ma_badge_not_ready,
                    ),
                badgeTone = if (state.notificationAccessGranted) AiryTone.OK else AiryTone.WARN,
                onClick = actions::onOpenNotificationAccess,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.btsnoop_title),
                subtitle = stringResource(R.string.btsnoop_entry_desc),
                icon = Icons.Rounded.BluetoothSearching,
                iconTone = AiryTone.ACCENT,
                onClick = actions::onOpenBtSnoop,
            )
            AiryDivider()
            AirySwitchRow(
                title = stringResource(R.string.cds_hid_raw_title),
                subtitle = stringResource(R.string.cds_hid_raw_sub),
                icon = Icons.Rounded.Keyboard,
                checked = state.hidRawLogEnabled,
                onCheckedChange = actions::onToggleHidRawLog,
            )
        }

        // ---- 实时日志控制台 ----
        AirySectionHeader(
            title = stringResource(R.string.lab_section_console),
            trailing = {
                Switch(
                    checked = state.logEnabled,
                    onCheckedChange = actions::onToggleLogEnabled,
                    colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = palette.onAccent,
                            checkedTrackColor = palette.accentFill,
                            uncheckedThumbColor = palette.card,
                            uncheckedTrackColor = palette.field,
                            uncheckedBorderColor = palette.border,
                        ),
                )
            },
        )
        AiryCard(padding = PaddingValues(14.dp)) {
            // 过滤标签行
            val tags =
                listOf(
                    "ALL" to stringResource(R.string.lab_filter_all),
                    "ERR" to stringResource(R.string.lab_filter_error),
                    "BT" to "BT",
                    "WIFI" to "WiFi",
                    "AIRPLAY" to "AirPlay",
                    "CARLIFE" to "CarLife",
                )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { (key, label) ->
                    val selected = selectedTag == key
                    AiryPill(
                        text = label,
                        tone = if (selected) AiryTone.ACCENT else AiryTone.NEUTRAL,
                        onClick = { selectedTag = key },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    placeholder = {
                        Text(
                            stringResource(R.string.lab_search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.border,
                            focusedContainerColor = palette.field,
                            unfocusedContainerColor = palette.field,
                            focusedTextColor = palette.text,
                            unfocusedTextColor = palette.text,
                        ),
                )
                IconButton(onClick = actions::onCopyLog) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = palette.textSecondary)
                }
                IconButton(onClick = actions::onClearLog) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = palette.textSecondary)
                }
                IconButton(onClick = { followLatest = !followLatest }) {
                    Icon(
                        Icons.Rounded.VerticalAlignBottom,
                        contentDescription = stringResource(R.string.lab_log_follow),
                        tint = if (followLatest) palette.accentText else palette.textMuted,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.field)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(10.dp),
            ) {
                if (filteredLines.isEmpty()) {
                    Text(
                        text = stringResource(R.string.lab_log_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(
                        state = logListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        items(filteredLines) { line ->
                            val lineColor =
                                when {
                                    line.contains("ERROR", true) ||
                                        line.contains("FAIL", true) ||
                                        line.contains("失败") ||
                                        line.contains("✗") -> palette.errorText
                                    line.contains("WARN", true) || line.contains("暂停") -> palette.warnText
                                    line.contains("✓") || line.contains("就绪") -> palette.okText
                                    else -> palette.text
                                }
                            Text(
                                text = line,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = lineColor,
                            )
                        }
                    }
                }
            }
        }

        // ---- 折叠式 Shell 状态卡 ----
        AiryCard(padding = PaddingValues(16.dp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { shellExpanded = !shellExpanded }
                        .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.lab_section_shell),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (shellExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = palette.textMuted,
                )
            }
            AnimatedVisibility(visible = shellExpanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.field)
                                .padding(12.dp),
                    ) {
                        Text(
                            text = state.shellStateText.ifBlank { stringResource(R.string.ma_shell_reading) },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = actions::onRefreshShellState,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.border),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lab_shell_refresh), fontWeight = FontWeight.Medium)
                        }
                        OutlinedButton(
                            onClick = actions::onResetShellState,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.error.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.errorText),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lab_shell_reset), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
