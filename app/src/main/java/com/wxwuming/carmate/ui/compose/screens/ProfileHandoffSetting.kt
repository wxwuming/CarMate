/** 电话蓝牙交接设置的目标核对与按需授权；不执行连接或断开操作。 */
package com.wxwuming.carmate.ui.compose.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.wxwuming.carmate.R
import com.wxwuming.carmate.bt.AutoConnectPrefs
import com.wxwuming.carmate.bt.TargetDevicePrefs

/**
 * 创建现有交接开关的授权操作。
 * @param onChanged 已保存的设置值回调。
 * @param notifyUser 显示本地化设置结果。
 * @return 开关变更处理，不自动修改目标或授予权限。
 */
@Composable
internal fun rememberProfileHandoffChange(
    onChanged: (Boolean) -> Unit,
    notifyUser: (String) -> Unit,
): (Boolean) -> Unit {
    val context = LocalContext.current

    /** 保存并同步当前设置；@param enabled 选择值；@return 无返回值。 */
    fun save(enabled: Boolean) {
        AutoConnectPrefs.setDisconnectProfilesBeforeConnect(context, enabled)
        onChanged(enabled)
        notifyUser(context.getString(if (enabled) R.string.sf_disconnect_bt_profiles_on else R.string.sf_disconnect_bt_profiles_off))
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && TargetDevicePrefs.get(context) != null) {
                save(true)
            } else {
                save(false)
                val message = if (granted) R.string.cds_bt_detach_target_required else R.string.cds_bt_detach_phone_required
                notifyUser(context.getString(message))
            }
        }
    return { enabled ->
        when {
            !enabled -> save(false)
            TargetDevicePrefs.get(context) == null -> notifyUser(context.getString(R.string.cds_bt_detach_target_required))
            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.READ_PHONE_STATE)
            else -> save(true)
        }
    }
}
