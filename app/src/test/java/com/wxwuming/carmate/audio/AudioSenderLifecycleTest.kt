/** 验证音频启动与取消交错时不会重新静音、复活发送器或泄露远端采集。 */
package com.wxwuming.carmate.audio

import android.app.Application
import android.os.ParcelFileDescriptor
import com.wxwuming.carmate.shizuku.ICarInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** 已缓存Robolectric运行时对应的Android SDK，供类注解引用。 */
private const val AUDIO_LIFECYCLE_ANDROID_SDK = 35

/** 使用本地管道模拟远端采集，不依赖真实音频设备、Shizuku或网络。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [AUDIO_LIFECYCLE_ANDROID_SDK], application = Application::class)
class AudioSenderLifecycleTest {
    /** 远端打开过程中停止，迟到描述符必须关闭且不能重启；无入参、无返回值。 */
    @Test
    fun stopDuringRemoteOpenClosesLateCapture() {
        val sender = sender()
        CaptureFixture { sender.stop() }.use { capture ->
            assertFalse(sender.startShellCapture(capture.service))
            assertFalse(sender.isRunning)
            assertFalse(sender.startExternalSource())
            assertEquals(1, capture.closes)
        }
    }

    /** 启动回调同步取消，不得被外部PCM启动撤销；无入参、无返回值。 */
    @Test
    fun stopInsideCaptureCallbackCannotReviveSender() {
        lateinit var sender: AudioSender
        sender = sender { sender.stop() }
        CaptureFixture {}.use { capture ->
            assertFalse(sender.startShellCapture(capture.service))
            assertFalse(sender.isRunning)
            assertFalse(sender.startExternalSource())
            assertEquals(1, capture.closes)
        }
    }

    /** 启动回调抛错也必须关闭已打开的本轮采集；无入参、无返回值。 */
    @Test
    fun throwingCallbackRollsBackOpenedCapture() {
        val sender = sender { throw IllegalStateException("capture callback failed") }
        CaptureFixture {}.use { capture ->
            assertFalse(sender.startShellCapture(capture.service))
            assertFalse(sender.isRunning)
            assertEquals(1, capture.closes)
        }
    }

    /**
     * 创建不会访问手机音量的发送器。
     * @param onStarting 采集启动时执行的同步回调。
     * @return 用于验证取消边界的新发送器。
     */
    private fun sender(onStarting: () -> Unit = {}): AudioSender =
        AudioSender("127.0.0.1", TEST_DATA_PORT, ByteArray(TEST_KEY_BYTES), {}, onCaptureStarting = onStarting)

    /**
     * 本地服务与管道fixture。
     * @constructor 保存远端打开时需要触发的动作。
     * @param onOpen 在模拟远端打开、返回描述符前执行的动作。
     */
    private class CaptureFixture(
        onOpen: () -> Unit,
    ) : AutoCloseable {
        /** 模拟远端PCM管道的两个端点。 */
        private val pipe = ParcelFileDescriptor.createPipe()

        /** 已确认关闭的远端采集次数。 */
        var closes = 0
            private set

        /** 只实现本测试使用的AIDL操作，不替换全局服务。 */
        val service =
            Proxy.newProxyInstance(ICarInput::class.java.classLoader, arrayOf(ICarInput::class.java)) { _, method, _ ->
                when (method.name) {
                    "openMainAudio" -> {
                        onOpen()
                        pipe[0]
                    }
                    "closeMainAudio" -> {
                        closes++
                        null
                    }
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as ICarInput

        /** 释放本测试的两个管道端点，无入参、无返回值。 */
        override fun close() {
            pipe.forEach { runCatching { it.close() } }
        }
    }

    companion object {
        /** 只用于构造未启动传输的合成端口。 */
        private const val TEST_DATA_PORT = 5_000

        /** 既有音频发送器密钥参数的字节数，测试不分析密码算法。 */
        private const val TEST_KEY_BYTES = 32
    }
}
