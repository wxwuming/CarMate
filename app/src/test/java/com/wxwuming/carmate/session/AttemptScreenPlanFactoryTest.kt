/** 验证单轮发送计划的画布、观察器、借屏实验快照与退役边界。 */
package com.wxwuming.carmate.session

import android.content.Context
import android.net.Network
import com.wxwuming.carmate.CtrlInviteEvidence
import com.wxwuming.carmate.VideoEndCapture
import com.wxwuming.carmate.airplay.AirPlayClient
import com.wxwuming.carmate.airplay.AirPlayRecordLifecycleTest
import com.wxwuming.carmate.airplay.DisplaySurfaceReport
import com.wxwuming.carmate.airplay.ModeArbiter
import com.wxwuming.carmate.airplay.ScreenBorrowReplay
import com.wxwuming.carmate.airplay.ScreenHandoffRelease
import com.wxwuming.carmate.carlife.CarLifeSession
import com.wxwuming.carmate.compat.CompatibilityPrefs
import com.wxwuming.carmate.compat.ReceiverCompatibility
import com.wxwuming.carmate.compat.ReceiverObservation
import com.wxwuming.carmate.compat.ScreenBorrowMode
import com.wxwuming.carmate.compat.ScreenReturnStrategy
import com.wxwuming.carmate.compat.VehiclePreset
import com.wxwuming.carmate.iap2.Iap2SenderSession
import com.wxwuming.carmate.iap2.ReceiverProfile
import com.wxwuming.carmate.video.VideoSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowNetwork
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Slice 1 (`AttemptScreenPlanFactory`) 单元测试：缩放对齐、实验几何收敛、帧采样节流与 onEnded 守卫。 */
@RunWith(RobolectricTestRunner::class)
class AttemptScreenPlanFactoryTest {
    private val context: Context by lazy { RuntimeEnvironment.getApplication() }
    private val observation = ReceiverObservation(binding = "screen-plan-binding", epoch = 2, session = 4)

    /** 选择结果对所有预设、回屏策略与画面源生效；旧偏好保持原选择；无入参、无返回值。 */
    @Test
    fun selectionAppliesAcrossProfilesSourcesAndLegacyPreferences() {
        val peer = AirPlayRecordLifecycleTest.Peer()
        val client = connectedClient(peer.port)
        val factory = AttemptScreenPlanFactory(environmentSampleMs = 5_000L)
        val profiles =
            listOf(
                ReceiverProfile.Signals(),
                ReceiverProfile.Signals(manufacturer = "Mercedes-Benz", model = "MB_D-M2-6"),
                ReceiverProfile.Signals(manufacturer = "Volkswagen", model = "VW4131"),
                ReceiverProfile.Signals(manufacturer = "SAIC", model = "ROEWE", srcvers = "490.0"),
            )
        val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        try {
            assertTrue(client.reconnect())
            for (legacy in ScreenBorrowMode.entries) {
                preferences
                    .edit()
                    .putString("compat_screen_borrow_mode", legacy.key)
                    .putBoolean("compat_screen_borrow_release", false)
                    .putBoolean("compat_screen_borrow_release_carwith", false)
                    .commit()
                for (signals in profiles) {
                    for (preset in VehiclePreset.entries) {
                        for (strategy in ScreenReturnStrategy.entries) {
                            val policy = ReceiverCompatibility.resolve(signals, preset = preset).copy(screenReturn = strategy)
                            for (dashboard in listOf(false, true)) {
                                val built =
                                    factory.build(
                                        attempt = Attempt(input("127.0.0.1"), RealAttemptScope("unified-release", observation)),
                                        client = client,
                                        setup = setup(1280, 720),
                                        host = "127.0.0.1",
                                        screenPolicy = policy,
                                        useDashboard = dashboard,
                                        scalePercent = 100,
                                        targetFps = 30,
                                        port = FakePort(currentClient = true),
                                        borrowMode = CompatibilityPrefs.screenBorrowMode(context),
                                    )
                                assertEquals(legacy == ScreenBorrowMode.RELEASE, built.plan.releaseOnHandoff)
                                client.modes.onChangeModes(
                                    ScreenBorrowReplay.request(constraint = ModeArbiter.CONSTRAINT_USER_INITIATED),
                                )
                                assertEquals(legacy == ScreenBorrowMode.CONTINUE, built.plan.continueScreenBorrow())
                                client.modes.onChangeModes(ScreenBorrowReplay.request(ModeArbiter.TRANSFER_UNBORROW))
                                assertFalse(built.plan.continueScreenBorrow())
                            }
                        }
                    }
                }
            }
        } finally {
            preferences
                .edit()
                .remove("compat_screen_borrow_mode")
                .remove("compat_screen_borrow_release")
                .remove("compat_screen_borrow_release_carwith")
                .commit()
            client.close()
            peer.close()
        }
    }

