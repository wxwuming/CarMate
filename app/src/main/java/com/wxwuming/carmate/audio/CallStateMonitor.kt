package com.wxwuming.carmate.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 实验：监听系统电话状态（需 `READ_PHONE_STATE`），在来电/通话期间申请瞬态音频焦点以暂停手机媒体，
 * 并回调上层向车机声明 `phoneCall` 状态；通话结束后释放焦点并恢复。
 *
 * 注意：Android 不允许普通应用或 Shizuku 向真实蜂窝通话注入上行语音，实际通话仍走原车蓝牙 HFP。
 */
internal class CallStateMonitor(
    context: Context,
    private val onCallActiveChanged: (Boolean) -> Unit,
    private val log: (String) -> Unit,
) : AutoCloseable {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val telephony = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val started = AtomicBoolean(false)
    private val callActive = AtomicBoolean(false)
    private var focusRequest: AudioFocusRequest? = null
    private var callback: TelephonyCallback? = null

    fun start(): Boolean {
        if (!started.compareAndSet(false, true)) return true
        val tm = telephony ?: return false
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            log("CALL: 缺少电话状态权限（READ_PHONE_STATE），跳过通话状态联动")
            started.set(false)
            return false
        }
        val listener =
            object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    val active = state != TelephonyManager.CALL_STATE_IDLE
                    updateCallState(active)
                }
            }
        callback = listener
        return try {
            tm.registerTelephonyCallback(appContext.mainExecutor, listener)
            log("CALL: 已启用通话状态联动监听（实验）")
            true
        } catch (error: Exception) {
            log("CALL: 注册通话状态监听失败 - ${error.message}")
            callback = null
            started.set(false)
            false
        }
    }

    private fun updateCallState(active: Boolean) {
        if (!callActive.compareAndSet(!active, active)) return
        if (active) {
            requestTransientFocus()
            log("CALL: 检测到通话/来电 → 暂停媒体焦点并通知车机")
        } else {
            abandonFocus()
            log("CALL: 通话结束 → 恢复媒体焦点并通知车机")
        }
        runCatching { onCallActiveChanged(active) }
    }

    private fun requestTransientFocus() {
        val request =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                ).build()
        focusRequest = request
        runCatching { audioManager.requestAudioFocus(request) }
    }

    private fun abandonFocus() {
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    override fun close() {
        if (!started.compareAndSet(true, false)) return
        callback?.let { cb -> runCatching { telephony?.unregisterTelephonyCallback(cb) } }
        callback = null
        abandonFocus()
        if (callActive.compareAndSet(true, false)) {
            runCatching { onCallActiveChanged(false) }
        }
    }
}
