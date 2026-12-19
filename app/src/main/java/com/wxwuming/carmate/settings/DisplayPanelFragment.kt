/** 车机显示设置面板：由 Compose [CarDisplaySettingsScreen] 承载，并保留自动连接关停时序门面。 */
package com.wxwuming.carmate.settings

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.bt.AutoConnectPrefs
import com.wxwuming.carmate.ui.compose.screens.CarDisplaySettingsScreen
import com.wxwuming.carmate.ui.compose.theme.CarMateTheme

/**
 * 车机显示与声音设置面板：托管 Jetpack Compose 分层设置界面，
 * 同时通过 [applyAutoConnect] 维持 `AutoConnectLifecycleTest` 锁定的关停时序契约。
 */
class DisplayPanelFragment : SettingsPanelFragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                CarMateTheme {
                    CarDisplaySettingsScreen(
                        onBack = null,
                        onFeedback = { hostToast(it) },
                    )
                }
            }
        }

    override fun onViewCreated(view: View) = Unit

    companion object {
        /** 写自动连接偏好：关闭时必须先通知 [SessionController] 取消排队请求，再落盘偏好。 */
        fun applyAutoConnect(
            ctx: Context,
            enabled: Boolean,
        ) {
            if (!enabled) SessionController.onAutoConnectDisabled()
            AutoConnectPrefs.setEnabled(ctx, enabled)
        }
    }
}
