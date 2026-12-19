/** 应用设置页（Settings）：精简行车体验、直达分层车机显示设置、语言与更新。 */
package com.wxwuming.carmate.ui.compose.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.R
import com.wxwuming.carmate.settings.AppThemePrefs
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryDivider
import com.wxwuming.carmate.ui.compose.components.AiryNavRow
import com.wxwuming.carmate.ui.compose.components.AiryPill
import com.wxwuming.carmate.ui.compose.components.AirySectionHeader
import com.wxwuming.carmate.ui.compose.components.AirySegmentedControl
import com.wxwuming.carmate.ui.compose.components.AirySwitchRow
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.theme.CarMateColors

@Composable
fun SettingsScreen(
    state: CarMateUiState,
    actions: CarMateActions,
    modifier: Modifier = Modifier,
) {
    val palette = CarMateColors.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 品牌头与版本号
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            if (state.appVersionLabel.isNotBlank()) {
                AiryPill(text = state.appVersionLabel, tone = AiryTone.ACCENT)
            }
        }

        // ---- 核心车机显示与声音设置入口 ----
        AirySectionHeader(title = stringResource(R.string.settings_section_display))
        AiryCard(
            padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            borderColor = palette.accent.copy(alpha = 0.28f),
        ) {
            AiryNavRow(
                title = stringResource(R.string.settings_car_display_title),
                subtitle = stringResource(R.string.settings_car_display_desc),
                icon = Icons.Rounded.DisplaySettings,
                iconTone = AiryTone.ACCENT,
                onClick = actions::onOpenCarDisplaySettings,
            )
        }

        // ---- 行车体验 ----
        AirySectionHeader(title = stringResource(R.string.settings_section_drive))
        AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            AirySwitchRow(
                title = stringResource(R.string.main_always_on_title),
                subtitle = stringResource(R.string.main_always_on_desc),
                icon = Icons.Rounded.ScreenLockPortrait,
                checked = state.alwaysOnEnabled,
                onCheckedChange = actions::onToggleAlwaysOn,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.settings_dim_now_title),
                subtitle = stringResource(R.string.settings_dim_now_desc),
                icon = Icons.Rounded.Brightness2,
                iconTone = AiryTone.NEUTRAL,
                onClick = actions::onDimNow,
            )
            AiryDivider()
            AirySwitchRow(
                title = stringResource(R.string.main_auto_play_title),
                subtitle = stringResource(R.string.main_auto_play_desc),
                icon = Icons.Rounded.MusicNote,
                checked = state.autoPlayMusicEnabled,
                onCheckedChange = actions::onToggleAutoPlayMusic,
            )
        }

        // ---- 外观与关于 ----
        AirySectionHeader(title = stringResource(R.string.settings_section_app))
        AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text(
                    text = stringResource(R.string.settings_app_theme_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.settings_app_theme_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                AirySegmentedControl(
                    options =
                        listOf(
                            AppThemePrefs.Mode.SYSTEM to stringResource(R.string.settings_theme_system),
                            AppThemePrefs.Mode.LIGHT to stringResource(R.string.settings_theme_light),
                            AppThemePrefs.Mode.DARK to stringResource(R.string.settings_theme_dark),
                        ),
                    selected = state.appThemeMode,
                    onSelect = actions::onSelectAppTheme,
                )
            }
            Spacer(Modifier.height(6.dp))
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.language_title),
                subtitle = state.languageLabel,
                icon = Icons.Rounded.Language,
                iconTone = AiryTone.NEUTRAL,
                onClick = actions::onPickLanguage,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.update_title),
                subtitle = stringResource(R.string.main_update_desc),
                icon = Icons.Rounded.SystemUpdate,
                iconTone = AiryTone.ACCENT,
                onClick = actions::onCheckUpdates,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.main_disclaimer_title),
                subtitle = stringResource(R.string.main_disclaimer_desc),
                icon = Icons.Rounded.Gavel,
                iconTone = AiryTone.NEUTRAL,
                onClick = actions::onOpenDisclaimer,
            )
        }

        // ---- 远程调试专有入口（仅 remote 变体可见）----
        if (state.showRemoteBridgeEntry || state.showWiredUsbEntry) {
            AirySectionHeader(title = stringResource(R.string.settings_section_remote))
            AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                if (state.showRemoteBridgeEntry) {
                    AiryNavRow(
                        title = stringResource(R.string.main_bridge_title),
                        subtitle = stringResource(R.string.main_bridge_desc),
                        icon = Icons.Rounded.CloudSync,
                        iconTone = AiryTone.ACCENT,
                        onClick = actions::onOpenRemoteBridge,
                    )
                }
                if (state.showRemoteBridgeEntry && state.showWiredUsbEntry) {
                    AiryDivider()
                }
                if (state.showWiredUsbEntry) {
                    AiryNavRow(
                        title = stringResource(R.string.main_wired_title),
                        subtitle = stringResource(R.string.main_wired_desc),
                        icon = Icons.Rounded.Usb,
                        iconTone = AiryTone.WARN,
                        onClick = actions::onOpenWiredUsb,
                    )
                }
            }
        }

        // 轻盈品牌脚注
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.field.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_carmate_badge),
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${stringResource(R.string.app_name)} ${state.appVersionLabel} · wxwuming",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