    /** 持续发送覆盖所有合法借屏，但取消、换轮、替换客户端和控制关闭都撤销许可；无入参、无返回值。 */
    @Test
    fun continueSelectionStillHonorsAttemptAndConnectionLifetime() {
        for (boundary in listOf("cancel", "scope", "client", "connection")) {
            AirPlayRecordLifecycleTest.Peer().use { peer ->
                val client = connectedClient(peer.port)
                val scope = RealAttemptScope("continue-lifetime", observation)
                val port = FakePort(currentClient = true)
                try {
                    assertTrue(client.reconnect())
                    val plan =
                        AttemptScreenPlanFactory(environmentSampleMs = 5_000L)
                            .build(
                                attempt = Attempt(input("127.0.0.1"), scope),
                                client = client,
                                setup = setup(1280, 720),
                                host = "127.0.0.1",
                                screenPolicy = ReceiverCompatibility.resolve(ReceiverProfile.Signals()),
                                useDashboard = false,
                                scalePercent = 100,
                                targetFps = 30,
                                port = port,
                                borrowMode = ScreenBorrowMode.CONTINUE,
                            ).plan
                    client.modes.onChangeModes(ScreenBorrowReplay.request(priority = ModeArbiter.PRIORITY_NICE_TO_HAVE, constraint = null))
                    assertTrue(plan.continueScreenBorrow())
                    when (boundary) {
                        "cancel" -> client.cancelled = true
                        "scope" -> scope.supersede()
                        "client" -> port.currentClient = false
                        "connection" -> client.close()
                    }
                    assertFalse(boundary, plan.continueScreenBorrow())
                } finally {
                    client.close()
                }
            }
        }
    }

    @Test
    fun buildScalesEvenAlignedWithMinimumBoundsAndDashboardOmitsExternalSource() {
        val client = StreamPipelineTestSupport.client()
        val policy = ReceiverCompatibility.resolve(ReceiverProfile.Signals())
        val factory = AttemptScreenPlanFactory(environmentSampleMs = 5_000L)
        val dashboardPort = FakePort()
        val carLifePort = FakePort()

        try {
            val smallAttempt = Attempt(input("10.0.0.1"), RealAttemptScope("plan-small", observation))
            val dashboardBuilt =
                factory.build(
                    attempt = smallAttempt,
                    client = client,
                    setup = setup(width = 401, height = 201),
                    host = "10.0.0.1",
                    screenPolicy = policy,
                    useDashboard = true,
                    scalePercent = 50,
                    targetFps = 30,
                    port = dashboardPort,
                )

            assertEquals(320, dashboardBuilt.width)
            assertEquals(180, dashboardBuilt.height)
            assertEquals(50, dashboardBuilt.scalePercent)
            assertEquals(30, dashboardBuilt.targetFps)
            assertNull(dashboardBuilt.plan.externalVideoSource)
            assertTrue(dashboardPort.logs.any { it.contains("DISPLAY: 流 401x201 → 320x180（50%）@30fps") })

            val normalAttempt = Attempt(input("10.0.0.1"), RealAttemptScope("plan-normal", observation))
            val carLifeBuilt =
                factory.build(
                    attempt = normalAttempt,
                    client = client,
                    setup = setup(width = 1281, height = 721),
                    host = "10.0.0.1",
                    screenPolicy = policy,
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 60,
                    port = carLifePort,
                )

            assertEquals(1280, carLifeBuilt.width)
            assertEquals(720, carLifeBuilt.height)
            assertNotNull(carLifeBuilt.plan.externalVideoSource)
            carLifeBuilt.plan.externalVideoSource!!.requestKeyFrame()
            assertEquals(1, carLifePort.currentCarLifeCalls)
        } finally {
            client.close()
        }
    }

