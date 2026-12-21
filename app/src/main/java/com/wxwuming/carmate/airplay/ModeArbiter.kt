/** 管理单个 CarPlay 控制连接的屏幕和音频归属、借用与归还约束。 */
package com.wxwuming.carmate.airplay

/**
 * CarPlay 资源仲裁（主屏 resourceID=1、主音频 resourceID=2）的手机侧状态。
 *
 * 协议角色：车机用 `changeModes` 请求资源、用 `requestUI` 请求显示界面（可能源于用户点选）；手机是仲裁方，
 * 用 `modesChanged` 报告**当前**归属（entity：1=手机，2=车机）。旧实现无论车机说什么都回「手机持有」，
 * 帕萨特 2025（VW4211）2026-11-01 实测：
 * - 22:45 一轮 `/info modes` 里车机以 userInitiated(500) 优先级/约束持有主屏，手机开场直接宣称持有
 *   被车机无视：无画面、车机持续要关键帧，点图标 7 次也切不过去；
 * - 22:46 一轮车机只以 niceToHave(100) 持有，开场宣称持有生效：出画、触控 832 条；
 * - 同一轮用户回原车主界面时车机发 `changeModes`（take 主屏，500/500），手机仍回「手机持有」，
 *   之后点图标 6 次都回不到 CarPlay。
 * 这里按报告归属：车机以 userInitiated 拿走时如实回 entity=2，用户点图标（用户发起，满足 500 约束）时
 * 再拿回 entity=1。约束 never(1000) 时不抢。
 *
 * 23:02:42 一轮（上一轮异常断开后车机停在原车界面）：`/info` 主屏 100/100，手机开场宣称持有，
 * 车机仍持续要关键帧；用户点图标时手机状态没变、重发同样的 modesChanged 被车机无视。用户点图标本身
 * 说明车机此刻在原车界面，所以「本就归手机」时要先报一次让出、再报拿回，让车机看到一次真实的归属切换。
 * @constructor 创建独立的控制连接仲裁状态，无入参。
 */
internal class ModeArbiter {
    /** 协议资源实体的固定取值。@constructor 固定实体编码。@param code 资源声明中的整数编码。 */
    sealed class Entity private constructor(
        /** 资源声明中的实体编码，无单位。 */
        val code: Long,
    ) {
        /** 手机控制端。 */
        data object CONTROLLER : Entity(CONTROLLER_ENTITY_CODE)

        /** 车机接收端。 */
        data object ACCESSORY : Entity(ACCESSORY_ENTITY_CODE)
    }

    /**
     * 单项资源的归属及约束。
     * @constructor 初始化资源，无参数时由手机持有。
     * @param owner 当前持有者。
     * @param permanent 借用前的永久持有者。
     * @param borrowed 是否处于临时借用状态。
     * @param takeConstraint 永久接管的优先级门槛，无单位。
     * @param borrowConstraint 临时借用的优先级门槛，无单位。
     * @param unborrowConstraint 提前收回借用的优先级门槛，无单位。
     */
    private class Resource(
        /** 当前持有者。 */
        var owner: Entity = Entity.CONTROLLER,
        /** 借用结束时应恢复的永久持有者。 */
        var permanent: Entity = Entity.CONTROLLER,
        /** 当前持有是否来自临时借用。 */
        var borrowed: Boolean = false,
        /** 接管资源所需的最低优先级。 */
        var takeConstraint: Int = CONSTRAINT_ANYTIME,
        /** 借用资源所需的最低优先级。 */
        var borrowConstraint: Int = CONSTRAINT_ANYTIME,
        /** 提前收回借用所需的最低优先级。 */
        var unborrowConstraint: Int = CONSTRAINT_ANYTIME,
    )

    /** 本连接主屏和主音频的独立状态。 */
    private val resources = linkedMapOf(SCREEN to Resource(), MAIN_AUDIO to Resource())
    /** 主屏曾让出，等待恢复流后清除。 */
    private var screenRelinquished = false
    /** 音频接管受约束阻止，等待重试。 */
    private var audioClaimPending = false

