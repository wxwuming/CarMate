/** 扫描既有触控固定布局及无载荷结构摘要，不提供通用HID位布局解码。 */
package com.wxwuming.carmate.input.descriptor

import com.wxwuming.carmate.input.TouchReports.CoordinateRange
import com.wxwuming.carmate.input.TouchReports.Format
import com.wxwuming.carmate.input.types.TouchDescriptorSummary

/** HID长项前缀，无单位，用于跳过厂商扩展。 */
private const val LONG_ITEM_PREFIX = 0xFE

/** 长项前缀、长度和标签头总长度，单位字节。 */
private const val LONG_HEADER_BYTES = 3

/** HID短项长度/类型域掩码，无单位。 */
private const val SHORT_FIELD_MASK = 0x03

/** 短项类型域相对前缀的偏移，单位bit。 */
private const val TYPE_SHIFT = 2

/** 短项标签域相对前缀的偏移，单位bit。 */
private const val TAG_SHIFT = 4

/** 短项标签域掩码，无单位。 */
private const val TAG_MASK = 0x0F

/** 字节的无符号掩码，无单位。 */
private const val BYTE_MASK = 0xFF

/** 字节位宽，单位bit，用于小端读取。 */
private const val BYTE_BITS = 8

/** Usage页/编号的低字掩码，无单位。 */
private const val WORD_MASK = 0xFFFF

/** 扩展Usage页的偏移和绝对坐标报告宽度，单位bit。 */
private const val WORD_BITS = 16

/** 主项类型编码，无单位。 */
private const val MAIN_ITEM = 0

/** 全局项类型编码，无单位。 */
private const val GLOBAL_ITEM = 1

/** 局部项类型编码，无单位。 */
private const val LOCAL_ITEM = 2

/** Input主项标签，无单位。 */
private const val INPUT_TAG = 0x8

/** Output主项标签，无单位。 */
private const val OUTPUT_TAG = 0x9

/** Feature主项标签，无单位。 */
private const val FEATURE_TAG = 0xB

/** Collection主项标签，无单位。 */
private const val COLLECTION_TAG = 0xA

/** End Collection主项标签，无单位。 */
private const val END_COLLECTION_TAG = 0xC

/** Push全局项标签，无单位。 */
private const val PUSH_TAG = 0xA

/** Pop全局项标签，无单位。 */
private const val POP_TAG = 0xB

/** Usage Page全局项及Usage局部项标签，无单位，按项类型分别解释。 */
private const val USAGE_TAG = 0x0

/** Logical/Usage Minimum标签，无单位，按项类型分别解释。 */
private const val MINIMUM_TAG = 0x1

/** Logical/Usage Maximum标签，无单位，按项类型分别解释。 */
private const val MAXIMUM_TAG = 0x2

/** Report Size全局项标签，无单位。 */
private const val REPORT_SIZE_TAG = 0x7

/** Report ID全局项标签，无单位。 */
private const val REPORT_ID_TAG = 0x8

/** Digitizer用法页，无单位。 */
private const val DIGITIZER_PAGE = 0x0D

/** Finger集合的Usage编号，无单位。 */
private const val FINGER_USAGE = 0x22

/** Generic Desktop用法页，无单位。 */
private const val DESKTOP_PAGE = 0x01

/** 横向坐标的Usage编号，无单位。 */
private const val X_USAGE = 0x30

/** 纵向坐标的Usage编号，无单位。 */
private const val Y_USAGE = 0x31

/** Input的Constant属性位，无单位。 */
private const val CONSTANT_FLAG = 0x01

/** Input的Variable属性位，无单位。 */
private const val VARIABLE_FLAG = 0x02

/** Input的Relative属性位，无单位。 */
private const val RELATIVE_FLAG = 0x04

