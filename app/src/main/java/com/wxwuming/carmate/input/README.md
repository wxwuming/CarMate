# 车机输入模块

AirPlay 事件通道按 HID 设备用途区分媒体键、旋钮和触点。触控保留五字节单指和十二字节双槽格式，
按描述符逻辑范围映射坐标，将整帧传给目标。自绘投影负责屏幕归属，Shizuku 负责系统事件注入。

| 目录/文件 | 单一职责与依赖 |
| --- | --- |
| `TouchReports` | 固定布局解码、坐标符号还原；描述符判断委托扫描器 |
| `descriptor/FixedTouchDescriptorScanner` | 按绝对坐标字段和手指集合判定固定格式，提取 X/Y 范围 |
| `types/TouchDescriptorSummary` | 供扫描器与事件路由共用的格式及坐标范围 |
| `TouchGesture`、`TouchMotion`、`TouchPoint` | 生成 Android 多指动作，保持 ID 和手势起始时间 |
| `ConsumerKeys`、`HidNavigation` 及边沿类 | 处理媒体键、旋钮与按键边沿 |

`EventCommandRouter` 缓存设备的格式和范围。借屏归还判断所需的帧数只在内存中累计。
正常触摸不再写坐标、布局、触点峰值或路由统计。诊断台的原始 HID 开关仍可用于旋钮和未识别报告的校准。