    /** 本次高约束借屏的本地身份，区分等待应答期间发生的归还和再次借用，不保存车机标识。 */
    @Volatile
    var screenBorrowTicket: ScreenHandoffRelease.Ticket? = null
        private set

    /** 运行期 TAKE 或用户发起 BORROW 让出主屏的本地身份，供显式释放屏幕流实验复核。 */
    @Volatile
    var screenHandoffTicket: ScreenHandoffRelease.Ticket? = null
        private set

    /** 屏幕当前是否归手机（诊断与是否值得补关键帧）。 */
    @get:Synchronized
    val phoneOwnsScreen: Boolean get() = resources.getValue(SCREEN).owner == Entity.CONTROLLER

    /** 主屏让出后是否尚未完成屏幕流重建。 */
    @get:Synchronized
    val screenNeedsRebuild: Boolean get() = screenRelinquished

    /** 主音频资源当前是否归手机；车机占用/借用时音频 SETUP 拒绝不是格式不兼容。 */
    @get:Synchronized
    val phoneOwnsAudio: Boolean get() = resources.getValue(MAIN_AUDIO).owner == Entity.CONTROLLER

    /** 音频 claim 曾因约束被拒、仍在等车机归还：调用方不应把本次未启动记成音频故障。 */
    @get:Synchronized
    val audioClaimAwaitingReturn: Boolean get() = audioClaimPending

    /** `/info` 的 `modes`：车机开场的资源请求。返回一行说明。 */
    @Synchronized
    fun applyInitial(modes: Map<*, *>?): String = applyRequests(modes, initial = true)

    /** 车机 `changeModes` 的 params。返回一行说明。 */
    @Synchronized
    fun onChangeModes(params: Map<*, *>?): String = applyRequests(params, initial = false)

    /**
     * 界面请求的仲裁结果。
     * @constructor 保存本次请求的后续动作。
     * @param note 脱敏诊断说明。
     * @param retake 是否需先声明让出再拿回。
     * @param rebuildStream 是否需重建已让出的屏幕流。
     * @param allowed 现有约束是否允许显示请求。
     */
    class UiRequest(
        /** 本次资源仲裁的诊断说明。 */
        val note: String,
        /** 主屏本就归手机时是否需先让出再拿回。 */
        val retake: Boolean,
        /** 本次显示请求是否要求重建屏幕流。 */
        val rebuildStream: Boolean = false,
        /** 请求是否通过现有主屏约束。 */
        val allowed: Boolean = true,
    )

    /**
     * 按用户发起优先级处理车机的界面显示请求，不据此断言用户实际点选或影像已退出。
     *
     * 与 [onUserReturnedToCar] 对称：返回车机时主屏与主音频一起交还，重新进入时也必须
     * 一起拿回。只拿回主屏会让 `modesChanged` 继续报「主音频=车机」，车机不会播放
     * CarPlay 声音（艾瑞泽 8，2026-11-06：0x10021 返回车机后点图标重进无声）。
     * @param takeAudio 本轮音频已运行时是否同时请求主音频，仍遵循其约束。
     * @return 资源请求是否允许，以及沿用现有回屏流程的说明和动作意图。
     */
    @Synchronized
    fun onUserRequestedUi(takeAudio: Boolean = true): UiRequest {
        val screen = resources.getValue(SCREEN)
        if (screen.owner == Entity.CONTROLLER) {
            val audioNote = if (takeAudio) retakeMainAudioForUserRequest() else ""
            return UiRequest("主屏本就归手机，先报让出再拿回$audioNote", retake = true, rebuildStream = screenRelinquished)
        }
        val constraint = if (screen.borrowed) screen.unborrowConstraint else screen.takeConstraint
        if (constraint > PRIORITY_USER_INITIATED) {
            return UiRequest("车机持有主屏的约束高于 userInitiated，不抢", retake = false, allowed = false)
        }
        val audioNote = if (takeAudio) retakeMainAudioForUserRequest() else ""
        screen.owner = Entity.CONTROLLER
        screen.permanent = Entity.CONTROLLER
        screen.borrowed = false
        screenBorrowTicket = null
        screenHandoffTicket = null
        val rebuild = screenRelinquished
        return UiRequest("请求显示 UI，拿回主屏（车机约束 $constraint ≤ userInitiated）$audioNote", retake = false, rebuildStream = rebuild)
    }