    @Test
    fun buildCapsExperimentalPanelGeometryWithinCanvasLimitsAndWiresConfigObserver() {
        val client = StreamPipelineTestSupport.client()
        val policy = ReceiverCompatibility.resolve(ReceiverProfile.Signals())
        val factory = AttemptScreenPlanFactory(environmentSampleMs = 5_000L)
        val expPort = FakePort()
        val normalPort = FakePort()

        try {
            val targetGeometry = 2560 to 1600
            val (expectedW, expectedH) =
                DisplaySurfaceReport.fitWithinCanvasLimits(
                    ((2560 * 1.6f).toInt().coerceAtLeast(320) / 2) * 2,
                    ((1600 * 1.6f).toInt().coerceAtLeast(180) / 2) * 2,
                )
            val expAttempt = Attempt(input("10.0.0.2"), RealAttemptScope("plan-exp", observation))
            val expBuilt =
                factory.build(
                    attempt = expAttempt,
                    client = client,
                    setup = setup(width = 2560, height = 1600, experimental = targetGeometry),
                    host = "10.0.0.2",
                    screenPolicy = policy,
                    useDashboard = false,
                    scalePercent = 160,
                    targetFps = 30,
                    port = expPort,
                )

            assertEquals(expectedW, expBuilt.width)
            assertEquals(expectedH, expBuilt.height)
            assertTrue(expPort.logs.any { it.contains("DISPLAY: 实验画布") })
            assertTrue(expPort.logs.any { it.contains("EVENT: 实验面板几何 2560x1600") })

            val observer = expBuilt.plan.hooks.newVideoConfigObserver()
            assertNotNull(observer)
            observer!!.invoke(1920, 1080)
            assertEquals(1, expPort.panelExperimentCalls.size)
            assertEquals(targetGeometry to (1920 to 1080), expPort.panelExperimentCalls.single())

            val normalAttempt = Attempt(input("10.0.0.2"), RealAttemptScope("plan-no-exp", observation))
            val normalBuilt =
                factory.build(
                    attempt = normalAttempt,
                    client = client,
                    setup = setup(width = 1280, height = 720, experimental = null),
                    host = "10.0.0.2",
                    screenPolicy = policy,
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 30,
                    port = normalPort,
                )

            assertNull(normalBuilt.plan.hooks.newVideoConfigObserver())
        } finally {
            client.close()
        }
    }

    @Test
    fun videoFrameObserverFiresFirstFrameOnceAndThrottlesEnvironmentSampling() {
        val client = StreamPipelineTestSupport.client()
        val policy = ReceiverCompatibility.resolve(ReceiverProfile.Signals())
        var nowMs = 1_000L
        val factory =
            AttemptScreenPlanFactory(
                nowUptimeMillis = { nowMs },
                environmentSampleMs = 5_000L,
            )
        val port = FakePort()

        try {
            val attempt = Attempt(input("10.0.0.3"), RealAttemptScope("plan-frames", observation))
            val built =
                factory.build(
                    attempt = attempt,
                    client = client,
                    setup = setup(width = 1280, height = 720),
                    host = "10.0.0.3",
                    screenPolicy = policy,
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 30,
                    port = port,
                )

            val observer = built.plan.hooks.newVideoFrameObserver()
            observer(100)
            nowMs = 3_000L
            observer(200)
            nowMs = 6_000L
            observer(300)

            assertEquals(listOf(100, 200, 300), port.frameBytes)
            assertEquals(1, port.firstFrameCount)
            assertEquals(2, port.environmentSampleCount)
            assertEquals(6_000L, port.lastEnvironmentSampleAtMs)
        } finally {
            client.close()
        }
    }

