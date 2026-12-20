/** 车机 HFP/A2DP 交接前的只读电话与轮次守卫，不申请焦点、不修改系统蓝牙策略。 */
package com.wxwuming.carmate.bt

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.telecom.TelecomManager

/**
 * 一次释放调用前的非身份事实。
 * @constructor 保存当前可核验状态。
 * @param selected 当前设备是否仍是明确目标。
 * @param current 当前连接轮次是否仍可继续。
 * @param permission 电话状态权限是否已授权。
 * @param inCall 系统是否有来电或通话，无法读取时为空。
 * @param audioNormal 系统音频是否处于普通模式，无法读取时为空。
 * @param scoActive HFP语音音频是否在线，无法读取时为空。
 */
internal class ProfileHandoffState(
    /** 目标仍匹配。 */
    val selected: Boolean,
    /** 轮次仍有效。 */
    val current: Boolean,
    /** 电话状态权限已授权。 */
    val permission: Boolean,
    /** 通话或振铃状态。 */
    val inCall: Boolean?,
    /** 普通音频模式，排除VoIP、振铃和系统通话。 */
    val audioNormal: Boolean?,
    /** SCO音频状态。 */
    val scoActive: Boolean?,
)

/** 固定守卫结果，未知电话状态不等同于空闲。 */
internal object ProfileHandoffGuard {
    /** 可以执行本次配置文件释放。 */
    const val READY = "ready"

    /** 当前目标未明确或已经改变。 */
    const val NO_TARGET = "target_not_selected"

    /** 轮次已取消或入站会话已经接管。 */
    const val STALE = "attempt_not_current"

    /** 未授权电话状态。 */
    const val NO_PERMISSION = "phone_permission_missing"

    /** 系统状态不可核验。 */
    const val UNKNOWN = "call_state_unknown"

    /** 来电、通话、VoIP或SCO正在使用。 */
    const val CALL_ACTIVE = "call_or_voice_active"

    /** 纯守卫决策；@param state 本次系统事实；@return 固定允许或拒绝原因。 */
    fun decide(state: ProfileHandoffState): String =
        when {
            !state.current -> STALE
            !state.selected -> NO_TARGET
            !state.permission -> NO_PERMISSION
            state.inCall == true || state.audioNormal == false || state.scoActive == true -> CALL_ACTIVE
            state.inCall == null || state.audioNormal == null || state.scoActive == null -> UNKNOWN
            else -> READY
        }

    /**
     * 读取实时通话事实并复核目标和连接轮次。
     * @param context 应用上下文。
     * @param selected 当前地址是否仍匹配明确目标。
     * @param current 当前轮次是否仍有效且无会话接管。
     * @param scoActive 当前目标SCO状态，查询失败为空。
     * @return 固定原因，不包含号码、设备名或原始异常。
     */
    @SuppressLint("MissingPermission") // Telecom仅在下方电话权限明确授权时读取，失败仍按未知拒绝。
    fun read(
        context: Context,
        selected: () -> Boolean,
        current: () -> Boolean,
        scoActive: Boolean?,
    ): String {
        val permission = context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val inCall = if (permission) runCatching { context.getSystemService(TelecomManager::class.java)?.isInCall }.getOrNull() else null
        val audioNormal =
            runCatching {
                context.getSystemService(AudioManager::class.java)?.mode?.let { it == AudioManager.MODE_NORMAL }
            }.getOrNull()
        return decide(ProfileHandoffState(selected(), current(), permission, inCall, audioNormal, scoActive))
    }
}