    /** 用户请求时按约束接管音频；无入参，返回接管或拒绝的诊断后缀。 */
    private fun retakeMainAudioForUserRequest(): String {
        val audio = resources.getValue(MAIN_AUDIO)
        if (audio.owner == Entity.CONTROLLER) return ""
        val constraint = if (audio.borrowed) audio.unborrowConstraint else audio.takeConstraint
        if (constraint > PRIORITY_USER_INITIATED) {
            return "；主音频约束 $constraint 高于 userInitiated，不抢"
        }
        audio.owner = Entity.CONTROLLER
        audio.permanent = Entity.CONTROLLER
        audio.borrowed = false
        audio.takeConstraint = CONSTRAINT_ANYTIME
        return "；同时拿回主音频（约束 $constraint）"
    }

    /**
     * 音频接管结果。
     * @constructor 保存接管操作结果。
     * @param note 脱敏诊断说明。
     * @param claimed 是否已由手机持有。
     */
    class AudioClaim(
        /** 音频接管操作的诊断说明。 */
        val note: String,
        /** 手机是否实际持有主音频。 */
        val claimed: Boolean,
    )

    /**
     * 建立主音频流前由手机接管主音频。
     *
     * 真 iPhone 的顺序是先报 `mainAudio controller`，约 2.5 s 后才 `Main audio setting up`。
     * 若 `/info` 里主音频仍归车机（take）或被车机借用（borrow），直接发音频 `SETUP` 时
     * VW4131 会以 `400 Bad Request` 拒绝三档候选；先报归手机可避免把资源仲裁失败误判成编码或格式问题。
     * 但车机以高于 userInitiated 的约束持有或借用（例如倒车提示音）时不能抢占，如实保持原归属。
     * 无入参；返回音频是否接管及对应说明。
     */
    @Synchronized
    fun onAudioStreamStarting(): AudioClaim {
        val audio = resources.getValue(MAIN_AUDIO)
        if (audio.owner == Entity.CONTROLLER) {
            audioClaimPending = false
            return AudioClaim("主音频本就归手机", claimed = true)
        }
        val constraint = if (audio.borrowed) audio.unborrowConstraint else audio.takeConstraint
        if (constraint > PRIORITY_USER_INITIATED) {
            audioClaimPending = true
            return AudioClaim("车机持有主音频的约束 $constraint 高于 userInitiated，不抢占", claimed = false)
        }
        audio.owner = Entity.CONTROLLER
        audio.permanent = Entity.CONTROLLER
        audio.borrowed = false
        audio.takeConstraint = CONSTRAINT_ANYTIME
        audioClaimPending = false
        return AudioClaim("音频流建立前接管主音频（车机约束 $constraint ≤ userInitiated）", claimed = true)
    }

    /**
     * claim 因约束被拒后，约束已解除或主音频已归还时返回 true，调用方应重试建立音频流。
     * 只消费一次；主音频仍被高约束占用时保持待重试状态。
     * 无入参；返回是否可重试。
     */
    @Synchronized
    fun consumeAudioClaimRetry(): Boolean {
        if (!audioClaimPending) return false
        val audio = resources.getValue(MAIN_AUDIO)
        val constraint = if (audio.borrowed) audio.unborrowConstraint else audio.takeConstraint
        // 归还（owner=phone）或约束降到 userInitiated 及以下都值得重试；两者都不满足时
        // 继续等待，避免每次 changeModes 都白跑一次 SETUP。
        if (audio.owner != Entity.CONTROLLER && constraint > PRIORITY_USER_INITIATED) return false
        audioClaimPending = false
        return true
    }

