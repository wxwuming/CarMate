/** 验证地图显示归属诊断能区分目标屏、编码屏和手机屏，并保持未知与脱敏边界。 */
package com.wxwuming.carmate.ui.car.projection.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 任务归属诊断的纯 JVM 回归。 */
class DashboardTaskReporterTest {
    /** 正常嵌入只报告目标屏可见，不报告地图覆盖自绘，无入参、无返回值。 */
    @Test
    fun normalNavigationRemainsOnTheApplicationDisplay() {
        val lines = mutableListOf<String>()
        DashboardTaskReporter(lines::add).report(sample(NORMAL_TASKS))
        assertTrue(lines.single().contains("dashboardVisible=true appOnTarget=true appOnDashboard=false appOnPhone=false"))
    }

    /** 编码屏上出现百度时可明确观察，不自动移动任务，无入参、无返回值。 */
    @Test
    fun navigationOnTheDashboardIsReportedWithoutClaimingAConfirmedRootCause() {
        val lines = mutableListOf<String>()
        val snapshot =
            NORMAL_TASKS
                .replace("$DASHBOARD_PACKAGE/.Dashboard", "$MAP_PACKAGE/.FullMap")
                .replace("$MAP_PACKAGE/.Embedded userId=0 visible=true", "$MAP_PACKAGE/.Embedded userId=0 visible=false")
        DashboardTaskReporter(lines::add).report(sample(snapshot))
        assertTrue(lines.single().contains("dashboardVisible=false appOnTarget=false appOnDashboard=true"))
    }

    /** 地图任务回到手机屏时单独报告，无入参、无返回值。 */
    @Test
    fun navigationOnThePhoneHasItsOwnObservation() {
        val lines = mutableListOf<String>()
        val snapshot = NORMAL_TASKS + "\nRootTask id=3 displayId=0 userId=0\n taskId=3: $MAP_PACKAGE/.Phone userId=0 visible=true"
        DashboardTaskReporter(lines::add).report(sample(snapshot))
        assertTrue(lines.single().contains("appOnPhone=true"))
    }

    /** Shell 失败不假装地图或自绘已退出，无入参、无返回值。 */
    @Test
    fun unavailableSnapshotsStayUnknown() {
        val lines = mutableListOf<String>()
        val reporter = DashboardTaskReporter(lines::add)
        reporter.report(sample(null))
        assertTrue(lines.single().contains("readOk=false dashboardVisible=unknown appOnTarget=unknown"))
        reporter.report(sample("Permission Denial: private user text"))
        assertTrue(lines.last().contains("readOk=true dashboardVisible=unknown"))
        assertFalse(lines.last().contains("private user text"))
    }

    /** 稳定重复事件不刷日志，原任务列表与包名均不输出，无入参、无返回值。 */
    @Test
    fun stableObservationsAreDeduplicatedAndNeverExposeTheSnapshot() {
        val lines = mutableListOf<String>()
        val reporter = DashboardTaskReporter(lines::add)
        val snapshot = NORMAL_TASKS + "\nRootTask id=9 displayId=999 userId=0\n taskId=9: com.private.owner/.Account visible=true"
        assertTrue(reporter.report(sample(snapshot)))
        assertFalse(reporter.report(sample(snapshot)))
        val line = lines.single()
        assertFalse(line.contains("com.private.owner"))
        assertFalse(line.contains(MAP_PACKAGE))
        assertFalse(line.contains("RootTask"))
        assertFalse(line.contains("Account"))
    }

    /** 原因只能来自固定清单，避免任意用户文本进入日志，无入参、无返回值。 */
    @Test
    fun arbitraryReasonTextIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            DashboardTaskSample("private user text", DASHBOARD_DISPLAY, APP_DISPLAY, NORMAL_TASKS, DASHBOARD_PACKAGE, MAP_PACKAGE)
        }
    }

    /**
     * 创建当前会话的非身份观察。
     * @param snapshot 后台读取结果，失败时为空。
     * @return 已解析的归属事实，不保留原文。
     */
    private fun sample(snapshot: String?): DashboardTaskSample =
        DashboardTaskSample(
            DashboardTaskProbeReason.MAP_CHECK,
            DASHBOARD_DISPLAY,
            APP_DISPLAY,
            snapshot,
            DASHBOARD_PACKAGE,
            MAP_PACKAGE,
        )

    private companion object {
        /** 测试编码屏 ID，不对应真实设备。 */
        const val DASHBOARD_DISPLAY = 71

        /** 测试嵌入应用屏 ID，不对应真实设备。 */
        const val APP_DISPLAY = 72

        /** 测试自绘包名。 */
        const val DASHBOARD_PACKAGE = "com.example.dashboard"

        /** 已公开的目标地图包名，诊断输出不得包含它。 */
        const val MAP_PACKAGE = "com.baidu.BaiduMap"

        /** 两个会话屏上导航正常嵌入时的系统任务形状。 */
        val NORMAL_TASKS =
            """
            RootTask id=1 displayId=$DASHBOARD_DISPLAY userId=0
              taskId=1: $DASHBOARD_PACKAGE/.Dashboard userId=0 visible=true
            RootTask id=2 displayId=$APP_DISPLAY userId=0
              taskId=2: $MAP_PACKAGE/.Embedded userId=0 visible=true
            """.trimIndent()
    }
}
