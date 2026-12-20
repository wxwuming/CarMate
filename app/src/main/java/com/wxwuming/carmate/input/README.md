# 车机输入

`TouchReports` 保留无描述符时的旧5/12字节回退与公共坐标模型。事件通道存在描述符时，
由 `hid/HidTouchDescriptor` 一次编译 Input 位布局，支持 Report ID、Report Count、填充、
Push/Pop 和绝对坐标。未知或错误布局显式记录原因，不按长度冒充已识别的触摸设备。

`HidTouchLayout` 只保存字段与能力；`HidTouchDecoder` 负责并行整帧、带 Contact Count、
Scan Time 和 Contact Identifier 的 hybrid 续包，以及设备 ID 到 Android 指针 ID 的稳定映射。
续包未收齐不提交残缺手势，跨扫描或重复 ID 显式失败；多个触摸 Report ID 的联合语义未实现，
会报告 `multiple_touch_reports`。不更改 AirPlay `hidInputMode`：它不能直接等同于 USB Device Mode。

`HidTouchInput` 绑定单设备与事件通道，并仅输出布局、长度、固定状态和峰值；不导出原始描述符、
接触 ID、扫描时间或坐标。`session/EventCommandRouter` 映射完整触点到投影区域，
`TouchGesture` 生成 Android 动作。CarLife 的默认目标仍采用既有主触点路径。

模块依赖只有输入模型、标准库与调用者诊断出口；描述符编译和解码不依赖接收端身份或 UI。
合成回归位于 `input/hid/HidTouchDecoderTest`，不包含车辆私有数据；实车是否发送第二触点仍需报告确认。
