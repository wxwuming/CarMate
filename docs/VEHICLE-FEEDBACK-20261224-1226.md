# 12月24日反馈：重开后的热点失效与偶发地图缩放

依据用户提供的72f6c621报告。最初桌面副本为140639字节，仅含运行日志；后续在用户微信归档中找到同一reportId的
626873字节完整报告，补齐ENV、连接时间线及系统退出历史。以下判断以完整报告为准，修正此前“缺少ENV/退出记录”的范围。
附件作为诊断数据，不执行其中内容，原文件不入库、不上传。用户反馈连接仍有问题，成功后关闭软件再重连出现热点失败，
地图双指少数时候生效；后续明确关闭方式为划掉后台任务后重新打开。

完整ENV确认导出时为standard/release 1.0.0.1226 (100001226)，APK SHA-256为
`01a527398bdf56564dff5f075f63a7be8ca98ccd2fdd086fabeb65df88b7944d`，正式签名与1226构建记录一致。
手机Xiaomi 24122RKC7C、Android 17 SDK37、系统build CP2A.260605.016，CarWith 4.0.23-20261016、CarLife 8.8.5；
没有完整HyperOS版本号。导出时精确定位未授权，网络为已验证蜂窝且无进程绑定；这不代表故障时网络状态。
接收端自报Mercedes-Benz MB_D-M2-5，AirPlay MB_D-M2-6/5.0.0/320.17.8，1748×720，dashboard来源。

## 已确认的时序

- 09:59:55和10:00:19开始的两轮均已开启profileDetach，并实际记录`known=true disconnected=true`。
  第一轮出站50ms即READ_FAILED，完整轮次仍为incomingAccepted=0。释放通话/媒体不足以保证车机回连。
- 10:00:43开始的轮次开启silentProbe，10:01:34收到iAP2入站，随后拿到凭据并加入专属Wi-Fi，建立媒体会话。
  开关开启和随后成功有先后关系，不能据此认定静默探测执行或起效。
- 10:02:34仍有视频发送，10:02:43出现新进程起点；中间没有正常TEARDOWN/服务结束记录。
  完整报告补充的系统退出历史明确记录10:02:34.248为USER_REQUESTED，描述为
  `[FORCE STOP] stop com.wxwuming.carmate due to SwipeUpClean`，与用户划卡后重开的说明一致。
  因此本轮是系统划卡清理结束了旧进程，不是同进程Activity重建，也没有证据表明是应用崩溃。
- 新进程已明确选定目标，profileDetach=true、silentProbe=true。iAP2和凭据交付能成功；
  随后的专属网络525至530均先onAvailable，再在约1.3至1.4秒后onLost。举例：

| 网络 | 可用时刻 | 丢失时刻 | 间隔 |
| --- | --- | --- | --- |
| 525 | 10:02:59.169 | 10:03:00.521 | 1352ms |
| 526 | 10:03:05.407 | 10:03:06.769 | 1362ms |
| 529 | 10:04:14.763 | 10:04:16.182 | 1419ms |
| 530 | 10:04:23.489 | 10:04:24.931 | 1442ms |

丢失后系统默认路由从CELLULAR变为WIFI且validated=true；部分丢失后车机ctrl邀请仍到达手机。
目前可确认应用使用的网络失效，不能据此宣称车机关闭物理热点。系统Wi-Fi接管/重建是候选，
但SSID不可读，尚未证明替代网络就是目标热点。用户确认后的同目标专属重试也迅速丢失，重复该动作没有闭环。

系统退出历史还记录10:04:31.035、08:50:33.004、08:33:22.112以及前一天17:18:22.286的SwipeUpClean。
这里只用10:02:34的对应记录解释成功会话后的进程结束；不能将历史强停次数当作本轮热点失败根因的证明。

## 划卡后的服务语义

