/** 在独立shell进程采集主媒体，并以调用者Binder存活期管理采集和手机静音。 */
package com.wxwuming.carmate.shizuku

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.wxwuming.carmate.audio.MediaVolumeLease
import com.wxwuming.carmate.audio.MediaVolumePort
import com.wxwuming.carmate.shizuku.diagnostics.MainAudioCloseReason
import com.wxwuming.carmate.shizuku.diagnostics.MainAudioDiagnostics

/**
 * 实验：在 Shizuku shell 进程内通过 AudioPolicy + ROUTE_FLAG_LOOP_BACK 捕获系统主媒体音频，
 * 无需应用侧申请 MediaProjection（可避开系统「屏幕共享」确认框及部分禁止内录限制）。
 *
 * 与 [ShellNavigationAudio] 保持独立，避免影响既有的地图导航专用采集路径。
 * @constructor 创建尚未采集的独立进程资源管理器。
 * @param context 用于构造shell归属音频服务的上下文。
 */
internal class ShellMainAudio(
    /** shell服务的应用上下文，不在构造时访问音频硬件。 */
    private val context: Context,
) {
    /**
     * 一次采集的完整归属与释放资源。
     * @constructor 保存已成功打开的资源。
     * @param owner 调用者的存活令牌。
     * @param death 调用者死亡时的清理回调。
     * @param record 本次采集录音器。
     * @param writer PCM管道写端。
     * @param unregister 撤销本次系统音频策略。
     * @param volume 本次独立静音租约。
     * @param manager 仅用于收尾后只读核对音量的系统服务。
     */
    private class Stream(
        /** 调用者存活令牌。 */
        val owner: IBinder,
        /** 与该令牌配对的死亡监听。 */
        val death: IBinder.DeathRecipient,
        /** 已启动的系统媒体采集录音器。 */
        val record: AudioRecord,
        /** 向调用者发送PCM的管道写端。 */
        val writer: ParcelFileDescriptor,
        /** 释放本次注册的AudioPolicy。 */
        val unregister: () -> Unit,
        /** 独立进程中的静音租约，调用者退出后也能恢复原音量。 */
        val volume: MediaVolumeLease,
        /** 收尾后核对实际音量，不参与恢复目标选择。 */
        val manager: AudioManager,
    )

    /** 当前唯一主媒体流，旧owner和旧读取线程不能释放其后继。 */
    private var stream: Stream? = null

    /** 独立进程内的有界音量事实，应用被清理后仍可在重绑时读取。 */
    private val diagnostics = MainAudioDiagnostics(SystemClock::uptimeMillis)

    /**
     * 创建本次采集并把静音附着到调用者存活期。
     * @param sampleRate 协商采样率，单位Hz，只接受已支持的档位。
     * @param owner 调用者Binder，死亡时自动释放本次采集和静音。
     * @param excludeUids 不纳入采集的应用UID集合。
     * @return PCM管道读端，打开失败时为null并记录系统异常。
     */
    @Synchronized
    fun open(
        sampleRate: Int,
        owner: IBinder,
        excludeUids: IntArray,
    ): ParcelFileDescriptor? {
        require(sampleRate in SUPPORTED_SAMPLE_RATES) { "Unsupported main audio sample rate" }
        stream?.let { retire(it, MainAudioCloseReason.REPLACED) }
        diagnostics.opening()
        var unregister: (() -> Unit)? = null
        var volume: MediaVolumeLease? = null
        var recorder: AudioRecord? = null
        var audioManager: AudioManager? = null
        var pipe: Array<ParcelFileDescriptor>? = null
        val death = IBinder.DeathRecipient { closeStream(owner, MainAudioCloseReason.OWNER_DIED) }
        return try {
            val shell = CaptureContext(context.createPackageContext("com.android.shell", 0))
            val manager = AudioManager::class.java.getDeclaredConstructor(Context::class.java).newInstance(shell)
            audioManager = manager
            val (policy, mix) = createPolicy(shell, sampleRate, excludeUids)
            val policyType = policy.javaClass
            val managerType = AudioManager::class.java
            val unregisterMethod = managerType.getMethod("unregisterAudioPolicy", policyType)
            val releasePolicy: () -> Unit = { unregisterMethod.invoke(manager, policy) }
            unregister = releasePolicy
            val result = managerType.getMethod("registerAudioPolicy", policyType).invoke(manager, policy)
            check(result == 0) { "Main audio policy registration failed ($result)" }

            val record = createSink(policy, mix, shell)
            recorder = record
            check(record.state == AudioRecord.STATE_INITIALIZED && record.sampleRate == sampleRate && record.channelCount == CHANNELS)
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val descriptors = ParcelFileDescriptor.createPipe()
            pipe = descriptors
            owner.linkToDeath(death, 0)
            val volumeLease = createVolumeLease(manager)
            volume = volumeLease
            val active = Stream(owner, death, record, descriptors[1], releasePolicy, volumeLease, manager)
            stream = active
            val volumeBeforeMute = readMediaVolume(manager)
            check(volumeLease.mute()) { "Main audio mute failed" }
            diagnostics.started(volumeBeforeMute, readMediaVolume(manager))
            Thread({ copyPcm(active) }, "car-main-audio").apply {
                isDaemon = true
                start()
            }
            descriptors[0]
        } catch (error: Exception) {
            stream = null
            runCatching { owner.unlinkToDeath(death, 0) }
            pipe?.forEach { runCatching { it.close() } }
            runCatching { recorder?.release() }
            runCatching { unregister?.invoke() }
            val restored = volume?.restore()
            diagnostics.ended(MainAudioCloseReason.OPEN_FAILED, restored, audioManager?.let(::readMediaVolume))
            Log.w(TAG, "Cannot open shell main audio", error)
            null
        }
    }

    /** 释放匹配owner的当前流；@param owner 本次调用者令牌；@return 无返回值。 */
    @Synchronized
    fun close(owner: IBinder) {
        closeStream(owner, MainAudioCloseReason.EXPLICIT)
    }

    /**
     * 按调用者归属释放，并保留首先被观察到的收尾原因。
     * @param owner 本次调用者令牌。
     * @param reason 固定收尾原因。
     * @return 无返回值。
     */
    @Synchronized
    private fun closeStream(
        owner: IBinder,
        reason: String,
    ) {
        stream?.takeIf { it.owner == owner }?.let { retire(it, reason) }
    }

    /** 释放当前采集；@param active 需要退役的流；@param reason 固定收尾原因；@return 无返回值。 */
    private fun retire(
        active: Stream,
        reason: String,
    ) {
        if (stream !== active) return
        stream = null
        runCatching { active.owner.unlinkToDeath(active.death, 0) }
        runCatching { active.record.stop() }
        runCatching { active.writer.close() }
        runCatching { active.record.release() }
        runCatching { active.unregister() }
        val restored = active.volume.restore()
        diagnostics.ended(reason, restored, readMediaVolume(active.manager))
    }

    /** 释放本服务全部主媒体资源，供升级自清调用；无入参、无返回值。 */
    @Synchronized
    fun closeAll() {
        stream?.let { retire(it, MainAudioCloseReason.SERVICE_CLOSED) }
    }

    /** 返回本独立进程的只读诊断，无入参；新进程不保留先前进程的内存历史。 */
    fun diagnosticSummary(): String = diagnostics.snapshot()

    /** 读取诊断音量；@param manager 当前音频服务；@return 音量索引，系统不能读取时为null。 */
    private fun readMediaVolume(manager: AudioManager): Int? =
        runCatching { manager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()

    /**
     * 创建独立进程的音量租约，应用已在静音前同步保存恢复目标。
     * @param manager shell上下文的系统音频服务。
     * @return 能在调用者死亡后独立恢复的内存租约。
     */
    // 0标志仅表示不弹系统音量UI，系统支持此值；避免为消除Lint而改用有副作用的标志。
    @SuppressLint("WrongConstant")
    private fun createVolumeLease(manager: AudioManager): MediaVolumeLease =
        MediaVolumeLease(
            MediaVolumePort(
                read = { manager.getStreamVolume(AudioManager.STREAM_MUSIC) },
                write = { manager.setStreamVolume(AudioManager.STREAM_MUSIC, it, QUIET_VOLUME_FLAGS) },
                load = { null },
                save = { true },
                clear = { true },
                log = { Log.i(TAG, it) },
            ),
        )

    /**
     * 通过系统可用的AudioPolicy能力建立主媒体回环采集。
     * @param context shell归属上下文。
     * @param sampleRate PCM采样率，单位Hz。
     * @param excludeUids 不捕获的应用UID集合。
     * @return 策略对象及其唯一媒体混音对象。
     */
    private fun createPolicy(
        context: Context,
        sampleRate: Int,
        excludeUids: IntArray,
    ): Pair<Any, Any> {
        val policyBuilderType = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
        val mixType = Class.forName("android.media.audiopolicy.AudioMix")
        val mixBuilderType = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
        val ruleType = Class.forName("android.media.audiopolicy.AudioMixingRule")
        val ruleBuilderType = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
        val ruleBuilder = ruleBuilderType.getConstructor().newInstance()
        val addRule = ruleBuilderType.getMethod("addMixRule", Integer.TYPE, Any::class.java)
        val usageRule = ruleType.getField("RULE_MATCH_ATTRIBUTE_USAGE").getInt(null)
        for (usage in CAPTURE_USAGES) {
            val attributes = AudioAttributes.Builder().setUsage(usage).build()
            addRule.invoke(ruleBuilder, usageRule, attributes)
        }
        if (excludeUids.isNotEmpty()) {
            runCatching {
                val excludeRule = ruleBuilderType.getMethod("excludeMixRule", Integer.TYPE, Any::class.java)
                val uidRule = ruleType.getField("RULE_MATCH_UID").getInt(null)
                excludeUids.forEach { excludeRule.invoke(ruleBuilder, uidRule, it) }
            }
        }
        val rule = ruleBuilderType.getMethod("build").invoke(ruleBuilder)
        val format =
            AudioFormat
                .Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
        val mixBuilder = mixBuilderType.getConstructor(ruleType).newInstance(rule)
        mixBuilderType.getMethod("setRouteFlags", Integer.TYPE).invoke(mixBuilder, mixType.getField("ROUTE_FLAG_LOOP_BACK").getInt(null))
        mixBuilderType.getMethod("setFormat", AudioFormat::class.java).invoke(mixBuilder, format)
        val mix = checkNotNull(mixBuilderType.getMethod("build").invoke(mixBuilder))
        val policyBuilder = policyBuilderType.getConstructor(Context::class.java).newInstance(context)
        policyBuilderType.getMethod("addMix", mixType).invoke(policyBuilder, mix)
        return checkNotNull(policyBuilderType.getMethod("build").invoke(policyBuilder)) to mix
    }

    /**
     * 兼容系统提供的两种录音Sink构建入口。
     * @param policy 已注册的音频策略。
     * @param mix 对应的回环混音对象。
     * @param context 用于新系统录音归属的shell上下文。
     * @return 有效的AudioRecord，系统未能建立时显式抛错。
     */
    private fun createSink(
        policy: Any,
        mix: Any,
        context: Context,
    ): AudioRecord {
        val policyType = policy.javaClass
        val mixType = mix.javaClass
        val builderType = AudioRecord.Builder::class.java
        val sink =
            try {
                val method = policyType.getMethod("createAudioRecordSink", mixType, builderType)
                val builder = AudioRecord.Builder()
                builderType.getMethod("setContext", Context::class.java).invoke(builder, context)
                method.invoke(policy, mix, builder)
            } catch (_: NoSuchMethodException) {
                policyType.getMethod("createAudioRecordSink", mixType).invoke(policy, mix)
            }
        return checkNotNull(sink as? AudioRecord) { "The system did not create a main audio sink" }
    }

    /** 连续复制PCM至调用者；@param active 本次流实例；@return 无返回值，退出时释放当前租约。 */
    private fun copyPcm(active: Stream) {
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(active.writer).use { output ->
                val chunk = ByteArray(PCM_COPY_BYTES)
                while (true) {
                    val count = active.record.read(chunk, 0, chunk.size, AudioRecord.READ_BLOCKING)
                    if (count <= 0) break
                    output.write(chunk, 0, count)
                }
            }
        } catch (_: Exception) {
            // Caller closed descriptor or recorder stopped.
        } finally {
            synchronized(this) {
                if (stream === active) retire(active, MainAudioCloseReason.PIPE_ENDED)
            }
        }
    }

    /** shell采集的归属上下文；@constructor 包装shell包上下文；@param base 基础上下文。 */
    private class CaptureContext(
        base: Context,
    ) : ContextWrapper(base) {
        /** 与执行UID一致的系统音频调用归属。 */
        private val source = AttributionSource.Builder(Process.myUid()).setPackageName("com.android.shell").build()

        /** 返回当前采集上下文，无入参。 */
        override fun getApplicationContext(): Context = this

        /** 返回shell的固定操作包名，无入参。 */
        override fun getOpPackageName(): String = "com.android.shell"

        /** 返回系统音频使用的调用归属，无入参。 */
        override fun getAttributionSource(): AttributionSource = source
    }

    private companion object {
        /** 音量设置不弹出系统UI的标志值。 */
        const val QUIET_VOLUME_FLAGS = 0

        /** 本采集支持的采样率，单位Hz。 */
        val SUPPORTED_SAMPLE_RATES = setOf(44_100, 48_000)

        /** 主媒体PCM声道数，单位声道。 */
        const val CHANNELS = 2

        /** 单次管道复制缓冲，单位字节。 */
        const val PCM_COPY_BYTES = 4_096

        /** 系统日志的固定标签。 */
        const val TAG = "CarMainAudio"

        /** 主媒体策略捕获的系统用途集合，不捕获电话上行。 */
        val CAPTURE_USAGES =
            intArrayOf(
                AudioAttributes.USAGE_MEDIA,
                AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
                AudioAttributes.USAGE_UNKNOWN,
                AudioAttributes.USAGE_GAME,
                AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
            )
    }
}
