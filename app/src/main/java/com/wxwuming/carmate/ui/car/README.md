# 自绘车机页面

本模块在编码显示屏上保留常驻控制栏，在内容区域显示导航应用、主页或应用列表。
沿用 Airy Minimalist 的青色日夜语义色；主题、系统状态和媒体数据直接来自当前会话与 Android。

## 设计思路

- 导航占主要内容区域。默认地图可直接打开，切换地图和音乐应用由已有选择器处理。
- 宽高足够时保留音乐侧栏；窄屏、矮屏或大字号采用可滚动的紧凑主页。
- 侧栏宽度随字号预留空间；时间与状态固定在顶部，下方按钮独立滚动。交互控件至少48dp。
- 左上角显示系统时间、实际信号和电量；双SIM独立显示，未知为“—”，不固定或推算格数。
- 音乐展示与页面协调分别负责自己的生命周期。

## 模块架构与依赖

```text
CarDashboardActivity
├── DashboardProjection / DashboardActivityLaunch   投影归属与应用显示
├── DashboardDisplayMetrics / DashboardAppCommands  密度计算与已校验的地图命令
├── DashboardTaskSnapshot                          后台任务快照的可见性解析
├── projection/
│   ├── DashboardDisplayLease                      临时解绑、重绑、原地调整与最终销毁
│   ├── DashboardAppDisplayPort                    Shizuku 与 Surface 资源适配
│   ├── DashboardDisplayPort                       可测试的资源操作端口
│   ├── DashboardAppOperation / DashboardAppReuse   过期启动、一次完成和同屏复用
│   ├── DashboardPageOwnership / DashboardThemeListener  页面共享状态归属
│   ├── DashboardTouchInput                        多指整帧路由、固定手势归属和异步取消
│   ├── DashboardDisplaySize/State/TouchTarget/BackProbe  显示与输入快照
│   └── diagnostics/                               自然页面事件采样、提交限频和脱敏归属日志
├── DashboardPlayerResume                          有界音乐恢复
├── DashboardPalette                               日夜语义色
├── layout/
│   ├── DashboardLayoutPolicy                      宽高、字号布局计算
│   └── DashboardLayoutSpec                        控制栏与音乐侧栏尺寸
├── status/                                       SIM、默认网络、电池与缓存新鲜度
│   └── diagnostics/                               固定状态、格数对照与采集能力
└── view/
    ├── DashboardWidgets / DashboardMetrics         共用控件、主题绑定和 dp 尺寸
    ├── DashboardDock / DashboardStatusPanel        固定状态头、独立操作滚动与状态绘图
    └── DashboardMusicPanel                        曲目信息、进度与媒体操作
```

`layout/` 不访问 Android 服务。`view/` 只使用媒体状态和外部操作回调，
不拥有蓝牙、Wi-Fi 或投影会话。Activity连接各组件，停止时取消定时任务与电话订阅监听。
时钟使用Android `TextClock`；电话状态按需授权，拒绝仍可连接并显示未知。
公开信号保留调制解调器测量时间，超过60秒失效；可选Shizuku只读系统当前显示快照按订阅隔离、
限频和过期处理，原始系统输出不进日志。没有可识别数据时不伪造两格或5G。

触摸路径保留车机实际上报的整帧触点，复用HID逻辑范围映射，再由`DashboardTouchInput`将全部
活动触点固定到首指所在的地图屏或控制屏。独立服务的`TouchFrameInjector`使用`input/TouchGesture`
生成DOWN、POINTER_DOWN、MOVE、POINTER_UP、UP及CANCEL；稳定ID与整段downTime不随首指抬起改变。
第二指从其他区域开始时不拆成另一块屏的手势。页面/区域变化只发布代次并异步取消，服务重绑、
让屏与最终释放会撤销旧手势；取消后等真实抬指再开始新手势。单指硬件不会被模拟成双指。
`projection/diagnostics/DashboardTouchReporter`仅输出已解析触点峰值、路由数量变化和取消结果，
不保存坐标或地图身份，也不按稳定MOVE逐帧写日志。系统接受整帧调用不等于地图实际发生了缩放。

