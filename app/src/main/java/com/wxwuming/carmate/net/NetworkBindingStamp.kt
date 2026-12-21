/** 请求与绑定的本进程代次快照，用于隔离迟到断网通知和关联诊断。 */
package com.wxwuming.carmate.net

/**
 * 一次网络状态的非身份快照。
 * @constructor 保存请求和绑定代次，不保存热点名、地址或凭据。
 * @param requestId 当前请求代次。
 * @param bindingId 当前或最近一次有效绑定代次。
 * @param bound 快照时是否仍有绑定。
 */
internal data class NetworkBindingStamp(
    /** 本连接器内单调递增的请求序号。 */
    val requestId: Long,
    /** 同请求换网或失而复得也会递增的绑定序号。 */
    val bindingId: Long,
    /** 是否仍持有网络，不等同于网络具有互联网。 */
    val bound: Boolean,
)
