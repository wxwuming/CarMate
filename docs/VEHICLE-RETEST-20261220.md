# 2026-12-20 14 点实车复测：蓝牙时序、信号缓存与退出静音

## 证据范围

来源为用户提供的 `carmate-log-20261220-141200-0d24ebee-all.txt`，原始报告不入库。
导出环境为 Xiaomi 24122RKC7C、Android 17/API 37、CarWith 4.0.23-20261016、
小米 CarLife 8.8.5、CarMate 1.0.0 standard/release，内容源为 dashboard。
HyperOS 完整版本、具体车型和整车固件未提供。协议自报 Mercedes-Benz / MB_D-M2-5，
AirPlay 自报 MB_D-M2-6 / 5.0.0 / 320.17.8；不将这些字段补全为具体车型。
报告包含多个历史进程，导出时 APK 哈希不代表全部历史段落运行同一构建。

| 用户问题 | 日志与代码证据 | 根因与边界 |
| --- | --- | --- |
| 先连普通蓝牙，再启动 CarMate 无法进入 CarPlay | 14:02:45 本机开始公告后，目标仍连接 HFP/A2DP；出站 51 ms READ_FAILED，无入站 | 本机能力发布晚于系统蓝牙连接；普通蓝牙在线与失败同时出现，尚不能证明 HFP 是全部失败的唯一原因 |
| 重开蓝牙后只有通话，App 连接无效 | 14:05:40 关闭蓝牙使监听结束，14:05:42 本机公告恢复；期间多次 ACL 拉起仅保留现有客户端 | 公告恢复不代表远端重新发现；需同步撤销旧 SDP/退避结论并唤醒客户端，不能无限重新配对 |
| 重新配对前必须先打开软件连接 | 现有 BOND_STATE_CHANGED 只更新配对历史并立即返回，自动会话仅由 ACL_CONNECTED 发起 | G0：配对时未提前发布手机能力，错过远端服务发现时序；系统强行停止后的广播限制仍由 Android 决定 |
| 左上角仍为两格 | 14:00:34 systemLevel=2 displayedLevel=2，sampleAgeMs=1040376；14:02:08 增至1134554 | 图标输入就是两格，且来自同一份陈旧缓存；不能把它改画为四格，需要新鲜度与可核验的系统显示来源 |
| 连接后手机无声，直接退出仍无声 | 14:02:08.642 将媒体音量82设为0；14:02:23.619系统退出记录为 USER_REQUESTED / SwipeUpClean，无正常恢复 | G0：恢复只依赖被清理进程中的 AudioSender.stop；已有持久值未在新进程启动恢复 |

另一个独立的连接边界：14:08:33 入站 RFCOMM 已接受并使用 RESPONDER，直到14:09:21用户取消
仍无入向链路记录。14:09:32下一轮同为 RESPONDER，却正常完成协商。配对历史不能证明每轮远端
都会主动发送协商。只允许针对本条 RFCOMM 完全静默的有界探测；已经收到任意字节的协商不得重置。

13:54:14、14:07:36、14:09:39还存在应用专属 Wi-Fi 丢失。它们发生在已完成蓝牙阶段之后，
与“只有通话、没有 RFCOMM”不共享直接故障点。保留既有显式一次网络重试边界，不能把这些失败
全部归为配对损坏，也不改认证、配对校验或加密。

## 历史检索与分类