    @Test
    fun onEndedShortCircuitsDuringRebuildAndNotifiesSameNetworkOtherwise() {
        val rebuildPolicy =
            ReceiverCompatibility
                .resolve(ReceiverProfile.Signals())
                .copy(rebuildScreenOnResourceReturn = true)
        val factory = AttemptScreenPlanFactory(environmentSampleMs = 5_000L)
        val sender = StreamPipelineTestSupport.sender()
        val peer = AirPlayRecordLifecycleTest.Peer()
        val liveClient = connectedClient(peer.port)
        val inactiveClient = StreamPipelineTestSupport.client()
        val executor = Executors.newSingleThreadExecutor()

        try {
            assertTrue(
                executor
                    .submit(Callable { liveClient.reconnect() && liveClient.record() })
                    .get(5, TimeUnit.SECONDS),
            )
            assertNotNull(peer.next())
            liveClient.modes.onChangeModes(
                mapOf(
                    "resources" to
                        listOf(
                            mapOf(
                                "resourceID" to 1L,
                                "transferType" to 3L,
                                "transferPriority" to 500L,
                                "takeConstraint" to 100L,
                                "borrowConstraint" to 100L,
                            ),
                        ),
                ),
            )
            assertTrue(liveClient.modes.screenNeedsRebuild)
            assertTrue(liveClient.sessionActive)

            val rebuildPort =
                FakePort(
                    currentClient = true,
                    currentSender = { it === sender },
                )
            val rebuildAttempt = Attempt(input("10.0.0.4"), RealAttemptScope("plan-rebuild", observation))
            val rebuildPlan =
                factory.build(
                    attempt = rebuildAttempt,
                    client = liveClient,
                    setup = setup(width = 1280, height = 720),
                    host = "10.0.0.4",
                    screenPolicy = rebuildPolicy,
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 30,
                    port = rebuildPort,
                )

            rebuildPlan.plan.hooks.onSenderCreated(sender)
            StreamPipelineTestSupport.setFramesSent(sender, 1L)
            rebuildPlan.plan.hooks.onEnded(sender)

            assertTrue(rebuildPort.logs.any { it.contains("SCREEN: 主屏让出后视频端口已关闭，等待车机归还主屏") })
            assertTrue(rebuildPort.endedCaptures.isEmpty())
            assertTrue(rebuildPort.sameNetworkInvites.isEmpty())

            val handoff =
                ScreenHandoffRelease(liveClient.modes, liveClient.connectionGeneration) { _, _ ->
                    ScreenHandoffRelease.Outcome.Released
                }
            val selectedRelease = FakePort(currentClient = true, currentSender = { it === sender }).apply { this.handoff = handoff }
            val releasedPlan =
                factory.build(
                    attempt = Attempt(input("127.0.0.1"), RealAttemptScope("return-before-eof", observation)),
                    client = liveClient,
                    setup = setup(1280, 720),
                    host = "127.0.0.1",
                    screenPolicy = ReceiverCompatibility.resolve(ReceiverProfile.Signals()),
                    useDashboard = true,
                    scalePercent = 100,
                    targetFps = 30,
                    port = selectedRelease,
                    borrowMode = ScreenBorrowMode.RELEASE,
                )
            liveClient.modes.onChangeModes(ScreenBorrowReplay.request(ModeArbiter.TRANSFER_UNBORROW))
            releasedPlan.plan.hooks.onEnded(sender)
            assertTrue("归还先于EOF仍需保留同轮恢复", handoff.awaitingRebuild)
            assertTrue(selectedRelease.endedCaptures.isEmpty())
            handoff.endWait()

            val networkA = ShadowNetwork.newInstance(101)
            val networkB = ShadowNetwork.newInstance(202)
            val invite = CtrlInviteEvidence(receivedAtMillis = 42L, target = "10.0.0.5", localAddress = null, network = networkA)
            val sameNetPort =
                FakePort(
                    currentClient = true,
                    currentSender = { it === sender },
                    network = networkA,
                    inviteEvidence = invite,
                )
            val sameNetAttempt = Attempt(input("10.0.0.5"), RealAttemptScope("plan-same-net", observation))
            val sameNetPlan =
                factory.build(
                    attempt = sameNetAttempt,
                    client = inactiveClient,
                    setup = setup(width = 1280, height = 720),
                    host = "10.0.0.5",
                    screenPolicy = ReceiverCompatibility.resolve(ReceiverProfile.Signals()),
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 30,
                    port = sameNetPort,
                )

            sameNetPlan.plan.hooks.onSenderCreated(sender)
            sameNetPlan.plan.hooks.onEnded(sender)

            assertEquals(1, sameNetPort.endedCaptures.size)
            val capture = sameNetPort.endedCaptures.single()
            assertSame(sender, capture.senderIdentity())
            assertEquals(sameNetAttempt.diagnosticAttempt, capture.attempt)
            assertEquals("10.0.0.5", capture.peerAddress)
            capture.closeDashboard()
            assertEquals(1, sameNetPort.closeDashboardCount)
            assertEquals(listOf<CtrlInviteEvidence<Network>?>(invite), sameNetPort.sameNetworkInvites)

            val diffNetPort =
                FakePort(
                    currentClient = true,
                    currentSender = { it === sender },
                    network = networkA,
                    inviteEvidence = invite,
                )
            val diffNetPlan =
                factory.build(
                    attempt = Attempt(input("10.0.0.6"), RealAttemptScope("plan-diff-net", observation)),
                    client = inactiveClient,
                    setup = setup(width = 1280, height = 720),
                    host = "10.0.0.6",
                    screenPolicy = ReceiverCompatibility.resolve(ReceiverProfile.Signals()),
                    useDashboard = false,
                    scalePercent = 100,
                    targetFps = 30,
                    port = diffNetPort,
                )

            diffNetPlan.plan.hooks.onSenderCreated(sender)
            diffNetPort.network = networkB
            diffNetPlan.plan.hooks.onEnded(sender)

            assertEquals(1, diffNetPort.endedCaptures.size)
            assertTrue(diffNetPort.sameNetworkInvites.isEmpty())
        } finally {
            sender.stop()
            liveClient.close()
            inactiveClient.close()
            peer.close()
            executor.shutdownNow()
        }
    }

