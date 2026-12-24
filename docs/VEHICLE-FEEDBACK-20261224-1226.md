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

证据记录阶段只更新文档，独立Reviewer已核对触控字段、丢网时序和现有保护。
以下是用户补充系统WLAN已连接车机热点后的G2恢复修改；实车问题仍待复测，地图双指没有新增行为修改。

用户已确认划掉后台任务后重新打开，完整报告也确认对应SwipeUpClean强停。待补充的是：
同车iPhone连接CarPlay时，CarPlay地图的真实双指缩放是否可用（原生地图不能替代）。
最小关闭对照是保持现有设置，在应用内先断开并等待结束，再关闭软件、重开连接；
这样可将缺少正常收尾与正常退出后的重连分别定位，不要求删除配对或系统Wi-Fi配置。

## 系统WLAN已连接后的G2恢复

用户进一步明确失败时系统WLAN已连接车机热点。这补足了人工观察，但不是下一轮任意网络的永久授权。
现有PHONE发现恢复只会重试专属网络，不能复用已经存在的目标连接；新路径以本轮专属请求失效为前提，
允许用户本次确认当前WLAN就是所示车机热点并继续，或重试专属网络。

实现拆入`net/recovery/CarWifiDiscoveryRecovery`，复用原有绑定锁、网络令牌、确认框及精确绑定端口：

- 原专属请求自行恢复优先；原请求不再归本轮、目标/连接器/偏好变化、用户取消时不执行恢复。
- 当前网络必须有确切句柄；可读SSID明确不匹配则不提供采用选项，不可读时仍需要本次明确确认。
- 选择框不缓存授权；本地保留弹窗网络令牌，返回后及绑定前再次检查，换网不把同意套给新网络。
- 合法替换之前检查原请求归属，替换之后核对真实新租约和确切绑定；不假造专属租约，也不删除后继请求。
- 不保存/删除系统网络，不删除配对，不更改互联网偏好；界面说明系统现有Wi-Fi可能仍被其他应用用于上网。
- 恢复后重新发现端点及邀请，再次丢网结束本轮；划卡后台投屏语义、首次蓝牙失败及触控路径保持独立。

该改动属于G2运行行为恢复，不证明系统为何撤销原专属请求，也不宣称已修复所有强停后故障。
实现提交`ea6fe74858aaeeb657bac9f7b20356816ef19e05`。独立Reviewer最终复核通过；
评审发现的“撤回旧请求期间系统换网”缺口已补再次核验、绑定取消检查与真实注销回调负例。
该实现阶段没有生成APK，已交付的1226不含这项后续恢复修改。
后续按用户请求生成正式签名的1.0.0.1227，安装路径、构建与签名核验见
[1227构建记录](VEHICLE-TEST-BUILD-20261224-1227.md)，恢复实车效果仍待复测。

## G2本地验证结果

先在一次Gradle命令中执行Spotless Apply、standard编译、定向单测及最终lint：

```powershell
.\gradlew.bat --offline --no-configuration-cache spotlessApply `
  :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.net.*' `
  --tests 'com.wxwuming.carmate.session.AttemptRunnerTest' `
  --tests 'com.wxwuming.carmate.WifiPromptBrokerTest' `
  --tests 'com.wxwuming.carmate.HandoffWifiGuardTest' `
  --tests 'com.wxwuming.carmate.CtrlInviteEvidenceTest' `
  --tests 'com.wxwuming.carmate.architecture.ArchitectureRulesTest' `
  --tests 'com.wxwuming.carmate.architecture.LogContractTest' `
  --tests 'com.wxwuming.carmate.diagnostics.DiagnosticRedactorTest' `
  :app:lintStandardDebug -x :app:prepareRobolectricRuntime
```

首轮3分21秒，26类217项中216项通过，1项新接线测试断言失败，0错误/跳过。
新增18项恢复组件回归全部通过；接线测试原断言把只读`cmd wifi status`也视为配置写入，
与复用既有SSID查询不符。只将该断言改为精确白名单：允许`cmd wifi status`，其他命令仍全部拒绝，生产行为未改变。
首轮测试失败阻断lint报告生成，因此修正后仅复验失败方法并完成尚未完成的最终lint：

```powershell
.\gradlew.bat --offline --no-configuration-cache spotlessApply `
  :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.net.CarWifiJoinerTest.confirmedDiscoveryBindingUsesFreshLeaseAndUncachedPrompt' `
  :app:lintStandardDebug -x :app:prepareRobolectricRuntime
```

复验BUILD SUCCESSFUL，1分55秒；1项通过，0失败/错误/跳过。与首轮通过结果合并无剩余失败，
未重复执行全部217项。Spotless及standard编译通过，最终lint为0 Error/Fatal、267 Warning、2 Information，baseline未改。
复用已有Robolectric运行包，仅跳过下载准备任务，没有跳过所选测试。
本轮没有改remote专用代码或其引用的共享API，不重复remote或完整standard测试；没有运行assemble/bundle。
新分支仍需实车复测，也未将本地测试写成普通蓝牙首连、地图双指或强停后的全部故障已经解决。

## 5f1f6b87旧报告对照

用户追问旧版本是否出现过同类故障后，重新读取464672字节的完整原报告。
ENV为1.0.0.1220/100001220，APK散列与既有1220构建记录一致；报告保留最近历史，以下限定为其中的运行记录：

- 16:25:54.983出现新进程，16:26:02.299专属网络387就绪。
- 16:26:03.688收到387丢失，间隔1389ms；默认路由变为WIFI validated=true，16:26:04.251仍收到车机ctrl邀请。
- 16:26:06.900用户确认专属重试，16:26:07.642网络388就绪，16:26:07.648重新发现。
- 16:26:16.227开始发送视频首帧。只能据此确认恢复到推流阶段，不将传输计数当作车机画面验收。

旧报告已有同类短时丢网记录，不能把该现象直接说成1225/1226才引入；旧例一次重试后能继续，而新报告多次重试均失效，
恢复能力或复现条件仍有差异。旧报告该段没有人工确认系统WLAN名称，退出历史保留的最近记录也未覆盖16:25的前次退出，
所以不能断言与本次“划卡强停后重开、系统明确连接本车热点”的全部条件或底层根因完全一致。
