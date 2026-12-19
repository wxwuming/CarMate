package com.wxwuming.carmate.audio

import com.wxwuming.carmate.airplay.AirPlayCrypto
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 实验：接收车机经 AirPlay RTP over UDP 发回的麦克风音频（`input=true`）。
 *
 * 线格式与 [AudioSender.sealPacket] 镜像对称：`[12B RTP 头][ChaCha20 密文+16B tag][8B LE nonce]`，
 * AAD 为 RTP 头字节 `4..12`（timestamp + ssrc），LPCM 为大端 s16（解密后换回 Android 小端 s16）。
 */
internal class AudioInputReceiver(
    private val log: (String) -> Unit,
    private val onStopped: () -> Unit = {},
) : AutoCloseable {
    private val socket = DatagramSocket(0).apply { soTimeout = SOCKET_TIMEOUT_MS }
    private val running = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private var worker: Thread? = null

    val localPort: Int get() = socket.localPort

    fun start(
        streamKey: ByteArray,
        onPcm: (ByteArray) -> Unit,
        maxDurationMs: Long = DEFAULT_MAX_DURATION_MS,
    ) {
        if (closed.get() || !running.compareAndSet(false, true)) return
        worker =
            Thread(
                {
                    val buf = ByteArray(MAX_PACKET_BYTES)
                    val packet = DatagramPacket(buf, buf.size)
                    val deadline = System.currentTimeMillis() + maxDurationMs
                    var received = 0L
                    var lastPacketAt = System.currentTimeMillis()
                    try {
                        while (running.get() && System.currentTimeMillis() < deadline) {
                            try {
                                socket.receive(packet)
                                val wire = buf.copyOf(packet.length)
                                val pcm = openPacket(wire, streamKey)
                                if (pcm != null && pcm.isNotEmpty()) {
                                    received++
                                    lastPacketAt = System.currentTimeMillis()
                                    onPcm(pcm)
                                }
                            } catch (_: SocketTimeoutException) {
                                if (received > 0 && System.currentTimeMillis() - lastPacketAt > IDLE_AFTER_VOICE_MS) {
                                    break
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // 关闭 socket 或链路断开
                    } finally {
                        log("AUDIO-IN: 车机麦克风接收结束（共收 $received 包）")
                        close()
                    }
                },
                "audio-input-rx",
            ).apply {
                isDaemon = true
                start()
            }
    }

    override fun close() {
        running.set(false)
        if (!closed.compareAndSet(false, true)) return
        runCatching { socket.close() }
        worker?.interrupt()
        worker = null
        runCatching { onStopped() }
    }

    companion object {
        private const val RTP_HEADER_LEN = 12
        private const val TAG_SIZE = 16
        private const val NONCE_SIZE = 8
        private const val MIN_WIRE_LEN = RTP_HEADER_LEN + TAG_SIZE + NONCE_SIZE
        private const val MAX_PACKET_BYTES = 4096
        private const val SOCKET_TIMEOUT_MS = 500
        private const val IDLE_AFTER_VOICE_MS = 3_500L
        const val DEFAULT_MAX_DURATION_MS = 15_000L

        /** 解密单个 AirPlay RTP 音频包，并把大端 s16 LPCM 转为小端。校验失败返回 null。 */
        internal fun openPacket(
            wire: ByteArray,
            streamKey: ByteArray,
            swapEndian: Boolean = true,
        ): ByteArray? {
            if (wire.size <= MIN_WIRE_LEN) return null
            val aad = wire.copyOfRange(4, RTP_HEADER_LEN)
            val sealed = wire.copyOfRange(RTP_HEADER_LEN, wire.size - NONCE_SIZE)
            var nonceCounter = 0L
            for (index in 0 until NONCE_SIZE) {
                nonceCounter = nonceCounter or ((wire[wire.size - NONCE_SIZE + index].toLong() and 0xFFL) shl (8 * index))
            }
            val plain =
                runCatching {
                    AirPlayCrypto.chachaOpen(streamKey, AirPlayCrypto.nonce64(nonceCounter), sealed, aad)
                }.getOrNull() ?: return null
            return if (swapEndian && plain.size % 2 == 0) AudioSender.bigEndianS16(plain) else plain
        }
    }
}
