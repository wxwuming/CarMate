/** HID 描述符编译器使用的协议常量；数值来自 USB HID 1.11 与 Usage Tables。 */
package com.wxwuming.carmate.input.hid

/** 仅表达 HID 协议字段，不携带车机品牌或固件例外。 */
internal object HidTouchUsage {
    /** 一个 HID 短项的数据长度掩码。 */
    const val SIZE_MASK = 3

    /** 短项类型位的右移量。 */
    const val TYPE_SHIFT = 2

    /** 短项标签位的右移量。 */
    const val TAG_SHIFT = 4

    /** 短项标签掩码。 */
    const val TAG_MASK = 15

    /** 长项前缀。 */
    const val LONG_ITEM = 0xFE

    /** 长项头长度，单位字节。 */
    const val LONG_HEADER = 3

    /** HID 页与 Usage 的低位掩码。 */
    const val USAGE_MASK = 0xFFFF

    /** 扩展 Usage 中页号偏移，单位 bit。 */
    const val PAGE_SHIFT = 16

    /** 主项类型。 */
    const val MAIN = 0

    /** 全局项类型。 */
    const val GLOBAL = 1

    /** 局部项类型。 */
    const val LOCAL = 2

    /** Input 主项标签。 */
    const val INPUT = 8

    /** Collection 主项标签。 */
    const val COLLECTION = 10

    /** End Collection 主项标签。 */
    const val END_COLLECTION = 12

    /** 全局 Usage Page 标签。 */
    const val PAGE = 0

    /** 全局 Logical Minimum 标签。 */
    const val MINIMUM = 1

    /** 全局 Logical Maximum 标签。 */
    const val MAXIMUM = 2

    /** 全局 Report Size 标签。 */
    const val REPORT_SIZE = 7

    /** 全局 Report ID 标签。 */
    const val REPORT_ID = 8

    /** 全局 Report Count 标签。 */
    const val REPORT_COUNT = 9

    /** 全局 Push 标签。 */
    const val PUSH = 10

    /** 全局 Pop 标签。 */
    const val POP = 11

    /** 局部 Usage 标签。 */
    const val USAGE = 0

    /** 局部 Usage Minimum 标签。 */
    const val USAGE_MIN = 1

    /** 局部 Usage Maximum 标签。 */
    const val USAGE_MAX = 2

    /** 通用桌面 Usage 页。 */
    const val DESKTOP = 1

    /** 数字化仪 Usage 页。 */
    const val DIGITIZER = 13

    /** Finger Collection Usage。 */
    const val FINGER = 0x22

    /** Tip Switch Usage。 */
    const val TIP = 0x42

    /** 旧触摸描述符用作按下标志的 Touch Usage。 */
    const val TOUCH = 0x33

    /** Contact Identifier Usage。 */
    const val CONTACT_ID = 0x51

    /** 旧触摸描述符的 Transducer Index。 */
    const val TRANSDUCER = 0x38

    /** Contact Count Usage。 */
    const val CONTACT_COUNT = 0x54

    /** Scan Time Usage。 */
    const val SCAN_TIME = 0x56

    /** 水平绝对坐标 Usage。 */
    const val X = 0x30

    /** 垂直绝对坐标 Usage。 */
    const val Y = 0x31

    /** Constant 输入标志。 */
    const val CONSTANT = 1

    /** Variable 输入标志。 */
    const val VARIABLE = 2

    /** Relative 输入标志。 */
    const val RELATIVE = 4

    /** 描述符允许的输入报告大小上限，单位 bit，限制恶意分配。 */
    const val MAX_REPORT_BITS = 65536

    /** 单条 Input 的 Report Count 上限，单位字段。 */
    const val MAX_FIELDS = 256
}