    /**
     * 用户在 CarWith 或自绘 UI 点了「返回车机」：主屏与主音频都报归车机，与真 iPhone 点车机原生图标回到车机界面一致。
     * takeConstraint 放宽到 anytime，用户之后再点 CarPlay 图标（requestUI）仍可拿回。
     * 若主屏由手机让出给车机，同时签发一次本地让屏票据，使显式启用的释放流实验按同一路径拆掉 type-110 屏幕流。
     * 无入参；返回当前资源说明。
     */
    @Synchronized
    fun onUserReturnedToCar(): String {
        val relinquishing = resources.getValue(SCREEN).owner == Entity.CONTROLLER
        screenBorrowTicket = null
        for (resource in resources.values) {
            resource.owner = Entity.ACCESSORY
            resource.permanent = Entity.ACCESSORY
            resource.borrowed = false
            resource.takeConstraint = CONSTRAINT_ANYTIME
        }
        screenRelinquished = true
        screenHandoffTicket =
            when {
                relinquishing -> ScreenHandoffRelease.Ticket()
                else -> screenHandoffTicket
            }
        return describe()
    }

    /** 屏幕流恢复成功时清除待重建标记；无入参、无返回值，车机仍持屏时保持等待。 */
    @Synchronized
    fun onScreenStreamRestored() {
        if (phoneOwnsScreen) screenRelinquished = false
    }

    /** modesChanged 的 resources 段；[releaseScreen] = 本条报主屏归车机（拿回前的让出），不改记录的归属。 */
    @Synchronized
    fun resourcesPayload(releaseScreen: Boolean = false): List<Map<String, Any?>> =
        resources.map { (id, resource) ->
            val released = releaseScreen && id == SCREEN
            linkedMapOf<String, Any?>(
                "resourceID" to id,
                "entity" to (if (released) Entity.ACCESSORY else resource.owner).code,
                "permanentEntity" to (if (released) Entity.ACCESSORY else resource.permanent).code,
            )
        }

    /** 生成当前归属与约束的诊断摘要；无入参，返回脱敏文本。 */
    @Synchronized
    fun describe(): String =
        resources.entries.joinToString(" ") { (id, resource) ->
            val name = if (id == SCREEN) "主屏" else "主音频"
            val owner =
                when {
                    resource.owner == Entity.CONTROLLER -> "手机"
                    resource.borrowed -> "车机借用"
                    else -> "车机"
                }
            // 借用期间真正约束 requestUI / 音频 claim 的是 unborrowConstraint。
            val constraint = if (resource.borrowed) resource.unborrowConstraint else resource.takeConstraint
            "$name=$owner(约束 $constraint)"
        }

