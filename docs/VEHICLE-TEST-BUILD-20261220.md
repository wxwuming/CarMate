# 2026-12-20 实车测试包构建记录

用户明确要求生成APK并按固定步骤继续实车测试，允许补充必要诊断。本记录仅确认本地构建与自动检查，
不宣称回连、双指或声音恢复已经实车通过。

## 包与验证

| 项目 | 结果 |
| --- | --- |
| 变体 | standard/release |
| 包名 | com.wxwuming.carmate |
| 版本 | 1.0.0.1220 |
| versionCode | 100001220 |
| 构建号 | carmate.buildNumber=1220；基础版本未改，未创建发行标签 |
| APK大小 | 11,423,558字节 |
| APK SHA-256 | EED53B4E968B129A23409DA401433A15FCEF4ABE3FC6A51F731427F67510DFB8 |
| 签名证书SHA-256 | 9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15 |
| 签名核验 | apksigner verify通过，证书与旧standard release及14:12报告一致 |
| 包内容核验 | aapt确认包名、版本和minSdk31/targetSdk34；release未声明debuggable |
| standard范围 | 三个DEX中未发现bridge或usb/root专用类描述符 |

## 新增观测

- `BT-C: OPTIONS`：本次客户端启动/手动刷新时记录目标是否明确、通话媒体释放与静默探测的实际开关，
  不新增地址或设备名称。
- `DASHBOARD: TOUCH`：记录已解析触点峰值、路由后的触点数、系统调用接受和取消结果。稳定MOVE不逐帧写日志，
  不记录新坐标或地图身份。系统接受不等于地图已经缩放。
- `shizuku.mainAudio`：用户导出时从已绑定独立服务只读取得最近八条事件，包括音量前后值、首先观察到的
  结束原因与恢复确认。它不开始采集或改音量。独立进程若也消失，内存历史缺失必须保留为未知。
- 新增固定字段均由数值、布尔及校验过的常量组成；脱敏回归继续删除附带的设备名称和地址，不放宽脱敏规则。

## 自动检查

- 首轮受影响标准回归执行299项，298项通过。一处新测试以字符串`y=`判断是否含坐标，误匹配`display=`；
  修正为精确字段边界匹配后，仅重跑该测试类3项，全部通过。按用例去重，本轮299项回归全部通过。
- 覆盖独立音量诊断、音量租约和取消、地图多指与诊断、报告脱敏、蓝牙客户端服务及架构护栏。
- `spotlessApply`通过，standard debug/release及remote Kotlin编译通过；remote只做共享AIDL编译核对，
  本轮未宣称额外运行remote测试。
- `lintStandardRelease`通过：0 Error/Fatal、266 Warning、2 Information；未修改lint baseline。
- `assembleStandardRelease`通过，启用`carmate.requireReleaseSigning=true`，不使用debug签名兜底。
- `git diff --check`通过；APK、签名材料和测试现场日志均不提交Git。

第一次命令在PowerShell中未引用带点的`-P`参数，尚未执行任务就被解释为错误任务名；加完整引号后重试。
上述唯一测试断言修正后的重试只运行失败类及尚未完成的release检查/打包，不重复已通过的整组测试。
沿用本机已准备好的Robolectric运行时，因此离线验证排除运行时重新准备任务。

初始验证命令：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1220' spotlessApply `
  :app:compileRemoteDebugKotlin :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.shizuku.*' `
  --tests 'com.wxwuming.carmate.audio.MediaVolumeLeaseTest' `
  --tests 'com.wxwuming.carmate.audio.AudioSenderLifecycleTest' `
  --tests 'com.wxwuming.carmate.ui.car.projection.*' `
  --tests 'com.wxwuming.carmate.diagnostics.SupportReportTest' `
  --tests 'com.wxwuming.carmate.diagnostics.DiagnosticRedactorTest' `
  --tests 'com.wxwuming.carmate.architecture.*' `
  --tests 'com.wxwuming.carmate.bt.Iap2BluetoothClientServicesTest' `
  :app:lintStandardRelease :app:assembleStandardRelease `
  -x :app:prepareRobolectricRuntime --console=plain
```

最终重试命令：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1220' spotlessApply `
  :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.ui.car.projection.diagnostics.DashboardTouchReporterTest' `
  :app:lintStandardRelease :app:assembleStandardRelease `
  -x :app:prepareRobolectricRuntime --console=plain
```

## 交付与复测

本地交付目录为被Git忽略的`dist/vehicle-test-20261220-1220/`，包含APK、完整流程、结果模板、
构建信息和SHA-256文件。详细步骤见[实车复测流程](VEHICLE-TEST-PROCEDURE-20261220.md)。
安装覆盖旧包，保留配对和设置；实验开关逐项对照，失败先导出脱敏的最近两段历史，再做恢复操作。
安装包身份以本记录的版本及APK哈希为准；用户尚未提供这一构建的实车结果。
