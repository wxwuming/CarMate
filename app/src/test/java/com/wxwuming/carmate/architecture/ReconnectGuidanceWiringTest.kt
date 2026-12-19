package com.wxwuming.carmate.architecture

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReconnectGuidanceWiringTest {
    private val repo = SourceTree.repoRoot
    private val activity = SourceTree.mainKotlinFiles.getValue("MainActivity.kt").readText()
    private val driveScreen = SourceTree.mainKotlinFiles.getValue("ui/compose/screens/DriveScreen.kt").readText()
    private val zh = File(repo, "app/src/main/res/values/strings_main.xml").readText()
    private val en = File(repo, "app/src/main/res/values-en/strings_main.xml").readText()

    @Test
    fun activeCircuitBreakerShowsGuidanceOnTheMainScreen() {
        assertTrue(
            "MainActivity 必须通过 reconnectGuidanceBlock 驱动熔断引导显隐",
            activity.contains("showReconnectGuidance = reconnectBlock != null"),
        )
        assertTrue(
            "DriveScreen 必须按 showReconnectGuidance 控制引导卡可见性",
            driveScreen.contains("visible = state.showReconnectGuidance"),
        )
        assertTrue(
            "DriveScreen 引导卡必须使用专门的文案",
            driveScreen.contains("stringResource(R.string.main_reconnect_guidance)"),
        )
    }

    @Test
    fun guidanceCoversPairingRemovalAndCompetingConnectionsInBothLanguages() {
        val zhGuidance = string(zh, "main_reconnect_guidance")
        val enGuidance = string(en, "main_reconnect_guidance")

        listOf("手机", "车机", "删除", "重新配对", "CarMate", "CarPlay", "蓝牙").forEach {
            assertTrue("中文引导缺少「$it」", zhGuidance.contains(it))
        }
        listOf("phone", "head unit", "Remove", "pair again", "CarMate", "CarPlay", "Bluetooth").forEach {
            assertTrue("English guidance is missing \"$it\"", enGuidance.contains(it))
        }
    }

    private fun string(
        xml: String,
        key: String,
    ): String =
        Regex("""<string name="$key">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)
            ?.groupValues
            ?.get(1)
            ?: error("missing string resource $key")
}
