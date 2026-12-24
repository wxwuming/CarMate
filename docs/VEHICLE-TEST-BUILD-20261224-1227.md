# 现有车机Wi-Fi恢复复测包：1.0.0.1227

构建日期2026-12-24。用户请求重新生成APK，使用当前已提交代码
`65a84433f02b1c01c94a7d31f992a0596a7860d3`，构建前工作树干净。
网络恢复实现为`ea6fe74`，适用范围及旧报告对照见[12月24日反馈](VEHICLE-FEEDBACK-20261224-1226.md)。

## 安装产物

- 路径：`dist/vehicle-test-20261224-1227/CarMate-1.0.0.1227-standard-release.apk`。
- 包名`com.wxwuming.carmate`，standard/release，非debuggable。
- versionName`1.0.0.1227`，versionCode`100001227`；minSdk31、targetSdk34、compileSdk35。
- 大小`11462030`字节。
- APK SHA-256：`48590DBF7441F6CBB6ABE8FB6009D8BE7E970BB4C76CC5A74738F23CC561C248`。
- 证书SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`，与实际1226安装包一致。
- `apksigner verify --verbose --print-certs`通过，v2签名、单一签名者。
- `aapt dump badging`核对包名、版本与SDK；成品DEX确认存在`CarWifiDiscoveryRecovery`和本次确认诊断。
- `aapt dump resources`确认四个新增选择文案均进入资源表，包含默认中文及英文配置。
- 独立版本目录的复制件与原签名APK散列一致，同目录含`SHA256SUMS.txt`；产物位于忽略的`dist/`。

构建号递增，使用原包名和正式签名，可覆盖1226，保留已有设置和应用数据。

## 本包范围与复测

本包按当前代码构建，加入发现期间专属网络失效后的G2恢复选择。
原请求仍属于本轮、手机流量偏好未变、当前有确切Wi-Fi且无明确热点名冲突时，
可本次确认当前系统WLAN就是车机热点并继续，也可选择重试专属连接。
关闭弹窗不默认采用现有网；换网、换目标或请求退役会使确认失效。恢复后重新发现端点，再次失效结束本轮。

复测若出现「确认当前车机 Wi-Fi」，先核对系统WLAN连接的是所示车机热点，再选「确认是车机热点，继续」。
该选择不修改保存的互联网偏好，系统现有Wi-Fi仍可能被其他应用用于上网。
保留既有借屏三选一及用户选择、后台投屏语义；普通蓝牙首次拒连和地图双指仍未声明修复。

## 构建与验证

本轮只执行一次签名构建：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1227' `
  :app:assembleStandardRelease
```

BUILD SUCCESSFUL，耗时54秒，52项任务（25执行、1缓存、26最新）。release编译、资源打包、正式签名及
构建依赖的lintVital通过；lintVital不等于完整release lint。

同一应用代码此前已完成26类217项定向回归：216项首轮通过，1项新接线断言修正后仅该方法复验通过，
0剩余失败/错误/跳过；新增18项恢复组件回归首轮全部通过。Spotless、standard编译与独立代码复核通过，
最终debug lint为0 Error/Fatal、267 Warning、2 Information，baseline未改。
本轮没有再改应用代码，不重复单测或完整lint，也没有构建remote。

本次只生成本地安装产物，尚未安装到设备，没有创建标签、上传或发布；实车恢复效果仍待复测。
