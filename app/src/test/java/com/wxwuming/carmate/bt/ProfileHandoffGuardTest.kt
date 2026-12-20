/** 验证配置文件交接不扩大到未知目标、通话、权限缺失或失效轮次。 */
package com.wxwuming.carmate.bt

import org.junit.Assert.assertEquals
import org.junit.Test

/** 运行事实驱动的电话保护回归；默认构造无入参。 */
class ProfileHandoffGuardTest {
    /** 未知与不同品牌只依赖相同事实，默认无目标必须拒绝；无入参、无返回值。 */
    @Test
    fun receiverIdentityDoesNotBypassExplicitTargetAndIdleGuards() {
        for (receiver in listOf("unknown", "Mercedes", "Volkswagen")) {
            assertEquals(
                receiver,
                ProfileHandoffGuard.READY,
                ProfileHandoffGuard.decide(ProfileHandoffState(true, true, true, false, true, false)),
            )
            assertEquals(
                receiver,
                ProfileHandoffGuard.NO_TARGET,
                ProfileHandoffGuard.decide(ProfileHandoffState(false, true, true, false, true, false)),
            )
            assertEquals(
                receiver,
                ProfileHandoffGuard.STALE,
                ProfileHandoffGuard.decide(ProfileHandoffState(true, false, true, false, true, false)),
            )
        }
    }

    /** 无权限和不完整电话事实不能当作空闲；无入参、无返回值。 */
    @Test
    fun missingPermissionAndUnknownServicesNeverReleaseProfiles() {
        assertEquals(
            ProfileHandoffGuard.NO_PERMISSION,
            ProfileHandoffGuard.decide(ProfileHandoffState(true, true, false, false, true, false)),
        )
        for (state in listOf(
            ProfileHandoffState(true, true, true, null, true, false),
            ProfileHandoffState(true, true, true, false, null, false),
            ProfileHandoffState(true, true, true, false, true, null),
        )) {
            assertEquals(ProfileHandoffGuard.UNKNOWN, ProfileHandoffGuard.decide(state))
        }
    }

    /** 来电/通话、VoIP与SCO任一忙碌都保留蓝牙；无入参、无返回值。 */
    @Test
    fun callOrVoiceAudioPreventsHandoff() {
        for (state in listOf(
            ProfileHandoffState(true, true, true, true, true, false),
            ProfileHandoffState(true, true, true, false, false, false),
            ProfileHandoffState(true, true, true, false, true, true),
        )) {
            assertEquals(ProfileHandoffGuard.CALL_ACTIVE, ProfileHandoffGuard.decide(state))
        }
    }
}
