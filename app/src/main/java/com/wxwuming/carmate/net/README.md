# 车机网络请求与发现

本包管理车机热点入网、Android进程绑定、Bonjour发现及邀请证据。蓝牙提供热点配置，
会话层决定本轮连接和互联网偏好；网络层不依赖UI或SessionController，也不按品牌决定请求生命周期。

## 职责与依赖

| 文件 | 职责与依赖 |
| --- | --- |
| `CarWifiLink` / `CarWifiJoiner` | 窄入网端口与入网编排；通过注入端口使用Shell、偏好和UI |
| `WifiCarPlayConnector` | 调用Android网络API，装配请求/绑定与失效通知；三种绑定方式共用同一归属槽 |
| `NetworkBinding` | 按请求对象身份与网络值核验归属，管理换代、绑定、失效和专属请求退役；只依赖注入函数 |
| `NetworkBindingStamp` / `NetworkRequestChange` | 纯内存代次及原子换代结果；锁外注销/日志不能重读后继状态 |
| `NetworkLossEffects` | 失效处理的快速提交及锁外收尾端口；生产装配位于会话层 |
| `WifiRequestDiagnostics` | 固定事件/来源、请求序号、绑定代次、数值句柄；不含热点身份或凭据 |
| `WifiDiscoveryLease` | 捕获发现所依赖的确切绑定；原链路失效后禁止复用旧发现 |
| `CarPlayServiceBrowser` / `CarPlayCtrlAdvertiser` | 服务发现、缓存代次和控制邀请；恢复必须重新发现和公告 |

## 失效处理与锁序

`onLost → dispatchNetworkLost → NetworkBinding.dispatchLost`在同一个绑定临界区核验请求、
撤回网络并提交会话的短内存变化。生产回调不得使用`if (lost())`后再在锁外清理全局状态。
本地化文本和诊断轮次在准备阶段取样；日志、提示、异步关闭socket均在提交后执行。
后台关闭只使用提交时捕获的旧客户端，不重新读取全局当前客户端。

快速提交只允许字段、邀请计数/发现缓存失效和预存阶段文字；不得取得SessionController或
Wi-Fi交接锁、写盘、查询系统或调用外部UI钩子。当前`binding → browser.resetCache`没有反序：
browser的`accept`在browser锁外执行，生产`onEndpoint`为空。未来改变这些接线时必须重新核查锁序。
原有`bindProcessToNetwork`绑定/解绑端口仍在绑定临界区执行，本次没有扩大该临界区中的系统调用。

请求替换返回原子快照，随后只注销确切旧回调。发现放弃失效专属请求的内部退役也经携带旧快照的
锁外端口记录；空槽重复释放不产生虚假的release事件。代次只在当前连接器/进程中有意义。
延迟提示前会检查代次，但检查后仍可能晚到一条消息；它不能覆盖恢复阶段或关闭新连接。

## 恢复边界与验证

失效只表示连接断开或不再满足请求，不能等同车机热点物理关闭。保持现有两秒等待和用户明确确认后
最多一次专属重试，不自动接管其他系统Wi-Fi或改变互联网偏好。

`NetworkBindingTest`和`NetworkLossDeliveryTest`覆盖同句柄恢复、重复/迟到通知、取消、正常负例、
并发后继绑定及锁外精确资源关闭；未知、奔驰与大众身份使用同一算法。
`SessionUiPortSourceContractTest`检查生产接线和锁内/锁外边界；固定日志由脱敏测试覆盖。
这些是公共生命周期回归，不证明特定手机和真实车机已经连接成功。
