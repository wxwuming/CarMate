/** 钉住免责声明仅在未接受当前版本时强制弹出、接受后不再重复弹出，且保留手动只读重看与 remote 台架门禁。 */
package com.wxwuming.carmate.architecture

import org.junit.Assert.assertTrue
import org.junit.Test

/** 启动链涉及完整主页，用既有源码扫描器检查调用边，不驱动连接，无构造参数。 */
class DisclaimerEntryTest {
    /** 未接受当前版本时启动强制弹窗，菜单入口始终只读重看，onResume 续弹未完成的强制弹窗。 */
    @Test
    fun disclaimerIsGatedByAcceptedVersionAtLaunchAndReadOnlyManually() {
        val activity = SourceTree.scan("MainActivity.kt").code.replace(Regex("\\s+"), " ")

        assertTrue(activity.contains("needsDisclaimerAtLaunch( DisclaimerPrefs.acceptedVersion(this), DisclaimerPrefs.CURRENT_VERSION, )"))
        assertTrue(activity.contains("showDisclaimer(requireAcceptance = true)"))
        assertTrue(
            activity.contains(
                "findViewById<LinearLayout>(R.id.btnDisclaimer).setOnClickListener { showDisclaimer(requireAcceptance = false) }",
            ),
        )
        assertTrue(
            activity.contains("if (!isFinishing && !isDestroyed && DisclaimerPrefs.hasAcceptedCurrent(this)) { maybeShowWhatsNew() }"),
        )
        assertTrue(activity.contains("outState.putLong(KEY_DISCLAIMER_DEADLINE, disclaimerDeadlineAt)"))
    }

    /** 弹窗支持强制接受（不可取消、倒计时与滑到底、写入偏好）和只读重看两种形态。 */
    @Test
    fun dialogSupportsForcedAcceptanceAndReadOnlyModes() {
        val dialog = SourceTree.scan("legal/DisclaimerDialog.kt").code
        val layout = SourceTree.repoRoot.resolve("app/src/main/res/layout/dialog_disclaimer.xml").readText()

        assertTrue(dialog.contains("dialog.setCancelable(!requireAcceptance)"))
        assertTrue(dialog.contains("dialog.setCanceledOnTouchOutside(!requireAcceptance)"))
        assertTrue(dialog.contains("DisclaimerPrefs.accept(activity)"))
        assertTrue(layout.contains("android:id=\"@+id/btnDecline\""))
        assertTrue(layout.contains("android:id=\"@+id/btnAccept\""))
        assertTrue(layout.contains("android:enabled=\"false\""))
    }

    /** remote 台架同时要求 DEBUG 构建、已接受免责声明和 DUMP 调用权限。 */
    @Test
    fun remoteBenchRetainsDebugDisclaimerAndManifestPermissionGuards() {
        val remoteRoot = SourceTree.repoRoot.resolve("app/src/remote")
        val bench = KotlinSource.scan(remoteRoot.resolve("java/com/wxwuming/carmate/bridge/UsbMediaBenchActivity.kt").readText()).code
        val manifest = remoteRoot.resolve("AndroidManifest.xml").readText()
        val declaration =
            checkNotNull(Regex("""<activity\b[^>]*android:name="\.bridge\.UsbMediaBenchActivity"[^>]*>""").find(manifest)).value

        assertTrue(bench.contains("if (!BuildConfig.DEBUG || !DisclaimerPrefs.hasAcceptedCurrent(this))"))
        assertTrue(declaration.contains("android:permission=\"android.permission.DUMP\""))
    }
}