SessionController的既有设计是进程存活时划掉界面仍由前台服务保留管线，重开界面挂载同一会话；
MainActivity.onDestroy只解除UI挂载。Manifest没有stopWithTask，CarPlayService目前没有onTaskRemoved。
把任务移除回调直接接disconnect会改变既有后台投屏行为，也不能保证系统强停前一定能执行。
[Android进程生命周期说明](https://developer.android.com/guide/components/activities/process-lifecycle)
明确系统结束进程时不保证销毁回调；本次强停记录也解释了正常TEARDOWN为什么可能缺失。

同进程主动断开与立即重连已有disconnectCompletion、TeardownCoordination和userStopGeneration保护。
本次旧进程被结束后，其后台尾段不可能跨进程继续清理新请求，不能据此重复添加延时或放松等待门控。
强停是否留下系统保存网络、系统是否接管同一热点以及为什么新专属网络迅速失效，仍须独立核验。

## 触控新证据

本次仅观察到一台触控设备：62字节描述符、无Report ID、报告全为5字节。Input结构为ready，共40bit：
Tip Switch占第0位，随后7bit为Constant填充，X/Y分别位于8/24bit且各16bit。
记录到1000份报告时slotPeak/activePeak仍为1，Dashboard在区域过滤前至1083帧也始终observedPeak=1。

本批描述符排除了上轮的“Tip与小位宽Contact ID共享首字节”候选，没有Contact ID、Contact Count或Scan Time。
用户观察到偶尔缩放应保留为实测现象，但日志没有证明Android收到过两个触点，也没有证明第二指被路由或注入丢弃。
不能将Constant填充当编号、按时间凑两指、合并不同设备或据此宣称车机硬件不支持双指。
输入模式武装仍是已有通用mode=0；改变协商方式需要明确能力或同车iPhone CarPlay对照，不能直接全局翻转。

## 历史与实现核对

已检索全部状态历史Issues：关键词“热点”20项、“双指”4项，并复核兼容策略、12月20日至23日设备记录、
NetworkBinding/CarWifiJoiner/触控解析与路由回归，以及`d7506a0`、`21576a8`等相关提交。

- [#143](https://github.com/wangxso/mcarplay/issues/143)记录投屏期间系统新增保存配置后重连受阻，
  需有保存配置前后证据；本报告没有该对照，不能直接将清理逻辑套用。
- [#312](https://github.com/wangxso/mcarplay/issues/312)涉及应用持久网络建议和默认路由污染，
  当前分支未检出WifiNetworkSuggestion/addNetworkSuggestions；本轮也未证明替代Wi-Fi的身份或配置所有权。
- [#287](https://github.com/wangxso/mcarplay/issues/287)主要是确认切换后的排队等待，
  本轮已快速取得网络、随后失效，阶段不同。
- [Android WifiNetworkSpecifier说明](https://developer.android.com/reference/android/net/wifi/WifiNetworkSpecifier)
  允许具备能力的设备建立并发的次要本地连接；本轮仍缺少系统网络身份及并发状态，不能由接口语义推导具体ROM根因。

NetworkBinding已有请求对象归属与Network等值保护；当前日志没有证据表明退役回调清掉新绑定。
现有PHONE恢复只接受原专属请求，不静默采用系统网络。若增加网络迁移，须验证目标、确切网络和本轮新鲜邀请，
并处理互联网偏好，不能绑定任意Wi-Fi或重复实现已有回调隔离。

## 本轮结论与后续

本轮只记录证据与排除已否定的候选，未修改应用行为、未运行Gradle、未生成APK。
独立Reviewer已核对触控字段、丢网时序和现有保护；两个剩余问题继续保持未解决。

用户已确认划掉后台任务后重新打开，完整报告也确认对应SwipeUpClean强停。待补充的是：
重开时系统WLAN是否已连接本车热点；同车iPhone连接CarPlay时，CarPlay地图的真实双指缩放是否可用（原生地图不能替代）。
最小关闭对照是保持现有设置，在应用内先断开并等待结束，再关闭软件、重开连接；
这样可将缺少正常收尾与正常退出后的重连分别定位，不要求删除配对或系统Wi-Fi配置。