    private fun connectedClient(port: Int): AirPlayClient {
        val endpoint =
            Iap2SenderSession.CarPlayEndpoint(
                ssid = "test",
                passphrase = "",
                channel = 0,
                securityType = 0,
                airPlayPort = port,
                deviceIdentifier = null,
                publicKey = null,
                sourceVersion = "320.17.7",
                ipAddresses = listOf("127.0.0.1"),
                receiverSignals = ReceiverProfile.Signals(manufacturer = "CHERY", model = "Tiggo"),
            )
        return AirPlayClient(endpoint, log = {})
    }

    private fun setup(
        width: Int,
        height: Int,
        experimental: Pair<Int, Int>? = null,
    ): AirPlayClient.SetupInfo =
        AirPlayClient.SetupInfo(
            eventPort = 1,
            timingPort = 2,
            keepAlivePort = null,
            enabledFeatures = emptyList(),
            displayWidth = width,
            displayHeight = height,
            displayUuid = "display-0",
            maxFps = 30,
            experimentalPanelGeometry = experimental,
        )

    private fun input(peerAddress: String): AttemptInput =
        AttemptInput(
            context = context,
            endpoint =
                Iap2SenderSession.CarPlayEndpoint(
                    ssid = "ssid",
                    passphrase = "",
                    channel = 0,
                    securityType = 0,
                    airPlayPort = 7000,
                    deviceIdentifier = null,
                    publicKey = null,
                    sourceVersion = null,
                    ipAddresses = listOf(peerAddress),
                ),
            source = "test",
            peerAddress = peerAddress,
            verifiedCurrentNetwork = null,
            requireCurrentBinding = false,
            claimLease = null,
        )

    private class FakePort(
        var currentClient: Boolean = false,
        var currentSender: (VideoSender) -> Boolean = { false },
        var network: Network? = null,
        var inviteEvidence: CtrlInviteEvidence<Network>? = null,
    ) : AttemptScreenPlanPort {
        override var lastEnvironmentSampleAtMs: Long = 0L
        var currentCarLifeCalls = 0
        var closeDashboardCount = 0
        val frameBytes = mutableListOf<Int>()
        var firstFrameCount = 0
        var environmentSampleCount = 0
        val panelExperimentCalls = mutableListOf<Pair<Pair<Int, Int>, Pair<Int, Int>>>()
        val endedCaptures = mutableListOf<VideoEndCapture<VideoSender, CarLifeSession>>()
        val sameNetworkInvites = mutableListOf<CtrlInviteEvidence<Network>?>()
        val logs = mutableListOf<String>()

        /** 测试接线使用的本轮交接状态。 */
        var handoff: ScreenHandoffRelease? = null

        override fun carLife(): CarLifeSession? = null

        override fun currentCarLife(): CarLifeSession? {
            currentCarLifeCalls++
            return null
        }

        override fun closeDashboard() {
            closeDashboardCount++
        }

        override fun isCurrentClient(): Boolean = currentClient

        override fun isCurrentVideoSender(sender: VideoSender): Boolean = currentSender(sender)

        /** 接入真实交接状态。@param generation 本轮代次。@return 是否保留视频EOF。 */
        override fun retainScreenHandoff(generation: Long): Boolean = handoff?.observeScreenEnd(generation) == true

        override fun currentNetwork(): Network? = network

        override fun currentCtrlInviteEvidence(): CtrlInviteEvidence<Network>? = inviteEvidence

        override fun onScreenOutputSuspended(suspended: Boolean) = Unit

        override fun onVideoFrameSent(bytes: Int) {
            frameBytes += bytes
        }

        override fun onFirstVideoFrame() {
            firstFrameCount++
        }

        override fun onEnvironmentSampleDue() {
            environmentSampleCount++
        }

        override fun reportPanelExperiment(
            target: Pair<Int, Int>,
            actualWidth: Int,
            actualHeight: Int,
            lastReported: AtomicReference<Pair<Int, Int>?>,
        ) {
            panelExperimentCalls += target to (actualWidth to actualHeight)
        }

        override fun handleVideoEnded(capture: VideoEndCapture<VideoSender, CarLifeSession>) {
            endedCaptures += capture
        }

        override fun onScreenStreamEndedOnSameNetwork(inviteBeforeStream: CtrlInviteEvidence<Network>?) {
            sameNetworkInvites += inviteBeforeStream
        }

        override fun appendLog(line: String) {
            logs += line
        }
    }
}