已检索兼容策略、HyperOS 公告恢复记录、`DASHBOARD-RECONNECT-20261220.md`、设备记录，
以及 `Iap2PairingsTest`、`InboundWaitPolicyTest`、公告恢复、链路和音频回归。
GitHub 两仓库全部状态 Issues REST 查询均返回未认证额度限制403；网页检索查到
[上游 Issue #51](https://github.com/wangxso/mcarplay/issues/51)，该问题停在CarWith首帧，
与本次RFCOMM之前或静默协商的失败边界不同，不复用其原因。未声称完成全量历史Issues检查。

配对启动、适配器恢复和音量资源生命周期属于G0公共缺陷；完全静默后的协商探测属于G2，
仅依据本轮输入事实。信号来源和新鲜度处理属于G0，不使用车型或厂商身份选择算法。
普通蓝牙配置文件仍由已有显式设置/本地适配对照控制，不因一次失败默认断开所有设备。

## 复测矩阵

保留配对分别测试：App正常退出后点火、先连接通话再手动连接、关开手机蓝牙、重新配对。
记录各次本地公告、入站RFCOMM、协商、Wi-Fi、首帧与实际音画触控，不把传输计数当作验收。
另对照同一卡槽手机状态栏与车屏；分别用App断开、划卡清理、重新打开验证媒体音量恢复，
期间手动调过的音量不应被旧会话覆盖。尚无修复后的实车结论。

## 按用户补充要求简化状态区

用户在实施期间明确要求不显示电话信号、仅显示时间。因此最终实现删除整个信号/网络/电池
状态面板及无调用方的采集、图标、诊断与对应测试，保留原有TextClock自动更新时间。
同时删除仅为dashboard信号申请电话状态权限的流程及文案；通话联动仍使用自己的既有权限边界。
本轮中途加入的陈旧信号与SystemUI读取实现已一并撤销，不进入最终产品行为。

## 实现与独立复核

- G0蓝牙时序：BOND_BONDING/BONDED经过已有目标、自动连接、冷却、熔断与请求代次门控提前准备；
  STATE_ON和明确手动重试由连接线程撤销SDP负缓存、退避及配置文件试验次数。重复ACL不清空退避。
- G2静默实验：设置中的“蓝牙静默协商探测”默认关。仅明确开启的蓝牙响应方且1.5秒没有任何原始
  入向字节时，发送一次既有marker+SYN，立即关闭自动重发。正常主动端、半个marker、已完成或已关闭
  链路不探测。没有实车验证前不扩大默认行为，不改变认证/加密或删除配对。
- G0音量：应用在静音前同步保存原值，shell主媒体采集独占独立音量租约；正常关闭、PCM结束、调用者
  Binder死亡和服务升级自清均释放。应用启动补偿旧版本记录。恢复失败保留记录，用户改成非零时保留其
  新选择。启动与停止共用状态发布锁，远端打开不持锁，迟到描述符和回调异常统一回滚；已有音频启动单飞
  闸门继续阻止跨发送器的旧打开覆盖新采集。原值0合法。普通MediaProjection路径若随进程退出，补偿需等
  下次进程启动；两个进程一起被清理时也不能依赖任何退出回调。Binder存活语义参考
  [Android官方接口](https://developer.android.com/reference/android/os/IBinder.DeathRecipient)。
- 用户追加地图双指问题。G0根因是`EventCommandRouter`只选择slot0、`DashboardProjection`及AIDL仅提供
  单指事件。现保留HID整帧映射，dashboard用稳定ID和统一downTime生成合法多指动作；CarLife默认单指
  路径仍优先slot0。手势固定首指的显示屏/区域和服务，页面变化异步取消，不让UI回调等待同步注入锁。
  只上报单触点的硬件不模拟第二触点。事件顺序遵循
  [Android多点触控文档](https://developer.android.com/develop/ui/views/touch-and-input/gestures/multi)。

独立Reviewer审查了无品牌门控与过度泛化风险，要求静默实验默认关闭、按原始字节而非合法帧判定；
音量审查发现启动/停止交错并在修复后复核关闭。多指审查要求取消最近实际注入的触点集合，尤其是
POINTER_UP成功但后续UP失败的情况，已补修正及回归。以上为源码复核，不替代系统和实车验收。

代码按阶段中文提交。为遵守AGENTS的一次Gradle验证限制，阶段提交跳过重复钩子检查，统一在最终
一次命令中格式化、编译、运行受影响回归及lint；失败只重试相应任务。

## 自动验证结果

- `spotlessApply`通过；standard与remote Kotlin编译通过。未执行assemble/bundle APK任务，未打包或安装。
- 首轮受影响标准回归执行667项，665项通过；两项新增蓝牙实验回归揭示角色切换不完整，以及测试对普通
  发起方缺少最终ACK的错误假设。已将实验切换为明确的单次蓝牙发起状态并限制最终ACK于该实验，修正
  普通主动链路测试。随后只重跑失败/受影响的蓝牙、transport、链路引擎与SYN真值表回放62项，全部通过。
  其中12项属于首轮，50项为补充的链路引擎/回放覆盖；按用例去重后标准回归共717项通过，0个未解决失败。
- remote只运行受共享链路API影响的`WiredIap2SessionTest`，1项通过；不把其他remote测试算作已执行。
- 新增多指状态、MotionEvent、地图固定目标/页面取消、路由完整帧、音量租约和启动取消回归均在首轮通过。
- lint主代码、单测与Android测试分析完成；修正两处已命名“0音量UI标志”引发的WrongConstant检查后，
  只重跑主代码分析和报告。最终XML为0 Error/Fatal、266 Warning、2 Information；未修改lint baseline。
  局部抑制只针对系统支持的0标志值，不改音量行为。
- `git diff --check`通过。独立Reviewer已复核音量、蓝牙实验与多指取消修正，无未解决阻塞项。

离线验证最初无法从Gradle依赖缓存重新解析Android15的Robolectric jar；本地
`app/build/robolectric-runtime`已有对应Android15及Android5运行时文件，因此最终复用这些文件，
以`-x :app:prepareRobolectricRuntime`运行测试，不下载、不更换运行时。另修正一处超长代码行和
测试类注解常量作用域错误；未跳过失败断言。最终定向重试命令为：

```powershell
.\gradlew.bat --offline --no-configuration-cache spotlessApply `
  :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.bt.BluetoothRecoveryTest' `
  --tests 'com.wxwuming.carmate.transport.*' `
  --tests 'com.wxwuming.carmate.iap2.Iap2LinkEngineTest' `
  --tests 'com.wxwuming.carmate.replay.Iap2SynTruthTableReplayTest' `
  :app:testRemoteDebugUnitTest --tests 'com.wxwuming.carmate.usb.WiredIap2SessionTest' `
  :app:lintAnalyzeStandardDebug :app:lintReportStandardDebug `
  -x :app:prepareRobolectricRuntime `
  -x :app:lintAnalyzeStandardDebugUnitTest -x :app:lintAnalyzeStandardDebugAndroidTest --console=plain
```

未再次执行已通过的音频、地图、输入和架构回归。首轮覆盖`bt.*`、`transport.*`、`input.*`、`audio.*`、
`shizuku.*`、`ui.car.*`、`architecture.*`以及`EventCommandRouterTest`、`AttemptEventWiringTest`。
以上全部是本地自动检查；回连稳定性、真实双指捏合与划卡清理后的实际声音仍待实车复测。
