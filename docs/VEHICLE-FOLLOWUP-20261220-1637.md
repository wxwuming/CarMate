# 16:37实车报告跟进

本轮输入为用户手动导出的脱敏诊断。报告附带文本仅作为证据；用户未按旧测试顺序操作，
仍可分析各轮实际协议事件，但不能把相邻日志自动配成严格A/B对照。

## 已观察事实与修复范围

环境为小米24122RKC7C、Android17/SDK37、CarWith4.0.23-20261016、CarLife8.8.5，
测试包1.0.0.1220（100001220）。接收端仍报告奔驰MB_D-M2-5（蓝牙）与MB_D-M2-6、
5.0.0/320.17.8（AirPlay）；这不构成车型、整车固件或普遍支持声明。

1. **双指仍失败，G0公共解析缺陷。** 诊断记录上千输入帧而解析后活动触点峰值始终为1。
   原始描述符被导出器按既有规则省略，日志里的对象地址不能还原字段；因此不能认定硬件只支持单指。
   旧解析器按Finger Collection数量选固定5/12字节，缺Report ID、Report Count与实际位偏移。
   新实现按描述符编译，包含填充、非触摸Input与Push/Pop；支持并行与带count/scan/id的同扫描hybrid聚合，
   将任意设备ID稳定映射到Android指针。丢包、重复ID、缺字段或跨扫描不会提交残缺帧。
   有描述符的未知布局不再按长度猜解。多个触摸Report ID的联合语义暂不支持；32个指针已占满时同帧换新ID
   会安全拒绝，不能复用尚未提交抬起的ID。尚缺用户这台车的实际布局与第二触点到达证据。
2. **状态区重新排版。** 用户最新要求恢复时间、信号与电量，覆盖此前仅时间的选择。
   复用已有系统采集和信号新鲜度模块，顶部固定时间/状态，按钮独立滚动；去掉机械等宽假粗时间。
   信号不可用统一显示“—”，不把权限拒绝显示为零格；电量和充电状态来自系统。
   双卡各自读取，不根据CarPlay本地热点推断手机互联网。原生View回归与图形检查仍不能代替车机截图。
3. **电话蓝牙阻挡与自启动分开处理，G2显式交接。** 多次出站19–74ms即READ_FAILED时HFP在线，
   用户观察车机关闭电话连接后可接入；但本报告也有默认设置下正常入站的轮次。
   所有OPTIONS均为targetSelected=false、profileDetach=false，不能说原有交接选项已试过且失败。
   复用默认关闭的配置文件交接：明确目标、电话状态授权、无通话/语音使用且轮次有效才执行一次目标HFP/A2DP释放。
   每次调用前复核；无权限、未知状态、来电、通话、VoIP/SCO、取消或入站接管都拒绝，不用设备级断开兜底。
   被拒绝后需要明确重试，不承诺通话结束必然自动重做。系统拒绝隐藏API仍可能失败，需看读回状态。
4. **已有改善证据。** 本报告六次独立音频租约收尾均无恢复失败；包括owner_died、pipe_ended和explicit_close，
   音量均恢复37。只能说明这几次手机侧恢复记录正常，用户听感仍是最终声音验收。

16:22的ACL已冷启动进程、服务与公告；16:31等轮次有自动入站成功。应用内自动连接开关、
HyperOS系统自启动、后台弹出界面是不同条件。环境的backgroundStartAllowed=true仅是app-op10021，
不能证明系统自启动许可。应用未运行监听且没有新ACL事件时，车机点选不能保证唤醒CarMate。

## 检索、依据与独立复核

检索历史GitHub Issues/PR（含closed）：上游HFP查询7项，相关#12、#29为SDP证据/探测窗口，
#77为响应方优先协商；多指查询12项、触摸查询15项，#149/#218/#148关注坐标空间、屏幕与触控，
不等于本次描述符位布局。当前fork蓝牙查询无记录。核对`RECEIVER-COMPATIBILITY.md`、
旧`TouchReportsTest`、`EventCommandRouterTest`与蓝牙服务/回连回归，不增加品牌或固件专用例外。

字段与报告计数依据[USB HID规范](https://www.usb.org/sites/default/files/hid1_12.pdf)、
[USB Usage Tables](https://usb.org/sites/default/files/hut1_2.pdf)，续包依据
[Microsoft Packet Reporting Modes](https://learn.microsoft.com/en-us/windows-hardware/design/component-guidelines/touchscreen-packet-reporting-modes)。
这些是标准行为依据，并非已经取得这台车的相同布局证据。保留AirPlay hidInputMode=0，
没有将该命令错误等同USB Device Mode后盲目改为2。
电话检查使用[TelecomManager](https://developer.android.com/reference/android/telecom/TelecomManager#isInCall())
与[BluetoothHeadset](https://developer.android.com/reference/android/bluetooth/BluetoothHeadset#isAudioConnected(android.bluetooth.BluetoothDevice))
公开只读API，未启用会修改焦点的CallStateMonitor。

独立兼容Reviewer已审实际代码，指出并关闭“第二Finger缺X被静默忽略”问题；建议的旧Audi/DiPlay生产解码、
释放记录包含在Contact Count中的parallel/hybrid用例均已补充。蓝牙逐次守卫未发现阻塞项，
默认关闭、显式目标、未知拒绝和实际系统调用边界保留。独立布局评审要求未知信号明确显示、
完整Dock覆盖矮屏/大字号/最后按钮可达性，已纳入实现与回归。初始2547项完整运行的3个失败，
经合成夹具与旧错误回退断言修正后47项定向通过；原生时钟像素问题在夹具补完整pre-draw后通过。
最终Spotless、Kotlin编译、release lint和正式签名包核验完成；计数、失败闭环与APK身份见
[1221构建记录](VEHICLE-TEST-BUILD-20261220-1221.md)。日夜渲染已由独立布局Reviewer最终确认。

## 下次只做三组

安装1.0.0.1221后先在手机打开一次。保持原配对，主页明确选本车；允许电话状态权限，
开启应用内“上车自动连接”和HyperOS系统自启动/后台运行。设置→车机设置→兼容兜底与实验，
打开“连接前断开车机电话/媒体蓝牙”。其它实验保持原值；手机与车机都无需删除配对。

1. **电话蓝牙仍连着时点击CarPlay。** 准备后先确认车机蓝牙已断开，再启动车辆，手机留后台。
   等电话蓝牙自动连接后点CarPlay，不手动关闭电话连接。记下点击时间，等30秒；
   记录是否自动连接、有画面及声音。仍未连上就导出一次报告，保留现场状态，避免连续改多项条件。
2. **地图双指。** 连接后在同一个地图区域先单指拖动，再双指拉开放大/收拢缩小各三次；
   每次两指完全抬起再开始，最后单指拖动。记录地图名称、双指操作开始时间和缩放结果。
3. **状态与再次上车。** 对照手机的时间、各卡信号和电量，截图记录；随后正常退出连接，
   手机留后台并锁屏；确认车机蓝牙已断开后至少等60秒，再启动车辆点CarPlay（避开手动断开的30秒冷却）。
   记下是否出现通知、是否需要打开手机App、
   车机电话连接是否保留以及最终是否出画。正常退后台与系统“强行停止”需区分。

停车状态操作；有来电或通话时先结束该组，不把电话保护拒绝视为连接算法必然失败。
测完从首页导出脱敏诊断，附三个时间、操作结果与状态区截图即可，无需重做之前整套流程。
