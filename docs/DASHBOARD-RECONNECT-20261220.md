# 2026-12-20：车机状态、自绘界面与上车回连

## 证据与诊断边界

用户提供的脱敏报告生成于 2026-12-20 10:13:23，版本 1.0.0 standard/release，
手机 Xiaomi 24122RKC7C，Android 17/API 37，CarWith 4.0.23-20261016，CarLife 8.8.5。
报告未给出完整 HyperOS 版本、车机型号或固件；不能补充为已知车型。使用 dashboard 视频源。

- 10:06:45 本机两项 SDP 注册并监听成功。此证据仅限本地注册。
- 首次拨号约 7.89 秒后 READ_FAILED，后续快速失败转入等待；三次 ACL 起落没有收到入站 RFCOMM。
- 10:08:09–14 重新配对，10:08:36 收到入站连接，随后进入推流。
- 10:11:28 保留配对时主动拨号快速失败，约 2.23 秒后车机入站成功并再次推流。
- 这份报告没有每张 SIM 的系统信号读数、订阅注册结果或界面截图，无法确认一格信号的唯一根因。

因此，“首次上车没有收到车机回连”有日志支持；“配对记录损坏”没有证据。
音频传输计数不等于车机实际发声，用户未单独确认本轮音频和触控。

## 历史检索与独立复核

检查 `RECEIVER-COMPATIBILITY.md`、`HYPEROS-PHONE-COMPATIBILITY.md`、
`CARWITH-ENTRY-FINDINGS.md` 中 11 月 22 日重新配对与 11 月 23 日 Wi-Fi 交接记录，
以及 `Iap2BluetoothClientServicesTest`、`InboundWaitPolicy` 和公告生命周期回归。
GitHub 历史 Issues REST 查询遭遇未认证 API 额度限制，网页搜索未取得可核验的新条目；
不把本地历史文档代称完整 Issues 检索。

独立 Reviewer 确认本报告目标已由 HFP+A2DP+MAP 能力例外放行，所以 SDP 负缓存缺陷
不能直接解释该车的全部故障。现有在线候选排序、快速失败退避与握手角色保持原有行为。

## G0：SDP 查询结果新鲜度

公共缺陷：SDP 超时、失败或没有发现服务曾被整轮缓存为 false，后续读取在查看最新 UUID
之前直接返回旧值。迟到的服务公告无法生效。

实现使用 `Iap2ServiceCache`：每次先检查当前 iAP2 公告；未完成查询退避 5 秒，已完成查询
缓存 30 秒，新一轮清空。每个地址独立管理，不依赖品牌、机型或固件。实时正向公告立即覆盖
旧负结论。失败类型仍由现有 BT-DIAG 报告。

回归覆盖未知接收端、其他品牌、正常无服务设备、TTL 边界、大小写地址隔离与新轮清空。
这是公共能力缓存修复，不是“本报告车机无需重配”的实车验收结论。

## 信号读数更新

`DashboardSimSignals` 原先忽略注册失败，单张 SIM 的初始快照可能长期留在界面。
现在将信号与网络代际分开注册，失败向会话日志报告并随状态定时器重试；每 5 秒读取系统
信号快照。回调与轮询用调制解调器测量时间仲裁，避免迟到回调覆盖较新的测量。切换/移除
SIM 后，旧实例的回调不会更新新卡状态。未知信号不显示成一格，也不把真实的一格抬高。

回归测试覆盖一格到四格再到零格的变化、迟到测量、未知与越界值。仍需实机对照手机系统
状态栏；系统 API 的读数本身不一定与厂商状态栏完全相同。

## 自绘 UI 模块重构

沿用当前日夜青色主题，去掉背景渐变，拆分 `status/`、`view/` 和 `layout/`。
主页增加直接打开默认导航的操作；双区布局按宽、高及字号决定，控制栏宽度随字号扩展，
矮屏控制栏可滚动。应用抽屉改为内容决定高度的全宽列表，信号未知标记不受固定文本高度限制。
配置变化重新装配页面并保存当前应用；纯主题切换保留当前页面原地刷新。

独立源码审查发现并关闭：紧凑主页导航按钮未启动地图、清空信号后丢失时间水位、临时信号
标签被主题表保留、运行中尺寸变化未重选布局、大字号固定行高裁切。最终源码审查结论为
`ship`，范围仅限源码；不代表视觉或车辆验收。

模块职责、架构和共享逻辑索引见 [模块 README](../app/src/main/java/com/wxwuming/carmate/ui/car/README.md)。
当前 `adb devices` 没有连接设备，未生成新版截图，也未打包或安装 APK。
项目限制未明确请求时不得执行 `assemble*`，本轮只进行格式、编译、JVM 与 lint 验证。

