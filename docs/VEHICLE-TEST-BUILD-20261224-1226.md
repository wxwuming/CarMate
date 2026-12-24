# 12月23日反馈诊断包：1.0.0.1226

构建日期2026-12-24。用户请求重新生成APK，代码基线为`7a5c5f67b69172118a9eba008c64e2d5902788c1`，
构建前工作树干净。本包包含[12月23日反馈排查](VEHICLE-FEEDBACK-20261223.md)的输入结构诊断与蓝牙提示更新。

## 安装产物

- 路径：`dist/vehicle-test-20261224-1226/CarMate-1.0.0.1226-standard-release.apk`。
- 包名`com.wxwuming.carmate`，standard/release，非debuggable。
- versionName`1.0.0.1226`，versionCode`100001226`；minSdk31、targetSdk34、compileSdk35。
- 大小`11443222`字节。
- APK SHA-256：`01A527398BDF56564DFF5F075F63A7BE8CA98CCD2FDD086FABEB65DF88B7944D`。
- 证书SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`，与实际1225安装包核对一致。
- `apksigner verify --verbose --print-certs`通过，v2签名、单一签名者；`aapt dump badging`核对包名、版本和SDK。
- 已复制到独立版本目录并重新核对散列，同目录含`SHA256SUMS.txt`；APK和校验文件保留在忽略的`dist/`。

构建号递增以允许覆盖1225，基础版本仍为1.0.0。使用原正式签名，可沿用应用数据和已有选择。

## 本包范围与复测

继承1225的借屏逻辑：保留暂停/持续发送/释放三选一及已有选择。用户已确认功能键、收藏夹借屏卡死修复。

本轮在现有触控描述符扫描器中补充Input字段位宽、Report Count、字段用途与边界诊断，
区分五字节报告中的触点编号和填充；不记录载荷或坐标。已检查成品DEX含新增`TouchInputItem`与`layout`诊断，
并核对1225中没有这些字段。蓝牙提示同步实际设置路径与无通话时的对照方式。

普通蓝牙先连和地图双指仍待实车定位。本包未改变触控解析、蓝牙连接动作及实验默认值，不能作为已修复声明。
蓝牙复测时先明确选定本车，在无来电/通话时开启「连接前先断开冲突蓝牙通道」，
「蓝牙静默协商探测」保持关闭，保留配对，停止并重新连接。连接后立即测试地图双指，再导出本次支持日志。
同车iPhone CarPlay地图双指能力仍待确认，车机原生地图的结果不能替代。

## 构建与验证

本轮仅运行一次签名构建：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1226' `
  :app:assembleStandardRelease
```

BUILD SUCCESSFUL，耗时1分32秒，52项任务（18执行、34最新）。release编译、打包、正式签名及构建依赖的
lintVital通过；lintVital不等于完整release lint。

同一代码基线已完成Spotless Apply、standard编译、12类122项定向单测，0失败/错误/跳过；
完整debug lint为0 Error/Fatal、267 Warning、2 Information，baseline未改。本轮重新核对已有单测XML汇总，
不重复运行单测或完整lint；没有改动remote源码或其引用的共享接口。

APK尚未安装到设备。本次仅生成本地安装产物，没有创建标签、上传或发布；原始设备日志不入库、不上传。
