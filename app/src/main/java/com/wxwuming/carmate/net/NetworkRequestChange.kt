/** 保存网络请求原子换代前后的归属，用于在锁外注销并准确记录真实退役。 */
package com.wxwuming.carmate.net

/**
 * 一次请求替换的不可变结果，不调用日志或系统服务。
 * @constructor 保存退役请求及换代前后快照。
 * @param previousRequest 退役回调；null表示此前没有实际请求，不应记录release。
 * @param previousStamp 退役请求原代次。
 * @param currentStamp 替换后的代次。
 */
internal class NetworkRequestChange<R : Any>(
    /** 确切旧回调，供锁外注销；不再读取当前请求。 */
    val previousRequest: R?,
    /** 旧请求最后的纯内存快照。 */
    val previousStamp: NetworkBindingStamp,
    /** 新请求或空槽的纯内存快照。 */
    val currentStamp: NetworkBindingStamp,
)
