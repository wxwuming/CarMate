# 1224反馈修正包：1.0.0.1225

构建日期2026-12-21。用户请求重新构建APK，代码基线为`c268f062ae228df9a8d5f68d5993c357bec95f2a`，
构建前工作树干净。本包包含[1224反馈跟进](VEHICLE-FEEDBACK-20261221-1224.md)的最终修改。

## 安装产物

- 路径：`dist/vehicle-test-20261221-1225/CarMate-1.0.0.1225-standard-release.apk`。
- 包名`com.wxwuming.carmate`，standard/release，非debuggable。
- versionName`1.0.0.1225`，versionCode`100001225`；minSdk31、targetSdk34、compileSdk35。
- 大小`11443222`字节。
- APK SHA-256：`F3422026F6700D57105D47C32BE189EC0A099FFA1546769193D53B9CB27A3D05`。
- 证书SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`，与1224一致。
- `apksigner verify --verbose --print-certs`通过，v2签名、单一签名者；`aapt dump badging`核对包名、版本和SDK。
- 已复制到独立版本目录并重新核对散列，同目录含`SHA256SUMS.txt`；APK和校验文件保留在忽略的`dist/`。

构建号递增以允许覆盖1224，基础版本仍为1.0.0。使用原正式签名，可沿用应用数据和已有选择。

## 本包行为

保留暂停/持续发送/释放三选一及已有偏好，所选方式对所有有效主屏交接、车型预设及CarWith/自绘来源生效。
选择释放时，只释放屏幕流，保留音频、控制与画面源，明确归还并确认手机持屏后重建。
补齐视频EOF、归还与资源应答交错，以及源结束时的清理；不绕过主屏归还约束。

地图触控增加无载荷结构诊断，包括声明Report ID首次出现、累计次数、报告长度和触点峰值。
这不是地图双指已实车修复的结论。后续连接方面修正失效后继续SETUP、旧reader误拦新socket和错误归因，
不声称修复物理Wi-Fi掉线或新增车型支持。

## 构建与验证

本轮仅运行一次签名构建：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1225' `
  :app:assembleStandardRelease
```

BUILD SUCCESSFUL，耗时1分9秒，52项任务（25执行、1缓存、26最新）。release编译、打包、正式签名及构建依赖的
lintVital通过。仅有既有Java/Android弃用警告，未改代码或lint baseline。

本次复用同一代码基线刚完成的验证：完整standard2545项发现的4项已修正，8个受影响类65项定向复验全通过；
与此前通过结果合并无剩余失败。remote bridge/usb 114项通过，Spotless通过，完整debug lint为0错误、267警告、2信息。
本轮未重复单测或完整lint，也未把lintVital写成完整release lint。

覆盖安装后沿用原有借屏选择，建立新连接后生效。APK尚未安装到设备，也没有创建标签、上传或发布；
构建与签名校验不能替代实车验收。