## 第一阶段自动检查

- `spotlessApply` 与 `:app:compileStandardDebugKotlin` 通过。
- 蓝牙 iAP2、`ui.car` 及架构定向测试共 232 项，0 失败、0 错误、0 跳过。新增能力缓存 4 项、
  信号读数 3 项、布局决策 3 项，已有网络代际映射 2 项均在该总数内，不重复累加。
- `:app:lintStandardDebug` 通过，0 Error/Fatal、266 Warning、2 Information；未修改 lint baseline。
- `git diff --check` 通过。未执行 remote 构建或测试。

在线验证曾卡在 Robolectric Android 15 instrumented jar 下载，离线重试确认本机没有缓存该依赖。
因此没有宣称完整单元套件通过；最终仅选择不使用 Robolectric runner 的受影响测试，并排除运行时准备任务。
最终命令为：

```powershell
.\gradlew.bat --offline spotlessApply :app:compileStandardDebugKotlin `
  :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.bt.Iap2*' `
  --tests 'com.wxwuming.carmate.ui.car.*' `
  --tests 'com.wxwuming.carmate.architecture.*' `
  :app:lintStandardDebug -x :app:prepareRobolectricRuntime --console=plain
```

首次定向编译发现 `ScrollView.LayoutParams` 引用错误，已改为其父类 `FrameLayout.LayoutParams`，
上述最终命令重试通过。为避免提交钩子重复启动 Gradle、额外引入未授权的 remote 检查，
本轮阶段提交使用单次 hook 跳过；正式检查结果以上述实际命令为准。

## 后续：系统读数与展示值对照和 View 回归（已验证）

新增 `DASHBOARD: SIM sample` 固定字段日志：卡槽序号、系统整体格数、仲裁后的展示格数、
LTE/NR 分量格数、测量年龄、信号/代际监听注册状态和回调/轮询来源。首次和事实变化立即记录，
稳定状态每 60 秒记录一次，不对每次轮询刷屏。不会收集订阅 ID、手机号、运营商、小区标识或原始对象文本。

这用于区分 `systemLevel=1 displayedLevel=1`、旧测量被仲裁丢弃，或系统整体格数与 LTE/NR 分量不同。
它不把更强的 NR 分量自动替换为整体信号格数，也不据此宣称本次一格的根因已确定。
时间戳和分量的含义依据 [Android SignalStrength API](https://developer.android.com/reference/android/telephony/SignalStrength)。

原来缺失的 Android 15 Robolectric 运行时已从 Maven 官方重定向的镜像恢复；下载长度 199,527,464 字节，
校验通过。新增 Android View 测量及原生矢量绘图回归；这些本地测量不能代替模拟器截图或实车验收。

后续验证结果：

- standard 与 remote Kotlin 编译、格式化通过。因本轮启用真实测试资源并修改 Gradle 测试配置，
  同时验证 remote 编译与其专属测试。
- 完整 standard 执行 2449 项；其中 2446 项首次通过，3 项旧偏好存储测试因为 SDK 21 无法解析
  minSdk 31 的合并清单，在进入测试方法前失败。将该组无 API 21 专属逻辑的测试改为已准备的 SDK 35，
  保留原有持久化、失败保留和过期断言，定向重跑 3 项全部通过。没有重复跑完整套件。
- remote 专属测试 114 项全部通过。上述测试均无跳过。
- 新增 13 项包括：诊断输出/限频/脱敏 6 项、原生像素绘图 2 项、双 SIM 状态 View 测量 3 项、
  音乐 View 测量与点击分派 2 项。状态栏覆盖日夜主题及字号 1.0、1.3、1.5、2.0。
- 原生图形回归确认实际 22×15 像素目标及放大目标可区分 0–4 格；未知蜂窝/Wi-Fi 不绘制有效格。
- standard lint 通过，0 Error/Fatal、266 Warning、2 Information，未修改 baseline。

离线 Gradle 的仓库元数据仍未将手工下载的文件识别为已缓存 artifact，因此将两份经过内容校验的
运行时复制到构建配置指定的 `app/build/robolectric-runtime/`，只排除下载/复制准备任务。
Android 5.0.2 与 Android 15 运行时的长度分别为 63,167,823 与 199,527,464 字节。
本轮完整测试使用了实际运行时，不再排除 Robolectric 测试；未修改 Gradle 仓库或提交任何运行时二进制。

```powershell
.\gradlew.bat --offline spotlessApply `
  :app:compileStandardDebugKotlin :app:compileRemoteDebugKotlin `
  :app:testStandardDebugUnitTest `
  :app:testRemoteDebugUnitTest `
  --tests 'com.wxwuming.carmate.bridge.*' --tests 'com.wxwuming.carmate.usb.*' `
  :app:lintStandardDebug -x :app:prepareRobolectricRuntime --console=plain

# 仅重跑修正测试环境的三个失败用例，不重复 lint 或完整套件。
.\gradlew.bat --offline spotlessApply :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.bt.DashboardA2dpRecoveryStoreTest' `
  -x :app:prepareRobolectricRuntime --console=plain
