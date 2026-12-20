/** 触摸报告的兼容入口、坐标范围和值模型；描述符位布局交给 input/hid 编译器。 */
package com.wxwuming.carmate.input

import com.wxwuming.carmate.input.hid.HidTouchDescriptor

/**
 * 触摸 HID 报文解析。
 *
 * 两种报文格式，**由设备 HID 描述符区分**（不按车机型号或 uuid 写死）：
 *  - **多槽格式**（DiPlay 测试台）：12 字节 = 2 槽 × 6 字节
 *    [槽号][按下 0/1][X u16LE][Y u16LE]；描述符是 Digitizer(0x0D) 页、每指含
 *    Tip Switch + X/Y 两个 16bit 字段。
 *  - **单指绝对坐标**（奥迪 MIB3 eso_touchScreen）：5 字节
 *    [tip 1bit + 7bit 填充][X u16LE][Y u16LE]；描述符同为 Digitizer 页但字段布局不同。
 *
 * 判定顺序：先看描述符里 X/Y 的 Report Size（16bit）与是否只有一个手指 Collection；
 * 描述符不可用时回退到「报文长度」判据（5B → 单指，12B+ → 多槽）。
 */
object TouchReports {
    /** 旧测试台触摸设备 UUID。 */
    const val TOUCH_UUID_HEX = "2a2a2a2a"

    /** 旧测试台旋钮 UUID。 */
    const val KNOB_UUID_HEX = "2a2a2a2b"

    /** 旧固定格式的槽位数。 */
    private const val SLOTS = 2

    /** 旧固定格式每槽字节数。 */
    private const val BYTES_PER_FINGER = 6

    /**
     * 一次完整扫描中的触点。
     * @constructor 保存触点快照。
     * @param slot 稳定触点 ID，与报文数组下标分离。
     * @param xPixels 源空间横坐标。
     * @param yPixels 源空间纵坐标。
     * @param down 是否仍按下。
     */
    data class Contact(
        /** 稳定触点 ID。 */
        val slot: Int,
        /** 横坐标。 */
        val xPixels: Int,
        /** 纵坐标。 */
        val yPixels: Int,
        /** 按下状态。 */
        val down: Boolean,
    )

    /** 触摸报文格式（由描述符或报文长度判定）。 */
    class Format private constructor() {
        companion object {
            /** 无描述符时的两槽固定格式。 */
            val MULTI_SLOT = Format()

            /** 无描述符时的五字节单指固定格式。 */
            val SINGLE_ABSOLUTE = Format()
        }
    }

    /**
     * 描述符声明的 HID 逻辑坐标范围（两端都含）。
     *
     * CarPlay 车机的触摸数字化仪不一定按 `/info displays[0]` 上报：例如车机对外声明
     * 1280×720 视频表面，触摸屏却按物理面板 1920×720 报绝对坐标。映射 CarWith 触摸时
     * 必须用这份范围，不能拿视频表面尺寸当分母。
     */
    data class CoordinateRange(
        /** 水平最小值。 */
        val minX: Int,
        /** 水平最大值。 */
        val maxX: Int,
        /** 垂直最小值。 */
        val minY: Int,
        /** 垂直最大值。 */
        val maxY: Int,
    ) {
        /** 两个轴是否都有正跨度。 */
        val isValid: Boolean get() = maxX > minX && maxY > minY

        /** 描述逻辑范围；无入参；@return 可读的范围说明。 */
        fun describe(): String = "$minX..$maxX × $minY..$maxY"
    }

    /**
     * 按描述符判定触摸格式；非 Digitizer 页（触摸设备）返回 null。
     *
     * 识别依据：Digitizer 页（0x0D）出现且含 X/Y 的 16bit 输入 → 触摸设备；
     * 单指 Collection（描述符里只有一个 0x22=Contact Identifier 的 Application）
     * 且报文为 5 字节布局 → SINGLE_ABSOLUTE。
     * 该 API 仅供旧固定格式调用点使用；事件通道按完整位布局解码。
     * @param descriptor 设备描述符。
     * @return 旧格式分类，不代表完整多指能力。
     */
    fun formatFromDescriptor(descriptor: ByteArray): Format? {
        val layout = HidTouchDescriptor(descriptor).compile()
        return if (layout.hasAbsoluteXy) {
            if (layout.fingers <= 1) Format.SINGLE_ABSOLUTE else Format.MULTI_SLOT
        } else {
            null
        }
    }

