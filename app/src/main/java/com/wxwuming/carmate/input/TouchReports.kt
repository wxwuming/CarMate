/** 按既有单指/双槽固定布局解析触点，并复用描述符扫描结果提供无载荷结构诊断。 */
package com.wxwuming.carmate.input

import com.wxwuming.carmate.input.descriptor.FixedTouchDescriptorScanner
import com.wxwuming.carmate.input.types.TouchDescriptorSummary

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
    /** 旧测试台触控设备编号，仅供无描述符的兼容入口识别。 */
    const val TOUCH_UUID_HEX = "2a2a2a2a"

    /** 旧测试台旋钮设备编号，供导航输入选择。 */
    const val KNOB_UUID_HEX = "2a2a2a2b"

    /** 固定多槽格式的触点槽数量，无单位。 */
    private const val SLOTS = 2

    /** 多槽格式每个触点记录的长度，单位字节。 */
    private const val BYTES_PER_FINGER = 6

    /** 固定单指报告长度，单位字节。 */
    private const val SINGLE_REPORT_BYTES = 5

    /** 多槽记录中按下状态的偏移，单位字节。 */
    private const val MULTI_DOWN_OFFSET = 1

    /** 多槽记录中X坐标的偏移，单位字节。 */
    private const val MULTI_X_OFFSET = 2

    /** 多槽记录中Y坐标的偏移，单位字节。 */
    private const val MULTI_Y_OFFSET = 4

    /** 单指记录中X坐标的偏移，单位字节。 */
    private const val SINGLE_X_OFFSET = 1

    /** 单指记录中Y坐标的偏移，单位字节。 */
    private const val SINGLE_Y_OFFSET = 3

    /** 固定报告中表示按下的值或Tip Switch位，无单位。 */
    private const val TOUCH_DOWN = 1

    /** 读取无符号字节的掩码，无单位。 */
    private const val BYTE_MASK = 0xFF

    /** 小端坐标高字节的移位位数，单位bit。 */
    private const val BYTE_BITS = 8

    /** 有符号16位坐标的最大正数，无单位。 */
    private const val SIGNED_WORD_MAX = 0x7FFF

    /** 16位坐标补码的模数，无单位。 */
    private const val WORD_MODULUS = 0x10000

    /**
     * 固定槽触点记录。
     * @constructor 保存一条既有解码结果。
     * @param slot 稳定槽编号，无单位。
     * @param xPixels 横向坐标，单位逻辑像素。
     * @param yPixels 纵向坐标，单位逻辑像素。
     * @param down 是否仍按下。
     */
    data class Contact(
        /** 本帧触点的固定槽编号。 */
        val slot: Int,
        /** 横向坐标，单位逻辑像素。 */
        val xPixels: Int,
        /** 纵向坐标，单位逻辑像素。 */
        val yPixels: Int,
        /** 本触点当前是否按下。 */
        val down: Boolean,
    )

    /** 触摸报文的固定格式，无完整位布局语义。@constructor 定义互斥固定值，无入参。 */
    sealed class Format private constructor() {
        /** 两条六字节记录组成的固定双槽格式。 */
        data object MultiSlot : Format()

        /** 无Report ID的五字节固定单指格式。 */
        data object SingleAbsolute : Format()
    }

    /**
     * 描述符声明的 HID 逻辑坐标范围（两端都含）。
     *
     * CarPlay 车机的触摸数字化仪不一定按 `/info displays[0]` 上报：例如车机对外声明
     * 1280×720 视频表面，触摸屏却按物理面板 1920×720 报绝对坐标。映射 CarWith 触摸时
     * 必须用这份范围，不能拿视频表面尺寸当分母。
     * @constructor 保存逻辑坐标的闭区间。
     * @param minX 横向最小逻辑像素。
     * @param maxX 横向最大逻辑像素。
     * @param minY 纵向最小逻辑像素。
     * @param maxY 纵向最大逻辑像素。
     */
    data class CoordinateRange(
        /** 横向最小逻辑像素。 */
        val minX: Int,
        /** 横向最大逻辑像素。 */
        val maxX: Int,
        /** 纵向最小逻辑像素。 */
        val minY: Int,
        /** 纵向最大逻辑像素。 */
        val maxY: Int,
    ) {
        /** 两个轴是否都有正向跨度。 */
        val isValid: Boolean get() = maxX > minX && maxY > minY

        /** 描述逻辑坐标范围；无入参，返回用于已有映射日志的文本。 */
        fun describe(): String = "$minX..$maxX × $minY..$maxY"
    }

    /**
     * 按描述符判定触摸格式；非 Digitizer 页（触摸设备）返回 null。
     *
     * 识别依据：Digitizer 页（0x0D）出现且含 X/Y 的 16bit 输入 → 触摸设备；
     * 单指 Collection（描述符里只有一个 0x22=Contact Identifier 的 Application）
     * 且报文为 5 字节布局 → SINGLE_ABSOLUTE。
     * @param descriptor 原始HID描述符。
     * @return 推断的固定格式，未知时为空。
     */
    fun formatFromDescriptor(descriptor: ByteArray): Format? = inspectDescriptor(descriptor).format

    /**
     * 读取描述符中 X/Y 的逻辑最小/最大值。仅对确认是 Digitizer 的描述符返回。
     *
     * HID 全局项会一直生效到下一个同名项，因此按三个环节取值：记录当前 Logical Minimum/Maximum；
     * 收集本主项前的 Usage；遇到 Input 时若 Usage 含 Generic Desktop X(0x30)/Y(0x31)，保存其范围。
     * 多指描述符的多个 Finger Collection 通常声明相同范围，取第一条即可。
     * @param descriptor 原始HID描述符。
     * @return 有效逻辑范围，未知时为空。
     */
    fun coordinateRange(descriptor: ByteArray): CoordinateRange? = inspectDescriptor(descriptor).range

    /**
     * 把 16 位无符号报文按描述符的负数逻辑范围还原为有符号值。
     *
     * HID 报文本身不带符号；Logical Minimum < 0 时，0xFFFF 应解释为 -1，而不是 65535。
     * @param contacts 已解码的完整触点列表。
     * @param range 描述符确认的逻辑范围。
     * @return 按有符号范围还原后的触点，不修改原列表。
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

    /** 扫描固定格式及结构元数据。@param descriptor HID描述符。@return 不含载荷的结构摘要。 */
    internal fun inspectDescriptor(descriptor: ByteArray): TouchDescriptorSummary = FixedTouchDescriptorScanner(descriptor).scan()

    /** 还原单轴补码。@param value 无符号坐标。@param minimum 逻辑最小值。@return 还原后的坐标。 */
    private fun signedAxis(
        value: Int,
        minimum: Int,
    ): Int = if (minimum < 0 && value > SIGNED_WORD_MAX) value - WORD_MODULUS else value

    /**
     * 解析触摸报文。
     * @param report 完整HID报告载荷。
     * @param format 描述符判定的格式；null 时按报文长度回退（5B=单指，≥12B=多槽）
     * @return 全部槽记录；格式未知时为空引用，长度不足时为空列表。
     */
    fun parse(
        report: ByteArray,
        format: Format? = null,
    ): List<Contact>? {
        val resolved =
            format ?: when {
                report.size == SINGLE_REPORT_BYTES -> Format.SingleAbsolute
                report.size >= SLOTS * BYTES_PER_FINGER -> Format.MultiSlot
                else -> return null
            }
        return when (resolved) {
            Format.SingleAbsolute -> parseSingleTouch(report)
            Format.MultiSlot -> parseMultiSlot(report)
        }
    }

    /** 兼容无描述符入口。@param uuid 旧设备编号。@param report HID载荷。@return 既有固定格式解析结果。 */
    fun parseByUuid(
        uuid: String?,
        report: ByteArray,
    ): List<Contact>? =
        when (uuid) {
            TOUCH_UUID_HEX -> parseMultiSlot(report)
            // 单指设备（各车机 uuid 不同）：用报文长度自证
            else -> parse(report, format = null)
        }

    /** 解析固定双槽报告。@param report 完整HID载荷。@return 两槽记录，长度不足时为空列表。 */
    fun parseMultiSlot(report: ByteArray): List<Contact> {
        if (report.size < SLOTS * BYTES_PER_FINGER) return emptyList()
        return (0 until SLOTS).mapNotNull { slot ->
            val offset = slot * BYTES_PER_FINGER
            Contact(
                slot = slot,
                down = report[offset + MULTI_DOWN_OFFSET].toInt() and BYTE_MASK == TOUCH_DOWN,
                xPixels = readU16Le(report, offset + MULTI_X_OFFSET),
                yPixels = readU16Le(report, offset + MULTI_Y_OFFSET),
            )
        }
    }

    /** 解析固定单指报告。@param report 完整HID载荷。@return 单槽记录，长度不足时为空列表。 */
    fun parseSingleTouch(report: ByteArray): List<Contact> {
        if (report.size < SINGLE_REPORT_BYTES) return emptyList()
        return listOf(
            Contact(
                slot = 0,
                down = report[0].toInt() and TOUCH_DOWN != 0,
                xPixels = readU16Le(report, SINGLE_X_OFFSET),
                yPixels = readU16Le(report, SINGLE_Y_OFFSET),
            ),
        )
    }

    /** 读取小端坐标。@param source HID载荷。@param offset 起始字节偏移。@return 无符号16位值。 */
    private fun readU16Le(
        source: ByteArray,
        offset: Int,
    ): Int = (source[offset].toInt() and BYTE_MASK) or ((source[offset + 1].toInt() and BYTE_MASK) shl BYTE_BITS)
}