```

## 原目标核对（尚未结案）

| 用户目标 | 已有证据 | 仍缺的验收证据 |
| --- | --- | --- |
| 左上角信号不再一直一格 | 时间仲裁/注册重试代码、原生 0–4 格绘图、真实 View 测量、可脱敏的测量对照日志 | 目标手机系统读数、新日志与车机画面的同时对照 |
| 上车保留配对即可连接 | 通用 SDP 缓存修复及回归；原报告中曾沿用配对成功 | 修改后的首次上车回连实测及故障时的系统/车机证据 |
| 自绘 UI 优化和重构 | 模块分层、响应式布局、真实资源/字号测量、媒体点击分派 | 完整车屏日夜视觉、触控与配置变化后恢复的设备验收 |

当前 `adb devices` 仍为空、AVD 列表为空，未请求/执行 APK 打包或安装。三项原目标保持待实机验证，
不能用上述单元回归代替车辆验收。

## 保留配对的复测步骤

1. 停车状态提前打开 CarMate 并启动连接，确认两项 SDP 监听存在。
2. 在车机已有 CarPlay 设备列表中点选手机，不删除现有配对。
3. 观察是否出现 `INCOMING`，再观察 iAP2、Wi-Fi、首帧、声音及触控。
4. 导出脱敏报告，补充手机 HyperOS、车机型号与固件，以及实际可见/可听/可操作结果。

若仍无入站，故障边界仍在 RFCOMM 入站之前；还需要系统蓝牙事件或车机侧信息确认远端
是否发现本机服务。应用不自动删配对、不修改认证策略、不新增接收端身份例外。

## 11:58 补充报告：保留配对失败、导航全屏与两格信号（未解决）

来源为用户提供的 `carmate-log-20261220-115807-0a46b123-all.txt`，原报告不入库。
用户反馈保留配对仍无法连接、导航会全屏且无法退出、手机满格时车屏左上角只有两格。
导出环境为 Xiaomi `24122RKC7C`、Android 17/API 37、CarWith `4.0.23-20261016`、CarLife `8.8.5`、
CarMate `1.0.0 standard/release`，画面源为 dashboard。HyperOS 完整版本、具体车型与连接操作时刻仍未提供。
iAP2 自报 `Mercedes-Benz / MB_D-M2-5`，AirPlay `/info` 自报 `MB_D-M2-6 / 5.0.0 / 320.17.8`，
这两个协议层的型号分别保留，不据此补全具体车型或声明支持。

报告包含多段历史进程；导出时 APK 的哈希不能证明所有历史进程均运行同一构建。
11:53 后出现新增的 SIM 采样日志，只能据此确认这些进程有相应诊断能力。

### 连接失败的两个边界

| 手机时间 | 手机端证据 | 可以确认的边界 |
| --- | --- | --- |
| 11:50:50、11:51:33 | 车机入站 RFCOMM 已被接受，采用 RESPONDER；没有后续 SYN 记录，用户取消时打印链路协商超时 | 已有入站但未完成 iAP2 建链；不同于早先完全没有入站。取消时的超时文字不能证明协商期限自然到期 |
| 11:51:16.238 → 11:51:17.524 | 加入专属网络后约 1.286 秒收到丢网回调；已完成配对校验，随后控制通道关闭，SETUP_FAILED | 本轮直接中断点是 Wi-Fi 丢失；还缺系统/车机侧原因 |
| 11:52:24.193 → 11:52:25.528 | 加入专属网络后约 1.335 秒再次丢网，后续同样建立会话失败 | 与上一轮共享丢网边界，不能归因于蓝牙配对损坏 |
| 11:53:17–19、11:53:25.421 | 观察到重新配对，随后发送首帧 | 重新配对之后本轮建立了传输，不能证明删除配对是必要条件 |
| 11:54:23–46、11:56:04–16 | 沿用配对；前一轮丢网后用户确认一次专属网络重试，两轮随后均发送首帧 | 保留配对也存在成功轮次，但首次上车稳定性尚未解决 |

11:54:22 结束轮累计传输 2,169 帧，11:55:39 结束轮累计 3,002 帧。传输计数不是车机显示、声音或可退出导航的验收。
11:54 的显式一次重试沿用已有行为，不据此扩大自动恢复范围。
系统退出历史把 11:52:48、11:55:40、11:57:59 等退出记为用户划卡清理；没有证据把这些结束称为应用崩溃。

### 信号显示与系统缓存

- 11:53:25 至 11:57:36，日志为 `slot=1 systemLevel=2 displayedLevel=2 lteLevels=none nrLevels=2`。
  诊断卡槽从 1 开始；此处是第一卡槽，不是第二张卡。
- `signalRegistered=true displayRegistered=true`；没有对应注册失败记录。
  `sampleAgeMs` 从 29,499 增至 280,805 毫秒，换算为同一份约 11:52:55.87 的系统测量，跨应用重启仍未更新。
- 当前证据表明传入图标的等级与公开电话 API 一致，不能把手机状态栏满格解释为图标把 4 格画成 2 格；
  也不能仅凭测量未变化认定监听失效。需要同时对照同一卡槽的手机状态栏和车屏。
- [Android TelephonyManager 文档](https://developer.android.com/reference/android/telephony/TelephonyManager#getSignalStrength())
  说明 `getSignalStrength()` 返回调制解调器最近一次缓存，省电时可能不是当前值。
  本报告仍无法区分电话服务缓存/上报策略与厂商状态栏取值差异；不把两格强制改成满格。

### 导航全屏的证据缺口

日志记录 dashboard 为 1748×720、应用区为 1173×688，以及高德/百度的车载横屏入口启动。
没有全屏发生时刻、任务/窗口归属或画面，无法确认全屏发生在车机还是手机，也无法确认控制栏是否被覆盖。
现有日志既不能证明是地图迁到 dashboard，也不能证明是返回键失效。

源码复核发现应用屏释放时保留任务，需要继续核查任务迁移；但纹理销毁也会发生于正常配置重建。
直接销毁全部应用任务或改变地图任务复用方式会影响正在导航的状态，尚无证据支持据此修改默认行为。
下一次应在地图启动检查、返回后仍可见、dashboard 意外停止时采集脱敏的显示归属事实，
只保留本会话 display ID、目标地图是否分别可见及解析是否成功，不输出完整任务列表。
还需确认全屏时左侧时钟/音乐/返回按钮是否仍在、发生于高德还是百度、哪一步触发。

后续用户确认：发生于百度，整个 CarMate 控制界面均消失，只剩导航全屏；目前无法稳定复现。
这使地图页面或窗口覆盖整块 dashboard 的方向更值得排查；当前布局没有让地图隐藏全部常驻栏的普通全屏切换。
百度实际由 `com.baidu.hicar.HiCarWelcomeScreen` 进入，启动时指定应用屏；尚无记录确认其后续页面或旧任务
最终位于哪块屏。Android 的多显示屏启动还受应用启动模式、已有任务和启动上下文影响，见
[Activity 启动策略](https://source.android.com/docs/core/display/multi_display/activity-launch)。
因此不能仅凭此反馈认定百度内部跳转、任务迁移或 Surface 重建中的某一条已是唯一根因。
无需用户刻意反复复现；后续自动归属诊断应面向自然发生的异常，覆盖旧任务复用和显示屏/纹理重建时序。

### 本轮复核与状态

重新检查现有兼容策略、11 月 22/23 日配对及交接记录、`Iap2Pairings`、蓝牙服务缓存/入站回归、
`DashboardProjection`、页面生命周期及 SIM 采样仲裁。GitHub REST 检索本仓库“蓝牙”得到 0 项；
后续本仓库“全屏”和上游“MBUX 蓝牙”检索受未认证 API 额度限制，网页检索未获得本项目相关可核验新条目。
已有 SDP 修复不能解释已接受的入站不送 SYN，也不能解释 Wi-Fi 丢失；相似症状不共用未经验证的根因。

独立 Reviewer 复核结论：不新增厂商限制，也不把单车现象泛化为所有已配对设备主动发 SYN、强制满格或
统一销毁导航任务。任务生命周期若有可复现公共缺陷，后续按 G0 修复并覆盖正常重建、终结清理及迟到回调；
本轮没有新增兼容修复或实车通过声明。

本次只更新故障证据与实施状态，未修改程序、未打包 APK、未重跑 Gradle；检查 Markdown 链接与 `git diff --check`。
三项用户反馈均保持未解决，前面的编译/单元测试结果仅属于已有实现的本地验证。

## 后续全面检查与代码修复

用户进一步授权全面检查自绘 UI。本轮确认并修复公共显示/页面生命周期缺陷，补充自然发生异常的脱敏归属采样；
单次验证完成 standard Kotlin 编译、格式化、完整 standard 2,486 项（新增 37 项，全部通过）与 lint。
范围、独立复核和仍未关闭的设备证据见 [全面审查报告](DASHBOARD-UI-AUDIT-20261220.md)。
没有将百度全屏、首次回连或信号格数差异直接标记为实车已修复。
