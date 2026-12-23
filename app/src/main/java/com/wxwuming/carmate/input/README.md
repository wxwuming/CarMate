# 车机输入模块

输入先在AirPlay事件通道按HID设备用途区分媒体键、旋钮和触点，触控始终传递完整槽列表。
`TouchReports`保留1220的固定五字节单指/十二字节双槽语义，结构诊断不改变解码或构造第二指。

| 目录/文件 | 单一职责与依赖 |
| --- | --- |
| `TouchReports` | 固定格式触点、坐标符号还原；描述符判断委托扫描器 |
| `descriptor/FixedTouchDescriptorScanner` | 复用既有HID项扫描，提供固定格式、坐标范围、Finger数量及声明Report ID |
| `types/TouchDescriptorSummary` | 扫描器与诊断共用的稳定结构，不含载荷 |
| `diagnostics/TouchReportDiagnostics` | 每条事件通道的设备局部计数，输出报告长度分布与解码槽/活动峰值 |
| `TouchGesture`、`TouchMotion`、`TouchPoint` | 把完整活动触点转换为合法Android多指事件，保持稳定ID与手势起始时间 |
| `ConsumerKeys`、`HidNavigation`及边沿类 | 各自处理媒体键、旋钮与按键边沿，不参与触控格式判断 |

`EventCommandRouter`在区域路由前调用结构诊断，之后照原流程映射坐标并传递整帧；自绘区域和Shizuku注入
继续各自管理显示屏归属与手势生命周期。诊断仅使用现有日志回调，不在输入线程做文件I/O。

`HID-TOUCH schema=1`仅输出连接内设备序号、描述符字节数、固定格式、Finger集合数、声明Report ID、
输入报告ID及累计次数、长度分布及触点峰值。每个声明ID首次出现立即记录，即使长度/触点峰值未变。
12月23日补充Input项的起始位、字段宽度、Report Count、常量/Variable/相对属性和Tip/Contact ID/Count/Scan/X/Y用途，
可以区分同样五字节长度中的填充与声明接触ID。位数包含Report ID前缀，Push/Pop恢复Size/Count/ID；
每份描述符最多记录32个触控Input项、16种输入报告，截断、非法尺寸或容量限制会明确标记结构不完整。
无描述符时ID为unknown；描述符无ID时为none，绝不把Tip字节当ID。
报告载荷、坐标、UUID、地图应用与设备身份不进入这些新增字段。结构变化/峰值增加及首次未识别立即记录，
稳定输入每250条汇总；每通道最多16设备、每设备最多8种长度，其余只累计数量。

可复用入口集中于`TouchReports.inspectDescriptor`、`parse`、`signedContacts`，不要在路由或诊断中新增扫描器。
当前摘要不是通用HID位布局解码器；收到五字节首包或解码峰值为一，均不足以证明整次双指只上报一指。