    /** 解析 [container] 的资源请求，按 [initial] 区分初始与运行期归属，返回当前仲裁摘要。 */
    private fun applyRequests(
        container: Map<*, *>?,
        initial: Boolean,
    ): String {
        val requests = container?.get("resources") as? List<*> ?: return "无资源请求，保持 ${describe()}"
        var screenTransfer: Int? = null
        for (entry in requests) {
            val request = entry as? Map<*, *> ?: continue
            val rawId = request["resourceID"] as? Number ?: continue
            val resourceId = rawId.toLong()
            if (rawId.toDouble() != resourceId.toDouble()) continue
            val resource = resources[resourceId] ?: continue
            val previousOwner = resource.owner
            val type = (request["transferType"] as? Number)?.toInt() ?: continue
            val rawTransferType = (request["transferType"] as? Number)?.toDouble()
            val rawPriority = (request["transferPriority"] as? Number)?.toDouble()
            val rawUnborrowConstraint = (request["unborrowConstraint"] as? Number)?.toDouble()
            val priority = (request["transferPriority"] as? Number)?.toInt() ?: PRIORITY_NICE_TO_HAVE
            val takeConstraint = (request["takeConstraint"] as? Number)?.toInt() ?: CONSTRAINT_ANYTIME
            val borrowConstraint = (request["borrowConstraint"] as? Number)?.toInt() ?: CONSTRAINT_ANYTIME
            val unborrowConstraint =
                (request["unborrowConstraint"] as? Number)?.toInt() ?: borrowConstraint
            when (type) {
                TRANSFER_TAKE ->
                    // 开场 niceToHave 的 take = 「没人要就先放车机」：手机要，就归手机（旧行为，22:46 一轮实测可出画）
                    if (initial && priority < PRIORITY_USER_INITIATED) {
                        resource.owner = Entity.CONTROLLER
                        resource.permanent = Entity.CONTROLLER
                        resource.borrowed = false
                        resource.takeConstraint = CONSTRAINT_ANYTIME
                    } else {
                        resource.owner = Entity.ACCESSORY
                        resource.permanent = Entity.ACCESSORY
                        resource.borrowed = false
                        resource.takeConstraint = takeConstraint
                        resource.borrowConstraint = borrowConstraint
                    }
                TRANSFER_UNTAKE -> {
                    resource.owner = Entity.CONTROLLER
                    resource.permanent = Entity.CONTROLLER
                    resource.borrowed = false
                    resource.takeConstraint = CONSTRAINT_ANYTIME
                }
                TRANSFER_BORROW -> {
                    resource.owner = Entity.ACCESSORY
                    resource.borrowed = true
                    resource.borrowConstraint = borrowConstraint
                    resource.unborrowConstraint = unborrowConstraint
                }
                TRANSFER_UNBORROW -> {
                    resource.owner = resource.permanent
                    resource.borrowed = false
                }
            }
            if (resourceId == SCREEN) {
                if (!initial) screenTransfer = type
                val relinquishing = !initial && previousOwner == Entity.CONTROLLER && resource.owner == Entity.ACCESSORY
                if (relinquishing) screenRelinquished = true
                screenBorrowTicket =
                    when {
                        initial ||
                            rawTransferType != TRANSFER_BORROW.toDouble() ||
                            rawPriority != PRIORITY_USER_INITIATED.toDouble() ||
                            rawUnborrowConstraint != CONSTRAINT_NEVER.toDouble() -> null
                        relinquishing -> ScreenHandoffRelease.Ticket()
                        else -> screenBorrowTicket
                    }
                val releasableTransfer =
                    rawTransferType == TRANSFER_TAKE.toDouble() ||
                        (
                            rawTransferType == TRANSFER_BORROW.toDouble() &&
                                rawPriority == PRIORITY_USER_INITIATED.toDouble() &&
                                (
                                    rawUnborrowConstraint == CONSTRAINT_USER_INITIATED.toDouble() ||
                                        rawUnborrowConstraint == CONSTRAINT_NEVER.toDouble()
                                )
                        )
                screenHandoffTicket =
                    when {
                        initial || type == TRANSFER_UNTAKE || type == TRANSFER_UNBORROW -> null
                        !releasableTransfer -> null
                        relinquishing -> ScreenHandoffRelease.Ticket()
                        else -> screenHandoffTicket
                    }
            }
        }
        return describe() + (screenTransfer?.let { " 主屏 transferType=$it" } ?: "")
    }

    companion object {
        /** 手机实体编码，无单位，用于modesChanged。 */
        private const val CONTROLLER_ENTITY_CODE = 1L
        /** 车机实体编码，无单位，用于modesChanged。 */
        private const val ACCESSORY_ENTITY_CODE = 2L
        /** 主屏资源编号，无单位。 */
        const val SCREEN = 1L
        /** 主音频资源编号，无单位。 */
        const val MAIN_AUDIO = 2L
        /** 永久接管资源的操作编码，无单位。 */
        const val TRANSFER_TAKE = 1
        /** 解除永久接管的操作编码，无单位。 */
        const val TRANSFER_UNTAKE = 2
        /** 临时借用资源的操作编码，无单位。 */
        const val TRANSFER_BORROW = 3
        /** 归还临时借用的操作编码，无单位。 */
        const val TRANSFER_UNBORROW = 4
        /** 低优先级资源请求值，无单位。 */
        const val PRIORITY_NICE_TO_HAVE = 100
        /** 用户发起请求的优先级值，无单位。 */
        const val PRIORITY_USER_INITIATED = 500
        /** 允许任意时刻接管资源的约束值，无单位。 */
        const val CONSTRAINT_ANYTIME = 100
        /** 允许用户发起请求收回借用的约束值，无单位，与对应优先级一致。 */
        const val CONSTRAINT_USER_INITIATED = PRIORITY_USER_INITIATED
        /** 禁止主动收回资源的约束值，无单位，须等待明确归还。 */
        const val CONSTRAINT_NEVER = 1000
    }
}
