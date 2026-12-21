# 1220基线恢复包：1.0.0.1224

构建日期2026-12-21。依据[用户指定的恢复范围](RESTORE-1220-20261221.md)，
连接与输入以`f2064fe`为基线，仅保留现有图标和左上角状态区。
用户另问的[双指原因及独立修复路径](MAP-PINCH-BASELINE-20261221.md)没有作为触控补丁混入本包。

## 安装产物

- 路径：`dist/vehicle-test-20261221-1224/CarMate-1.0.0.1224-standard-release.apk`
- 包名`com.wxwuming.carmate`，`standard/release`。
- versionName`1.0.0.1224`，versionCode`100001224`；minSdk31、targetSdk34、compileSdk35。
- 大小`11444938`字节。
- APK SHA-256：`B2CBDCC219C31617D3434AE4A4EDFFE1E5BA05127CD4410C56C856D84C376EC8`。
- 证书SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`，与1220及较新测试包一致。
- `aapt dump badging`核对包名/版本/SDK；`apksigner verify --verbose --print-certs`通过，v2签名、单一签名者。

递增构建号用于覆盖较新测试包，不表示新增连接算法。没有创建发行标签或自动上传产物。

## 单次统一检查

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1224' `
  spotlessApply :app:testStandardDebugUnitTest :app:lintStandardRelease `
  :app:assembleStandardRelease -x :app:prepareRobolectricRuntime
```

完整standard套件333个类、2532项，0失败、0错误、0跳过；耗时3分29秒，未重跑。
Spotless Apply、standard debug/release Kotlin及测试源码编译、release lint和签名构建通过。
lint为0 Error/Fatal、267 Warning、2 Information，未改baseline。
复用已准备的Robolectric运行时，只排除下载准备任务，没有排除原生View测试。
本次未改remote源码或其引用的共享接口，不重复remote编译/测试。

## 范围与包内容核验

- 格式化后再次审核相对`f2064fe`的全部app差异：27个路径，均为状态区/图标/对应测试及模块说明，
  无额外程序路径、无未跟踪app源码、无已撤模块残留。连接/引擎实现与基线相同。
- 现有图标XML/SVG的Git内容不变，PNG逐字节不变。没有重新设计或优化图标。
- APK的DEX确认不包含后续ProfileHandoffGuard、HidTouchDecoder、NetworkLossEffects、NetworkRequestChange、
  WifiRequestSource等已撤类，状态区/Dock/面板类仍在；完整测试结果也不含已撤测试类。
- 原生View回归测量日夜、双卡/未知、矮屏与大字号，实际绘图确认时间/信号/电量可见。
  预览8:00、5G/4G、76%来自测试夹具，不是用户手机实测数值。
- 独立Reviewer核对恢复范围、状态区依赖、权限接线和图标一致性后通过。

阶段提交：`21576a8`恢复连接/输入，`a59bf12`固定保留范围与说明。
构建、源审计及签名核验不能证明用户车上的连接或双指已经通过；下一轮按目录内简短步骤实测。