    /**
     * 读取描述符中 X/Y 的逻辑最小/最大值。仅对确认是 Digitizer 的描述符返回。
     *
     * HID 全局项会一直生效到下一个同名项，因此按三个环节取值：记录当前 Logical Minimum/Maximum；
     * 收集本主项前的 Usage；遇到 Input 时若 Usage 含 Generic Desktop X(0x30)/Y(0x31)，保存其范围。
     * 多指描述符的多个 Finger Collection 通常声明相同范围，取第一条即可。
     * @param descriptor 设备声明的描述符。
     * @return 有效坐标范围，缺失或无效时为空。
     */
    fun coordinateRange(descriptor: ByteArray): CoordinateRange? = HidTouchDescriptor(descriptor).compile().range

    /**
     * 把 16 位无符号报文按描述符的负数逻辑范围还原为有符号值。
     *
     * HID 报文本身不带符号；Logical Minimum < 0 时，0xFFFF 应解释为 -1，而不是 65535。
     * @param contacts 待还原触点。
     * @param range 描述符逻辑范围。
     * @return 已还原的触点。
     */
    fun signedContacts(
        contacts: List<Contact>,
        range: CoordinateRange,
    ): List<Contact> {
        if (range.minX >= 0 && range.minY >= 0) return contacts
        return contacts.map { contact ->
            contact.copy(
                xPixels = signedAxis(contact.xPixels, range.minX),
                yPixels = signedAxis(contact.yPixels, range.minY),
            )
        }
    }

    /** 还原旧16位字段；@param value 原值；@param minimum 逻辑下界；@return 有符号坐标。 */
    private fun signedAxis(
        value: Int,
        minimum: Int,
    ): Int = if (minimum < 0 && value > 0x7FFF) value - 0x10000 else value

    /**
     * 解析触摸报文。
     * @param report 无可用描述符时的旧式输入报告。
     * @param format 已知固定格式；null 时仅供无描述符回退。
     * @return 解码触点或不识别。
     */
    fun parse(
        report: ByteArray,
        format: Format? = null,
    ): List<Contact>? {
        val resolved =
            format ?: when {
                report.size == 5 -> Format.SINGLE_ABSOLUTE
                report.size >= SLOTS * BYTES_PER_FINGER -> Format.MULTI_SLOT
                else -> return null
            }
        return when (resolved) {
            Format.SINGLE_ABSOLUTE -> parseSingleTouch(report)
            Format.MULTI_SLOT -> parseMultiSlot(report)
            else -> error("Unknown legacy touch format")
        }
    }

    /** 兼容旧调用点；@param uuid 旧设备 UUID；@param report 输入报告；@return 触点或不识别。 */
    fun parseByUuid(
        uuid: String?,
        report: ByteArray,
    ): List<Contact>? =
        when (uuid) {
            TOUCH_UUID_HEX -> parseMultiSlot(report)
            // 单指设备（各车机 uuid 不同）：用报文长度自证
            else -> parse(report, format = null)
        }

    /** 解析旧两槽格式；@param report 输入报告；@return 全部固定槽位，长度不足时为空。 */
    fun parseMultiSlot(report: ByteArray): List<Contact> {
        if (report.size < SLOTS * BYTES_PER_FINGER) return emptyList()
        return (0 until SLOTS).mapNotNull { slot ->
            val offset = slot * BYTES_PER_FINGER
            Contact(
                slot = slot,
                down = report[offset + 1].toInt() and 0xFF == 1,
                xPixels = readU16Le(report, offset + 2),
                yPixels = readU16Le(report, offset + 4),
            )
        }
    }

    /** 解析旧五字节单指格式；@param report 输入报告；@return 单触点，长度不足时为空。 */
    fun parseSingleTouch(report: ByteArray): List<Contact> {
        if (report.size < 5) return emptyList()
        return listOf(
            Contact(
                slot = 0,
                down = report[0].toInt() and 0x01 != 0,
                xPixels = readU16Le(report, 1),
                yPixels = readU16Le(report, 3),
            ),
        )
    }

    /** 读取旧格式坐标；@param source 输入字节；@param offset 字节偏移；@return 小端无符号16位值。 */
    private fun readU16Le(
        source: ByteArray,
        offset: Int,
    ): Int = (source[offset].toInt() and 0xFF) or ((source[offset + 1].toInt() and 0xFF) shl 8)
}
