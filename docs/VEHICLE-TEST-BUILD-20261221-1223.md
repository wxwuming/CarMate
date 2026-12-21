# 1.0.0.1223连接复测签名包

构建日期：2026-12-21。实车输入、已确认G0缺陷和未知首因见
[12月21日连接跟进](CONNECTION-REGRESSION-20261221.md)。本次不修改图标。
本文件记录本地构建和自动验证，不声明这台车的连接已恢复。

## 安装产物

- 文件：`dist/vehicle-test-20261221-1223/CarMate-1.0.0.1223-standard-release.apk`
- variant：`standard/release`；包名：`com.wxwuming.carmate`
- versionName：`1.0.0.1223`；versionCode：`100001223`
- 字节数：`11462818`；minSdk31、targetSdk34、compileSdk35。
- APK SHA-256：`F7E2AF233B4FFE69290A7A40B0FE90BB544A3E615B3B59BE85DF6B9553C8247B`
- 证书 SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`
- `apksigner verify --verbose --print-certs`通过，v2签名、一个签名者；证书与日志中的1221一致。
  `aapt dump badging`核对包名、版本和SDK。复制至dist后再次核对SHA-256并验证签名通过。
  同时检查APK的DEX中包含新增失效处理、请求换代模型和统一回调入口，确认不是仅更新版本号的旧包。

本地已有1222图标构建，未覆盖该产物；新的连接修复使用1223，避免相同版本号对应不同APK。
目录同时含`连接复测步骤.md`、`分析与修复说明.md`、`SHA256SUMS.txt`及`verification-summary.json`。
APK与生成物留在忽略的dist/build目录，不提交Git、不自动发布或上传。

## 单次统一验证

使用JDK21和local.properties内SDK，离线复用已有Robolectric运行时，只排除准备下载任务。
已完成计划代码和测试后执行一次Gradle，无重跑、无失败修补；没有同时执行Spotless Apply和Check。

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1223' `
  spotlessApply :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.net.*' `
  --tests 'com.wxwuming.carmate.session.*' `
  --tests 'com.wxwuming.carmate.architecture.*' `
  --tests 'com.wxwuming.carmate.diagnostics.*' `
  :app:lintStandardRelease :app:assembleStandardRelease `
  -x :app:prepareRobolectricRuntime
```

构建成功，耗时2分50秒。standard debug/release Kotlin及测试源码编译通过。
定向回归88个测试类、669项，0失败、0错误、0跳过：

| 包 | 项数 |
| --- | ---: |
| net | 154 |
| session | 207 |
| architecture | 186 |
| diagnostics | 122 |

包括NetworkBinding11项、NetworkLossDelivery8项、WifiRequestDiagnostics2项、
SessionUiPortSourceContract27项、SessionUiPortInventory4项与DiagnosticRedactor20项。
新回归覆盖提交/换代并发、精确旧资源关闭、同句柄恢复、取消、重复/迟到通知、
内部退役时后继换代、空槽不虚记release及原有私有binding字段仍脱敏。

release lint：0 Error/Fatal、267 Warning、2 Information；未修改lint baseline。
本轮未改remote源或其引用的共享接口，因此按范围未运行remote编译/测试；未重复完整standard套件。
源代码阶段提交`d7506a0`，证据文档阶段`534cab8`；统一格式化随最终验证提交归档。

## 验证边界

独立兼容Reviewer已核查实际实现、锁序、跨身份与正常负例，并复核内部请求退役日志修正后通过。
未知、奔驰和大众测试只证明同一公共算法不依赖品牌，不构成车型支持证据。
未安装到用户手机或连接真实车机；414/415快速失效的系统原因和后续入站静默仍需新日志确认。
先按目录中的简短步骤验证前台连接，再按实际失败阶段选择一项对照；连接恢复后继续原有功能复测。
