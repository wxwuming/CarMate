package com.wxwuming.carmate.service

import android.app.Service
import android.content.Intent
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.airplay.StreamFrameCipher
import com.wxwuming.carmate.diagnostics.ConnectionStage
import com.wxwuming.carmate.video.ExternalVideoFrame
import com.wxwuming.carmate.video.ExternalVideoSource
import com.wxwuming.carmate.video.VideoSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CarPlayServiceBluetoothDisconnectTest {
    @Test
    fun bluetoothHandoffKeepsWifiVideoBeforeAndAfterFirstFrame() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { receiver ->
            receiver.soTimeout = 2000
            val ended = CountDownLatch(1)
            val sender =
                VideoSender(
                    "127.0.0.1",
                    receiver.localPort,
                    StreamFrameCipher.ChaCha(ByteArray(32)),
                    640,
                    480,
                    log = {},
                    onEnded = { ended.countDown() },
                    externalVideoSource =
                        object : ExternalVideoSource {
                            override fun requestKeyFrame(): Boolean = true
                        },
                )
            SessionController.videoSender = sender
            try {
                assertTrue(sender.start {})
                receiver.accept().use { socket ->
                    socket.soTimeout = 2000
                    val service = CarPlayService()
                    val input = DataInputStream(socket.getInputStream())
                    assertEquals(0L, sender.framesSentTotal)
                    assertEquals(Service.START_STICKY, service.onStartCommand(autoStopIntent(), 0, 1))
                    assertTrue("Bluetooth release must not close a stream waiting for its first CarWith frame", sender.isRunning)

                    assertTrue(sender.submitExternalFrame(ExternalVideoFrame(accessUnit(), true, 0)))
                    assertEquals(1, readPacket(input))
                    assertEquals(0, readPacket(input))

                    assertEquals(Service.START_STICKY, service.onStartCommand(autoStopIntent(), 0, 2))
                    assertTrue("A late or repeated ACL disconnect must preserve live video", sender.isRunning)
                    assertTrue(sender.submitExternalFrame(ExternalVideoFrame(accessUnit(), true, 50_000)))
                    assertEquals(0, readPacket(input))
                }
                sender.stop()
                assertTrue(ended.await(2, TimeUnit.SECONDS))
                assertEquals(Service.START_NOT_STICKY, CarPlayService().onStartCommand(autoStopIntent(), 0, 3))
            } finally {
                sender.stop()
                SessionController.videoSender = null
                assertTrue(ended.await(2, TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun bluetoothDisconnectWithoutWifiStreamStillStopsService() {
        assertEquals(Service.START_NOT_STICKY, CarPlayService().onStartCommand(autoStopIntent(), 0, 1))
    }

    @Test
    fun aclMatchingRequiresAKnownActivePeer() {
        val previous = activePeer()
        try {
            setActivePeer("AA:BB:CC:DD:EE:01")
            assertTrue(SessionController.matchesKnownActivePeer("aa:bb:cc:dd:ee:01"))
            assertFalse(SessionController.matchesKnownActivePeer("AA:BB:CC:DD:EE:02"))
            assertFalse(SessionController.matchesKnownActivePeer(null))

            setActivePeer(null)
            assertFalse(SessionController.matchesKnownActivePeer("AA:BB:CC:DD:EE:01"))
        } finally {
            setActivePeer(previous)
        }
    }

    @Test
    fun selfCheckIsPreservedWhenNoCarPlaySessionIsRunning() {
        assertTrue(shouldKeepSelfCheckOnAclDisconnect(sessionRunning = false, selfCheckRunning = true))
        assertFalse(shouldKeepSelfCheckOnAclDisconnect(sessionRunning = true, selfCheckRunning = true))
        assertFalse(shouldKeepSelfCheckOnAclDisconnect(sessionRunning = false, selfCheckRunning = false))
    }

    @Test
    fun unknownActivePeerDoesNotEndRunningManualSession() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { receiver ->
            receiver.soTimeout = 2000
            val sender =
                VideoSender(
                    "127.0.0.1",
                    receiver.localPort,
                    StreamFrameCipher.ChaCha(ByteArray(32)),
                    640,
                    480,
                    log = {},
                    externalVideoSource =
                        object : ExternalVideoSource {
                            override fun requestKeyFrame(): Boolean = true
                        },
                )
            val previousPeer = activePeer()
            SessionController.videoSender = sender
            setActivePeer(null)
            try {
                assertTrue(sender.start {})
                receiver.accept().use {
                    assertEquals(
                        Service.START_STICKY,
                        CarPlayService().onStartCommand(autoStopIntent(peer = "AA:BB:CC:DD:EE:01"), 0, 1),
                    )
                    assertTrue("未知本轮地址时不能误停手动/Wi-Fi 会话", sender.isRunning)
                }
            } finally {
                sender.stop()
                SessionController.videoSender = null
                setActivePeer(previousPeer)
            }
        }
    }

    @Test
    fun bluetoothWaitAutoStopIsDeferredOnlyDuringActiveBluetoothStageWithKnownPeer() {
        assertTrue(
            shouldDeferBluetoothWaitAutoStop(
                sessionRunning = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                stopPeer = "AA:BB:CC:DD:EE:01",
            ),
        )
        assertFalse(
            shouldDeferBluetoothWaitAutoStop(
                sessionRunning = false,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                stopPeer = "AA:BB:CC:DD:EE:01",
            ),
        )
        assertFalse(
            shouldDeferBluetoothWaitAutoStop(
                sessionRunning = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = true,
                stopPeer = "AA:BB:CC:DD:EE:01",
            ),
        )
        assertFalse(
            shouldDeferBluetoothWaitAutoStop(
                sessionRunning = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                stopPeer = null,
            ),
        )
        for (stage in listOf(ConnectionStage.WIFI, ConnectionStage.DISCOVERY, ConnectionStage.SETUP, ConnectionStage.STREAMING, null)) {
            assertFalse(
                "阶段 $stage 不应进入蓝牙等待宽限",
                shouldDeferBluetoothWaitAutoStop(
                    sessionRunning = true,
                    stage = stage,
                    connectCancelled = false,
                    stopPeer = "AA:BB:CC:DD:EE:01",
                ),
            )
        }
    }

    @Test
    fun deferredAclGraceConfirmsRealShutoffAndCancelsOnModeSwitchRecovery() {
        assertTrue(isAclStillDisconnectedSince(aclConnected = false, aclObservedAtMs = 1_000L, disconnectedAtMs = 1_000L))
        assertFalse(isAclStillDisconnectedSince(aclConnected = true, aclObservedAtMs = 2_500L, disconnectedAtMs = 1_000L))
        assertFalse(isAclStillDisconnectedSince(aclConnected = false, aclObservedAtMs = 3_000L, disconnectedAtMs = 1_000L))
        assertFalse(isAclStillDisconnectedSince(aclConnected = null, aclObservedAtMs = null, disconnectedAtMs = 1_000L))

        // 真正下车熄火：15 秒后仍停在 BLUETOOTH 且 ACL 持续断开 → 确认收起
        assertTrue(
            shouldConfirmDeferredBluetoothWaitAutoStop(
                sessionRunning = true,
                matchesPeer = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                aclStillDisconnected = true,
                keepNetworkSession = false,
                keepWifiHandoff = false,
                keepBluetoothRetry = false,
                activeBluetoothNegotiation = false,
            ),
        )

        // 车机切 CarPlay 重新连上 ACL / 已开始 iAP2 握手 / 已进入 Wi-Fi / 已建网流 → 取消收起
        assertFalse(
            shouldConfirmDeferredBluetoothWaitAutoStop(
                sessionRunning = true,
                matchesPeer = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                aclStillDisconnected = false,
                keepNetworkSession = false,
                keepWifiHandoff = false,
                keepBluetoothRetry = false,
                activeBluetoothNegotiation = false,
            ),
        )
        assertFalse(
            shouldConfirmDeferredBluetoothWaitAutoStop(
                sessionRunning = true,
                matchesPeer = true,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                aclStillDisconnected = true,
                keepNetworkSession = false,
                keepWifiHandoff = false,
                keepBluetoothRetry = false,
                activeBluetoothNegotiation = true,
            ),
        )
        assertFalse(
            shouldConfirmDeferredBluetoothWaitAutoStop(
                sessionRunning = true,
                matchesPeer = true,
                stage = ConnectionStage.WIFI,
                connectCancelled = false,
                aclStillDisconnected = true,
                keepNetworkSession = false,
                keepWifiHandoff = false,
                keepBluetoothRetry = false,
                activeBluetoothNegotiation = false,
            ),
        )
        assertFalse(
            shouldConfirmDeferredBluetoothWaitAutoStop(
                sessionRunning = true,
                matchesPeer = false,
                stage = ConnectionStage.BLUETOOTH,
                connectCancelled = false,
                aclStillDisconnected = true,
                keepNetworkSession = false,
                keepWifiHandoff = false,
                keepBluetoothRetry = false,
                activeBluetoothNegotiation = false,
            ),
        )
    }

    private fun autoStopIntent(peer: String? = null): Intent =
        object : Intent() {
            override fun getAction(): String = CarPlayService.ACTION_AUTO_STOP_SESSION

            override fun getStringExtra(name: String?): String? = if (name == CarPlayService.EXTRA_PEER_ADDRESS) peer else null
        }

    private fun activePeer(): String? {
        val field = SessionController::class.java.getDeclaredField("activePeerAddress")
        field.isAccessible = true
        return field.get(SessionController) as String?
    }

    private fun setActivePeer(address: String?) {
        val field = SessionController::class.java.getDeclaredField("activePeerAddress")
        field.isAccessible = true
        field.set(SessionController, address)
    }

    private fun readPacket(input: DataInputStream): Int {
        val header = ByteArray(128)
        input.readFully(header)
        val length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(0)
        assertTrue(length in 1..4096)
        input.readFully(ByteArray(length))
        return header[4].toInt() and 0xFF
    }

    private fun accessUnit(): ByteArray =
        listOf(
            byteArrayOf(0x67, 0x42, 0, 0x1f),
            byteArrayOf(0x68, 0xce.toByte(), 6, 0xe2.toByte()),
            byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte()),
        ).fold(ByteArray(0)) { bytes, nal -> bytes + byteArrayOf(0, 0, 0, 1) + nal }
}
