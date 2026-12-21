/** 验证会话准备请求的能力选择、可选失败和连接失效时的停止边界。 */
package com.wxwuming.carmate.airplay

import com.wxwuming.carmate.airplay.AirPlayPairingTest.MockReceiver
import com.wxwuming.carmate.airplay.AirPlayRecordLifecycleTest.Peer
import com.wxwuming.carmate.iap2.Iap2SenderSession
import com.wxwuming.carmate.iap2.ReceiverProfile
import com.wxwuming.carmate.net.AirPlayFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class HeadUnitAuthSetupTest {
    /** 连接在准备期间失效后不再发SETUP，仍存活的404继续由既有用例验证；无入参、无返回值。 */
    @Test
    fun closedControlDuringPreparationNeverWritesSessionSetup() {
        val features = AirPlayFeatures.HK_PAIRING_AND_ENCRYPT or AirPlayFeatures.MFI_SAP
        verifySetup("320.17.8", expectAuthSetup = true, features = features, closeDuringAuth = true)
    }

    @Test
    fun observedHeadUnitFeaturesEnableAuthSetupRegardlessOfStackVersion() {
        val features = requireNotNull(AirPlayFeatures.parse("0x4040280,0x61"))
        verifySetup("450.14.1", expectAuthSetup = true, features = features)
        verifySetup("450.14.2", expectAuthSetup = true, features = features)
    }

    @Test
    fun headUnitIdentityAloneDoesNotEnableAuthSetup() {
        verifySetup("450.14.1", expectAuthSetup = false)
    }

    @Test
    fun unifiedPairingDoesNotSendStandaloneAuthSetup() {
        val standaloneMfi = AirPlayFeatures.HK_PAIRING_AND_ENCRYPT or AirPlayFeatures.MFI_SAP
        verifySetup("450.14.1", expectAuthSetup = false, features = standaloneMfi or AirPlayFeatures.UNIFIED_PAIRING_AND_MFI)
    }

    /**
     * 执行真实客户端的正常或失效会话准备。
     * @param sourceVersion 接收端协议版本，不控制本次失效行为。
     * @param expectAuthSetup 是否预期可选准备请求。
     * @param features 接收端声明的功能位。
     * @param closeDuringAuth 是否在准备请求中模拟本地丢网关闭控制连接。
     * @return 无返回值。
     */
    private fun verifySetup(
        sourceVersion: String,
        expectAuthSetup: Boolean,
        features: Long? = null,
        closeDuringAuth: Boolean = false,
    ) {
        Peer().use { peer ->
            val receiver = MockReceiver()
            lateinit var client: AirPlayClient
            val logs = CopyOnWriteArrayList<String>()
            peer.reply = { request ->
                when (request.path) {
                    "/pair-setup", "/pair-verify" -> {
                        request.respond(200, receiver.handle(request.path, request.body))
                        if (request.path == "/pair-verify" && receiver.lastReadKey != null) {
                            request.connection.cipher = ControlCipher(receiver.lastReadKey!!, receiver.lastWriteKey!!)
                        }
                    }
                    "/auth-setup" -> if (closeDuringAuth) client.close() else request.respond(404)
                    "/setup", "/info", "/" -> request.respond(200, BinaryPlist.encode(emptyMap<String, Any>()))
                    else -> error("Unexpected request: ${request.method} ${request.path}")
                }
            }
            client =
                AirPlayClient(
                    Iap2SenderSession.CarPlayEndpoint(
                        ssid = "test",
                        passphrase = "",
                        channel = 0,
                        securityType = 0,
                        airPlayPort = peer.port,
                        deviceIdentifier = null,
                        publicKey = null,
                        sourceVersion = sourceVersion,
                        ipAddresses = listOf("127.0.0.1"),
                        advertisedFeatures = features,
                        receiverSignals =
                            ReceiverProfile.Signals(manufacturer = "HeadUnit", model = "HeadUnit-1", firmwareVersion = "1.0.0"),
                    ),
                    log = { logs += it },
                )
            try {
                assertNotNull(client.runPairing(windowMillis = 10_000))
                List(5) { peer.next()!! }.forEach { request ->
                    assertEquals("2", request.headers["x-apple-hkp"])
                    assertEquals(if (request.path == "/pair-verify") "1" else null, request.headers["x-apple-pd"])
                }
                val setup = client.runSetup()
                if (closeDuringAuth) {
                    assertNull(setup)
                    assertEquals("/auth-setup", peer.next()!!.path)
                    assertNull(peer.next(150))
                    assertTrue(logs.none { it.startsWith("AIRPLAY: 初始 SETUP body=") })
                    return@use
                }
                assertNotNull(setup)
                assertTrue(client.record())
                if (expectAuthSetup) {
                    val auth = peer.next()!!
                    assertEquals("POST", auth.method)
                    assertEquals("/auth-setup", auth.path)
                    assertEquals("application/octet-stream", auth.headers["content-type"])
                    assertEquals(33, auth.body.size)
                    assertEquals(1, auth.body.first().toInt())
                }
                assertEquals(
                    listOf("SETUP /setup", "GET /info", "RECORD /"),
                    List(3) { peer.next()!! }.map { "${it.method} ${it.path}" },
                )
                assertNull(peer.next(150))
            } finally {
                client.close()
            }
        }
    }
}