`DashboardWidgets` 的主题绑定只用于页面生命周期内常驻控件；反复重建的临时状态节点直接按
当前调色板着色，避免主题回调表保留已移除 View。尺寸/密度/字号变化重建页面并恢复当前应用，
纯日夜主题变化原地更新。

地图虚拟屏由连接会话拥有。TextureView 临时销毁只解绑 Surface，新的纹理重绑到原 display，
尺寸变化原地 resize，不迁移地图任务；新建应用屏声明最终移除时销毁其内容。会话关闭才移除
显示屏及该会话任务。迟到的旧纹理回调只释放旧目标，绑定/尺寸失败显式记录，不以销毁任务重建兜底。
`projection/` 的资源状态机由投影显示锁串行调用；Activity 的归属检查与输入边界发布保持无锁，
避免同步 Binder 输入期间 UI 回调等待同一把锁。资源失败及导航状态仍需在实车验证。

每个 Activity 用独立 owner 接管输入区域，旧页面的纹理销毁、回主页或退出只清理自己的值。
线程安全代次与 owner 共同限制后台应用启动及返回，抽屉、主页、停止和销毁使旧请求失效。
返回优先关闭抽屉。未知可见性只允许保守复用本会话已经提交启动的同屏应用；空显示屏未知不能假报启动成功，
明确返回退出或最终启动失败会撤回复用记忆。临时重建不因未知查询反复重启正在导航的地图。

地图检查、返回、页面开始/停止和失焦可记录 `DASHBOARD: TASK`；只输出显示屏 ID、固定原因和布尔/unknown，
不输出原任务列表、应用包名或窗口文本。生命周期触发点在提交端合并同类在途任务，并按原因限制一秒一次；
普通地图启动/返回核对不受此观察门控影响。共用 `Shell.exec` 的 stdout 读取仍没有严格总耗时保证。

## 共享逻辑查询

新增控件前复用 `DashboardWidgets.button/iconButton/label/column/rounded/dp`；新增间距先检查
`DashboardMetrics`。
显示密度使用 `DashboardDisplayMetrics`；任务可见性使用 `hasVisibleDashboardTask`；
停止地图命令使用 `dashboardForceStopCommand`，显示资源生命周期使用 `DashboardDisplayLease`。
组件命令使用 `dashboardActivityCommand`；页面共享值使用 `DashboardPageOwnership`；
资源弱身份去重使用 `util/WeakIdentitySet`，不得用强引用集合永久记录已释放纹理。
不要在 Activity 或面板中重复读取电话服务、复制主题绑定或计算布局阈值。

## 验证边界

JVM 回归位于 `ui/car/layout/` 和 `ui/car/projection/`，覆盖布局边界、字号及显示归属。
Android 15 Robolectric回归额外测量音乐、状态与完整Dock，检查48dp按钮和点击分派。
完整Dock覆盖240/360/480dp高度、1/1.3/1.5/2字号、双卡/未知、日夜与原生图形PNG。
测试使用合并后的真实资源，
`robolectric.properties` 将默认 SDK 固定为 Gradle 已准备的 35，并隔离产品 Application 启动。
编译与 JVM 回归不能证明车机真实渲染、触控、音频或首次回连成功。
真实界面验收需在设备上检查时间显示、日夜主题、1.3/1.5 字号、矮屏滚动、应用恢复及长曲名。

2026-12-20 生命周期审查新增 37 项确定性回归，覆盖临时重绑、旧目标迟到销毁、失败延后释放、
原地尺寸调整、页面 owner 隔离、过期启动、一次完成、同屏复用、采样隐私/限频和弱身份回收。
完整 standard 2,486 项、格式化、Kotlin 编译和 lint 通过；检查不能代替百度自然全屏事件的设备窗口记录。
