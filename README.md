# CarMate

借屏时保留「暂停 / 持续发送 / 释放」选择；所选方式对所有车机及CarWith/自绘画面源生效。
选择释放时，每次有效主屏交接都仅释放屏幕流，明确归还后重建，音频和控制连接保留。
实车连接结果、首次蓝牙回连和触控限制见[最近一次复测记录](docs/VEHICLE-FEEDBACK-20261224-1227.md)。

<img src="docs/branding/carmate-icon.svg" align="right" width="92" height="92" alt="CarMate 应用图标">

**简体中文** · [English](README.en.md) · [下载 APK](https://github.com/wxwuming/CarMate/releases) · [问题反馈](https://github.com/wxwuming/CarMate/issues) · [更新日志](CHANGELOG.md)

[![Android 12+](https://img.shields.io/badge/Android-12%2B-BF420B?logo=android&logoColor=white)](#安装与连接)
[![MIT 许可证](https://img.shields.io/badge/License-MIT-168A5B.svg)](LICENSE)

**CarMate** 是由 [@wxwuming](https://github.com/wxwuming) 独立打造并维护的无线车机互联应用，
让支持无线 CarPlay 的车机无缝显示小米 CarWith 或自绘智能座舱界面，并支持车机触控与原车音频。

- **独立应用身份**：应用名称为 **CarMate**，独立标准包名为 `com.wxwuming.carmate`（可与旧版或其它同类应用共存安装）。
- **Jetpack Compose 简约轻盈 UI**：基于 Jetpack Compose + Material 3 彻底重构（`驾驶台 / 车库 / 诊断 / 设置` 自适应导航），云雾白日间 / 静谧雾夜双套轻盈色板（支持手动切换浅色/深色/跟随系统，满足 WCAG AA 对比度），搭配呼吸连接球、分层精简车机显示设置与可过滤实时日志控制台。
- **独立更新源**：应用内更新仅从 [wxwuming/CarMate Releases](https://github.com/wxwuming/CarMate/releases) 获取，下载前后均校验 SHA-256、包名、版本与签名证书。
- **重点增强能力**：持续专注于蓝牙回连稳定性、车机借屏/主屏交接后的画面恢复以及多品牌接收端适配。

> 项目处于持续迭代的实验阶段。请在安全停车状态下配置和测试。Android 版本达标或车型出现在列表中，均不代表已经通过实车验证。

## 安装与连接

### 获取安装包

- **直接安装**：打开 [CarMate Releases](https://github.com/wxwuming/CarMate/releases)，在目标版本的 **Assets** 中下载 `CarMate-<版本>.apk`（同页提供 `SHA256SUMS.txt`）。
- **本地构建**：参见下方[本地构建](#本地构建)。

### 首次连接

1. 准备 Android 12（API 31）及以上版本的手机与支持**无线 CarPlay** 的车机。使用 CarWith 画面源时，手机需已安装小米 CarWith 与小米 CarLife 组件（本仓库不附带这些 APK）。
2. 打开手机蓝牙与 WLAN，完成与车机的蓝牙配对。打开 **CarMate**，在 **连接 → 连接准备 → 选择设备** 中选定目标车机；首次使用建议保持 **车型适配** 为 **自动**。
3. 在英雄连接卡中选择 **画面来源**（CarWith 或自绘座舱 UI），按需开启车机侧声音，点击 **启动连接** 并按提示确认加入车机热点。
4. 画面出现后，在停车状态下依次检查地图刷新、音乐播放、触控滑动与返回原车主页后的画面恢复。切换画面来源前请先断开连接。

首次启动（或免责声明更新后）需阅读至底部并在倒计时结束后确认接受；后续可在 **设置 → 免责声明** 随时查看。

| 画面来源 | 显示内容 | 使用条件 |
| --- | --- | --- |
| **CarWith** | 小米车联原生导航、媒体与应用界面 | 先断开其它 CarLife 接收端；原生音频无需额外录屏授权。 |
| **自绘座舱 UI**（实验） | HyperOS 风格智能座舱（地图、音乐卡片、侧边 Dock 与应用抽屉） | 需启动并授权 [Shizuku](https://shizuku.rikka.app/)；传声需录音与投屏权限。 |

自绘侧栏左上角显示时间、实际信号和电量。允许读取手机状态后可显示各SIM网络；数据不可读时显示“—”。

选择「手机流量优先」后，如果查找车机时投屏专用连接中断，且系统 WLAN 已连上提示中的车机热点，可选「确认是车机热点，继续」。这只对本次连接生效；其他应用可能继续通过系统 Wi-Fi 上网。若当前连接的不是本车热点，可选「重试投屏专用连接」。

### 已记录实车组合

| 手机与组件 | 车机 | 已观察结果与边界 |
| --- | --- | --- |
| Redmi K80 Pro（24122RKC7C，Android 17）；CarWith 4.0.23-20261016、CarLife 8.8.5 (274) | 奔驰 MBUX（`MB_D-M2-6 / 5.0.0 / 320.17.8`，1748×720） | 自绘座舱 UI 画面源下多次主屏交接释放与归还恢复未再卡死；原生 CarWith 视频源在该组合上的交接仍待单独实车测试。 |

更多实测与日期记录见 [docs/CARWITH-ENTRY-FINDINGS.md](docs/CARWITH-ENTRY-FINDINGS.md) 与 [docs/VEHICLE-COVERAGE.md](docs/VEHICLE-COVERAGE.md)。

### 检查更新

停车并断开连接后，进入 **设置 → 检查更新**。默认包含预发布测试版，关闭后仅检查正式版。
应用内更新严格锁定至 [wxwuming/CarMate Releases](https://github.com/wxwuming/CarMate/releases)，详见 [docs/UPDATES.md](docs/UPDATES.md)。

## 问题排查与反馈

- [提交连接问题](https://github.com/wxwuming/CarMate/issues/new?template=connection_bug.yml)
- [提交车机适配报告](https://github.com/wxwuming/CarMate/issues/new?template=vehicle_report.yml)

复现问题后请在 **诊断** 页导出脱敏诊断报告（保存于 `下载/CarMate/carmate-log-*.txt`），自行检查不含隐私后再上传。标准版不会自动上传任何日志。

## 架构概览

项目采用单模块 `app`（包名 `com.wxwuming.carmate`），核心分层如下：

| 职责 | 包与依赖 |
| --- | --- |
| 画面来源 | `carlife/` 读取 CarWith 的 H.264/PCM 并通过 JmDNS 发布 EasyConn；`ui/car/` 基于 Shizuku 提供 HyperOS 风格自绘座舱桌面。 |
| 连接编排与适配 | `SessionController.kt`、`session/` 管理连接生命周期；`compat/` 基于能力与实测行为驱动适配策略。 |
| 无线传输 | `bt/`、`iap2/` 处理蓝牙控制链路；`net/` 处理热点与发现；`airplay/` 基于 Bouncy Castle 实现配对与加密。 |
| 媒体与输入 | `video/`、`audio/` 负责音视频封装与重采样；`input/` 映射触控、旋钮与方向盘按键。 |
| 诊断与更新 | `diagnostics/` 记录连接阶段并生成脱敏报告；`update/` 校验并安装本仓库 Releases 更新。 |

## 本地构建

环境要求：JDK 21、Android SDK Platform 35、Build Tools 35.0.0（配置 `ANDROID_HOME` 或在本地未提交的 `local.properties` 中设置 `sdk.dir`）。

```bash
git clone https://github.com/wxwuming/CarMate.git
cd CarMate
./gradlew :app:assembleStandardDebug
```

Windows PowerShell 使用 `./gradlew.bat :app:assembleStandardDebug`，产物位于 `app/build/outputs/apk/standard/debug/app-standard-debug.apk`。

完整质量门禁：

```bash
./gradlew spotlessCheck :app:testStandardDebugUnitTest \
  :app:lintStandardDebug :app:assembleStandardDebug \
  :app:testRemoteDebugUnitTest --tests 'com.wxwuming.carmate.bridge.*' --tests 'com.wxwuming.carmate.usb.*'
```

正式签名构建与发布指南见 [docs/GITHUB_SETUP.md](docs/GITHUB_SETUP.md)。

## 开源许可与致谢

**CarMate** 由 [@wxwuming](https://github.com/wxwuming) 独立开发与维护，其底层协议基础演化自开源项目
[wangxso/mcarplay](https://github.com/wangxso/mcarplay)（起点提交 `a9faadf`）及上游
[CarDeck](https://github.com/shaonialife/cardeck)。

感谢上游作者、开源社区贡献者与参与实车测试的车友。本项目源码遵循 [MIT 许可证](LICENSE)，完整保留[上游声明](NOTICE)及[第三方依赖与许可说明](THIRD_PARTY_NOTICES.md)。

本项目未经 MFi 认证，与 Apple、小米及任何汽车厂商无隶属关系。使用前请务必阅读[免责声明](DISCLAIMER.md)。