/** 固定格式描述符扫描器。@constructor 绑定待扫描描述符。@param descriptor 原始HID描述符，仅在内存中读取。 */
internal class FixedTouchDescriptorScanner(
    /** 本次扫描的内存描述符，不进入日志。 */
    private val descriptor: ByteArray,
) {
    /** 单个HID用法。@constructor 保存用法。@param page 用法页。@param id 用法编号。 */
    private data class Usage(
        /** 用法页编号，无单位。 */
        val page: Int,
        /** 页内用法编号，无单位。 */
        val id: Int,
    )

    /** 用法范围。@constructor 保存闭区间。@param page 用法页。@param min 最小编号。@param max 最大编号。 */
    private data class UsageRange(
        /** 用法页编号，无单位。 */
        val page: Int,
        /** 最小用法编号，无单位。 */
        val min: Int,
        /** 最大用法编号，无单位。 */
        val max: Int,
    )

    /**
     * Push/Pop可恢复的全局输入状态。
     * @constructor 保存全局项快照。
     * @param usagePage 当前用法页。
     * @param logicalMinRaw 最小值原始整数。
     * @param logicalMinBytes 最小值占用字节数。
     * @param logicalMaxRaw 最大值原始整数。
     * @param logicalMaxBytes 最大值占用字节数。
     * @param reportSize 输入字段位宽。
     */
    private data class GlobalState(
        /** 当前用法页，无单位。 */
        val usagePage: Int,
        /** 最小值的原始整数。 */
        val logicalMinRaw: Int,
        /** 最小值宽度，单位字节。 */
        val logicalMinBytes: Int,
        /** 最大值的原始整数。 */
        val logicalMaxRaw: Int,
        /** 最大值宽度，单位字节。 */
        val logicalMaxBytes: Int,
        /** 输入字段宽度，单位bit。 */
        val reportSize: Int,
    )

    /** 当前全局用法页。 */
    private var usagePage = 0

    /** 当前Report Size，单位bit。 */
    private var reportSize = 0

    /** 当前逻辑最小值的原始整数。 */
    private var logicalMinRaw = 0

    /** 最小值原始宽度，单位字节。 */
    private var logicalMinBytes = 0

    /** 当前逻辑最大值的原始整数。 */
    private var logicalMaxRaw = 0

    /** 最大值原始宽度，单位字节。 */
    private var logicalMaxBytes = 0

    /** 下一主项的局部用法。 */
    private val usages = ArrayList<Usage>()

    /** 下一主项的局部用法范围。 */
    private val usageRanges = ArrayList<UsageRange>()

    /** 当前局部Usage Minimum。 */
    private var usageMinimum: Usage? = null

    /** 当前局部Usage Maximum。 */
    private var usageMaximum: Usage? = null

    /** 当前集合是否位于Digitizer内的栈。 */
    private val collections = java.util.ArrayDeque<Boolean>()

    /** Push保存的全局状态栈。 */
    private val globalStack = java.util.ArrayDeque<GlobalState>()

    /** 已扫描的Finger集合数量，无单位。 */
    private var fingerCollections = 0

    /** 是否存在16位绝对坐标输入。 */
    private var has16BitAbsoluteXy = false

    /** 首个横向坐标闭区间。 */
    private var xRange: Pair<Int, Int>? = null

    /** 首个纵向坐标闭区间。 */
    private var yRange: Pair<Int, Int>? = null

    /** 描述符显式声明的Report ID；无编号时保持空集合。 */
    private val reportIds = linkedSetOf<Int>()

    /** 执行一次现有固定格式扫描；无入参，返回结构摘要，不输出原始载荷。 */
    fun scan(): TouchDescriptorSummary {
        var index = 0
        while (index < descriptor.size) {
            val prefix = descriptor[index].toInt() and BYTE_MASK
            if (prefix == LONG_ITEM_PREFIX) {
                // Long Item: 0xFE, dataSize, longItemTag, data...
                if (index + LONG_HEADER_BYTES > descriptor.size) break
                val longSize = descriptor[index + 1].toInt() and BYTE_MASK
                val next = index + LONG_HEADER_BYTES + longSize
                if (next > descriptor.size) break
                index = next
                continue
            }
            val size = prefix and SHORT_FIELD_MASK
            val type = (prefix shr TYPE_SHIFT) and SHORT_FIELD_MASK
            val tag = (prefix shr TAG_SHIFT) and TAG_MASK
            val dataBytes =
                when (size) {
                    0 -> 0
                    Byte.SIZE_BYTES -> Byte.SIZE_BYTES
                    Short.SIZE_BYTES -> Short.SIZE_BYTES
                    else -> Int.SIZE_BYTES
                }
            if (index + 1 + dataBytes > descriptor.size) break
            val value = readValue(index + 1, dataBytes)
            index += 1 + dataBytes
            when (type) {
                MAIN_ITEM ->
                    when (tag) {
                        INPUT_TAG -> {
                            commitUsageRange()
                            input(value)
                            clearLocal()
                        }
                        OUTPUT_TAG, FEATURE_TAG -> clearLocal()
                        COLLECTION_TAG -> {
                            commitUsageRange()
                            collection()
                            clearLocal()
                        }
                        END_COLLECTION_TAG -> {
                            if (collections.isNotEmpty()) collections.removeLast()
                            clearLocal()
                        }
                        else -> clearLocal()
                    }
                GLOBAL_ITEM ->
                    when (tag) {
                        PUSH_TAG -> globalStack.addLast(snapshotGlobals())
                        POP_TAG -> if (globalStack.isNotEmpty()) restoreGlobals(globalStack.removeLast())
                        USAGE_TAG -> usagePage = value and WORD_MASK
                        MINIMUM_TAG -> {
                            logicalMinRaw = value
                            logicalMinBytes = dataBytes
                        }
                        MAXIMUM_TAG -> {
                            logicalMaxRaw = value
                            logicalMaxBytes = dataBytes
                        }
                        REPORT_SIZE_TAG -> reportSize = value
                        REPORT_ID_TAG -> reportIds += value
                    }
                LOCAL_ITEM ->
                    when (tag) {
                        USAGE_TAG -> addUsage(value, dataBytes)
                        MINIMUM_TAG -> usageMinimum = usageOf(value, dataBytes)
                        MAXIMUM_TAG -> usageMaximum = usageOf(value, dataBytes)
                    }
            }
        }
        val format =
            if (has16BitAbsoluteXy) {
                if (fingerCollections <= 1) Format.SingleAbsolute else Format.MultiSlot
            } else {
                null
            }
        val x = xRange
        val y = yRange
        val range =
            if (format != null && x != null && y != null) {
                CoordinateRange(x.first, x.second, y.first, y.second).takeIf { it.isValid }
            } else {
                null
            }
        return TouchDescriptorSummary(format, range, descriptor.size, fingerCollections, reportIds.toSet())
    }

    /** 保存全局状态；无入参，返回Push快照。 */
    private fun snapshotGlobals(): GlobalState =
        GlobalState(
            usagePage = usagePage,
            logicalMinRaw = logicalMinRaw,
            logicalMinBytes = logicalMinBytes,
            logicalMaxRaw = logicalMaxRaw,
            logicalMaxBytes = logicalMaxBytes,
            reportSize = reportSize,
        )

    /** 恢复全局状态。@param state Pop快照。@return 无返回值。 */
    private fun restoreGlobals(state: GlobalState) {
        usagePage = state.usagePage
        logicalMinRaw = state.logicalMinRaw
        logicalMinBytes = state.logicalMinBytes
        logicalMaxRaw = state.logicalMaxRaw
        logicalMaxBytes = state.logicalMaxBytes
        reportSize = state.reportSize
    }

    /** 进入局部用法指定的集合；无入参、无返回值。 */
    private fun collection() {
        val parentDigitizer = collections.peekLast() ?: false
        val insideDigitizer = parentDigitizer || hasUsagePage(DIGITIZER_PAGE)
        collections.addLast(insideDigitizer)
        if (insideDigitizer && hasUsage(DIGITIZER_PAGE, FINGER_USAGE)) fingerCollections++
    }

    /** 读取当前输入字段范围。@param flags Input属性位。@return 无返回值。 */
    private fun input(flags: Int) {
        if (!(collections.peekLast() ?: false)) return
        val data = (flags and CONSTANT_FLAG) == 0
        val variable = (flags and VARIABLE_FLAG) != 0
        val absolute = (flags and RELATIVE_FLAG) == 0
        if (!data || !variable || !absolute || reportSize != WORD_BITS) return
        val min = signedValue(logicalMinRaw, logicalMinBytes)
        val max = logicalMaxValue(min)
        val hasX = hasUsage(DESKTOP_PAGE, X_USAGE)
        val hasY = hasUsage(DESKTOP_PAGE, Y_USAGE)
        if (hasX || hasY) has16BitAbsoluteXy = true
        if (hasX && xRange == null) xRange = min to max
        if (hasY && yRange == null) yRange = min to max
    }

    /** 还原最大值符号。@param min 已还原最小值。@return 有符号或无符号最大值。 */
    private fun logicalMaxValue(min: Int): Int =
        if (min < 0) {
            signedValue(logicalMaxRaw, logicalMaxBytes)
        } else {
            unsignedValue(logicalMaxRaw, logicalMaxBytes)
        }

    /** 将完整的局部用法区间提交到本主项；无入参、无返回值。 */
    private fun commitUsageRange() {
        val min = usageMinimum ?: return
        val max = usageMaximum ?: return
        val page = if (min.page == max.page) min.page else usagePage
        usageRanges += UsageRange(page, minOf(min.id, max.id), maxOf(min.id, max.id))
    }

    /** 主项结束后清空局部用法；无入参、无返回值。 */
    private fun clearLocal() {
        usages.clear()
        usageRanges.clear()
        usageMinimum = null
        usageMaximum = null
    }

    /** 添加局部用法。@param value 原始整数。@param dataBytes 宽度，单位字节。@return 无返回值。 */
    private fun addUsage(
        value: Int,
        dataBytes: Int,
    ) {
        usages += usageOf(value, dataBytes)
    }

    /** 展开用法页。@param value 原始整数。@param dataBytes 宽度，单位字节。@return 页和编号。 */
    private fun usageOf(
        value: Int,
        dataBytes: Int,
    ): Usage {
        val extendedPage = if (dataBytes >= Int.SIZE_BYTES) (value ushr WORD_BITS) and WORD_MASK else 0
        val page = if (extendedPage != 0) extendedPage else usagePage
        return Usage(page, value and WORD_MASK)
    }

    /** 匹配局部用法。@param page 用法页。@param id 编号。@return 是否显式或按范围匹配。 */
    private fun hasUsage(
        page: Int,
        id: Int,
    ): Boolean =
        usages.any { it.page == page && it.id == id } ||
            usageRanges.any { it.page == page && id in it.min..it.max }

    /** 检查局部用法页。@param page 用法页。@return 是否存在该页。 */
    private fun hasUsagePage(page: Int): Boolean = usages.any { it.page == page } || usageRanges.any { it.page == page }

    /** 读取小端短项。@param offset 起始字节。@param dataBytes 宽度，单位字节。@return 原始整数。 */
    private fun readValue(
        offset: Int,
        dataBytes: Int,
    ): Int {
        var value = 0
        for (index in 0 until dataBytes) {
            value = value or ((descriptor[offset + index].toInt() and BYTE_MASK) shl (BYTE_BITS * index))
        }
        return value
    }

    /** 扩展有符号值。@param value 原始整数。@param dataBytes 宽度，单位字节。@return 符号扩展值。 */
    private fun signedValue(
        value: Int,
        dataBytes: Int,
    ): Int =
        when (dataBytes) {
            Byte.SIZE_BYTES -> value.toByte().toInt()
            Short.SIZE_BYTES -> value.toShort().toInt()
            Int.SIZE_BYTES -> value
            else -> 0
        }

    /** 展开无符号值。@param value 原始整数。@param dataBytes 宽度，单位字节。@return 掩码后的值。 */
    private fun unsignedValue(
        value: Int,
        dataBytes: Int,
    ): Int =
        when (dataBytes) {
            Byte.SIZE_BYTES -> value and BYTE_MASK
            Short.SIZE_BYTES -> value and WORD_MASK
            else -> value
        }
}
