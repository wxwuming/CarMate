/** 车库与连接准备页（Garage）：清晰管理目标车机、自动探测、热点凭据、网络偏好与辅助权限。 */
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wxwuming.carmate.R
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryDivider
import com.wxwuming.carmate.ui.compose.components.AiryNavRow
import com.wxwuming.carmate.ui.compose.components.AirySectionHeader
import com.wxwuming.carmate.ui.compose.components.AirySwitchRow
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.state.CarMateActions
import com.wxwuming.carmate.ui.compose.state.CarMateUiState
import com.wxwuming.carmate.ui.compose.theme.CarMateColors

@Composable
fun GarageScreen(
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
        Column {
            Text(
                text = stringResource(R.string.garage_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.garage_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }

        // ---- 我的车机 ----
        AirySectionHeader(title = stringResource(R.string.garage_section_vehicle))
        AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            AiryNavRow(
                title = stringResource(R.string.main_bt_title),
                subtitle = state.btDesc.ifBlank { stringResource(R.string.ma_bt_none) },
                icon = Icons.Rounded.Bluetooth,
                iconTone = if (state.btBadgeReady) AiryTone.OK else AiryTone.WARN,
                badgeText = state.btBadgeText.takeIf { it.isNotBlank() },
                badgeTone = if (state.btBadgeReady) AiryTone.OK else AiryTone.WARN,
                trailingText = if (state.btPickVisible) stringResource(R.string.main_pick_device) else null,
                onClick = actions::onPickTargetDevice,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.main_detection_title),
                subtitle = state.receiverDetectionDesc.ifBlank { stringResource(R.string.main_detection_idle) },
                icon = Icons.Rounded.AutoAwesome,
                iconTone = AiryTone.ACCENT,
                onClick = actions::onOpenReceiverDetection,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.main_vehicle_title),
                subtitle = state.vehiclePresetDesc.ifBlank { stringResource(R.string.main_vehicle_auto) },
                icon = Icons.Rounded.DirectionsCar,
                iconTone = AiryTone.NEUTRAL,
                onClick = actions::onOpenVehiclePreset,
            )
            if (state.usesCarWith) {
                AiryDivider()
                AiryNavRow(
                    title = stringResource(R.string.garage_carwith_settings),
                    subtitle = stringResource(R.string.car_source_current, state.videoSourceLabel),
                    icon = Icons.Rounded.Tune,
                    iconTone = AiryTone.NEUTRAL,
                    onClick = actions::onOpenCarWithSettings,
                )
            }
        }

        // ---- 热点、音频与网络 ----
        AirySectionHeader(title = stringResource(R.string.garage_section_network))
        AiryCard(padding = PaddingValues(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = palette.accentText,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.main_hotspot_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = actions::onOpenWlanSettings,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, palette.border),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentText),
                ) {
                    Text(
                        text = stringResource(R.string.garage_open_wlan),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.hotspotSsid,
                onValueChange = actions::onHotspotSsidChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.garage_hotspot_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                },
                shape = RoundedCornerShape(14.dp),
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

            Spacer(Modifier.height(10.dp))
            AiryDivider()

            AiryNavRow(
                title = stringResource(R.string.main_audio_title),
                subtitle = state.audioDesc,
                icon = Icons.Rounded.GraphicEq,
                iconTone = if (state.audioReady) AiryTone.OK else AiryTone.ACCENT,
                trailingText = state.audioActionText,
                showChevron = false,
                onClick = actions::onAudioAction,
            )
            AiryDivider()
            AirySwitchRow(
                title = stringResource(R.string.main_internet_network_title),
                subtitle = state.networkPrefDesc,
                icon = Icons.Rounded.Public,
                checked = state.carNetworkPreferred,
                onCheckedChange = actions::onToggleCarNetwork,
            )
        }

        // ---- 身份与辅助权限 ----
        AirySectionHeader(title = stringResource(R.string.garage_section_identity))
        AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            AiryNavRow(
                title = stringResource(R.string.garage_shizuku_title),
                subtitle = state.shizukuStatusText,
                icon = Icons.Rounded.Security,
                iconTone = if (state.shizukuReady) AiryTone.OK else AiryTone.WARN,
                badgeText = state.shizukuBadgeText.takeIf { it.isNotBlank() },
                badgeTone = if (state.shizukuReady) AiryTone.OK else AiryTone.WARN,
                onClick = actions::onOpenShizuku,
            )
            AiryDivider()
            AiryNavRow(
                title = stringResource(R.string.main_bt_identity_title),
                subtitle = state.btIdentityDesc,
                icon = Icons.Rounded.Fingerprint,
                iconTone = if (state.btIdentityReady) AiryTone.OK else AiryTone.WARN,
                badgeText = state.btIdentityBadgeText.takeIf { it.isNotBlank() },
                badgeTone = if (state.btIdentityReady) AiryTone.OK else AiryTone.WARN,
                onClick = actions::onEditBtIdentity,
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}
