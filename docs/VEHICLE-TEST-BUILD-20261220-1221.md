# 1.0.0.1221签名实车复测包

本地构建日期：2026-12-20。分析与适用边界见[16:37跟进](VEHICLE-FOLLOWUP-20261220-1637.md)。
本文件记录手机侧构建与合成验证，不声明实车双指、信号同步或自动连接已验收。

## 安装产物

- 文件：`dist/vehicle-test-20261220-1221/CarMate-1.0.0.1221-standard-release.apk`
- variant：`standard/release`；包名：`com.wxwuming.carmate`
- versionName：`1.0.0.1221`；versionCode：`100001221`
- 字节数：`11462702`；minSdk31、targetSdk34、compileSdk35。
- APK SHA-256：`9EC60E8C6DA2B791FE39E0F4ACB4CF1FE4FF12B1ACF369D1574B1FA4D894202B`
- 证书 SHA-256：`9f5f93cc14ea006b7aca3bb5491f5efacc1b35593aaa44de7acccdb52af10c15`
- `apksigner verify --verbose --print-certs`通过，v2签名、一个签名者，与1220证书一致。
  `aapt dump badging`核对包名、版本与SDK。复制到dist后再次比对SHA-256一致。

目录同时含`三组停车复测.md`、`分析与复测说明.md`、`SHA256SUMS.txt`及日夜原生预览。
APK、测试日志与图片均留在忽略的dist/build目录，不提交Git，不自动上传。

## 验证与失败闭环

使用JDK21和local.properties内SDK；离线复用已有Robolectric Android15运行时，
跳过prepare下载任务。未改remote源或其共享API，不重复remote编译/测试。
完整检查命令：

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1221' `
  spotlessApply :app:testStandardDebugUnitTest :app:lintStandardRelease `
  :app:assembleStandardRelease -x :app:prepareRobolectricRuntime
```

第一次格式化发现三处长行，随后按具体错误修正；没有放宽格式规则。
完整standard运行2547项，2544项通过、3项失败。失败包括：

- Usage范围X/Y夹具仅声明ReportCount1，本轮修正为2，符合两轴字段数量。
- Push/Pop夹具把X局部Usage提前放在中间按钮Input前；Push/Pop不保存局部项，
  现将X Usage留在Pop后声明，仍验证页号、范围、字段宽度恢复。
- 旧路由断言允许已声明旋钮的五字节报告回退为触摸；现改为必须拒绝，保留正常导航顺序与raw开关断言。

这些不是通过放宽生产解析器来迁就夹具。新生产解码器对旧Audi5B与DiPlay12B按下、双指和释放的
真实路径回归已在完整运行通过。修正后仅重跑受影响的3个测试类，共47项，全部通过；
同次release lint与签名构建成功。完整运行初始计数保存在忽略的verification摘要，未重复全量套件。

```powershell
.\gradlew.bat --offline --no-configuration-cache `
  '-Pcarmate.requireReleaseSigning=true' '-Pcarmate.buildNumber=1221' `
  spotlessApply :app:testStandardDebugUnitTest `
  --tests 'com.wxwuming.carmate.input.TouchReportsTest' `
  --tests 'com.wxwuming.carmate.session.EventCommandRouterTest' `
  --tests 'com.wxwuming.carmate.ui.car.view.DashboardDockMeasurementTest' `
  :app:lintStandardRelease :app:assembleStandardRelease -x :app:prepareRobolectricRuntime
```

release lint为0 Error/Fatal、267 Warning、2 Information。Kotlin及测试源码编译通过。
Spotless最终Apply成功；没有同时执行Apply和Check，也未更新lint baseline。

## 原生界面验证

完整Dock测量覆盖240/360/480dp高度、字号1/1.3/1.5/2与日夜，共24组，
检查状态字高、48dp操作区、末按钮可滚到、固定头不随操作滚动。

首次导出时间为空白，已作为真实验证缺口继续排查。独立布局Reviewer从Android TextView源码与
测量值定位：单行时钟采用1048576px文本布局，夹具手动缩窄View后缺少pre-draw，仍保留旧宽度滚动值。
补齐真实Activity附着与最终ViewTreeObserver pre-draw后，lineLeft524269减scrollX524247为22px，
38px文本正确居中在82px控件内。没有改产品文字、强塞示例时间或调整字体来掩盖问题。

增加根图时钟区域像素断言后，仅重跑Dock一项：先成功复现缺字失败，补夹具绘制阶段后通过。
最后日夜原生PNG同时经过主执行者与独立布局Reviewer查看，时间、信号、电量及按钮可见；
机械布局扫描无发现。预览8:00、信号和76%均为测试环境数据，不能当作用户手机状态或车机截图。

未连接ADB设备，AVD列表为空；未安装到手机，不作真实车机渲染、音频、双指或回连验收。
