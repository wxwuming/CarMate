# CarMate

The Pause / Keep sending / Release screen choice applies to all receivers and both CarWith and dashboard video sources.
Release closes only the screen stream on each valid display handoff and rebuilds it after explicit return; audio and control remain connected.
See the [latest vehicle test](docs/VEHICLE-FEEDBACK-20261224-1227.md) for results and remaining Bluetooth and touch limitations.

<img src="docs/branding/carmate-icon.svg" align="right" width="92" height="92" alt="CarMate App Icon">

[简体中文](README.md) · **English** · [Download APK](https://github.com/wxwuming/CarMate/releases) · [Issues](https://github.com/wxwuming/CarMate/issues) · [Changelog](CHANGELOG.md)

[![Android 12+](https://img.shields.io/badge/Android-12%2B-BF420B?logo=android&logoColor=white)](#installation--first-connection)
[![MIT License](https://img.shields.io/badge/License-MIT-168A5B.svg)](LICENSE)

**CarMate** is an independent open-source Android wireless car-projection app developed and maintained by
[@wxwuming](https://github.com/wxwuming). It bridges Xiaomi CarWith or a built-in smart cockpit dashboard to wireless
CarPlay head units with audio and touch input.

- **Standalone App Identity**: Named **CarMate**, with its own package ID `com.wxwuming.carmate` (installable alongside legacy/upstream builds).
- **Jetpack Compose Airy Minimalist UI**: completely rebuilt with Jetpack Compose + Material 3 (`Drive / Garage / Lab / Settings` adaptive navigation), Cloud & Mist daylight / Midnight Mist night palettes with manual theme switching (WCAG AA `>= 4.5:1`), breathing live-link orb, tiered plain-language car display settings, and an interactive filterable log console.
- **Dedicated Update Channel**: In-app updates check only [wxwuming/CarMate Releases](https://github.com/wxwuming/CarMate/releases) and verify SHA-256, package name, version, and signing certificate before handing off to Android's installer.
- **Compatibility Focus**: Focused on Bluetooth reconnection reliability, screen recovery after head-unit handoffs, and multi-receiver adaptation.

> This project is experimental. Configure and test only while safely parked. Meeting the Android version requirement or seeing a vehicle listed does not imply verified in-car compatibility.

## Installation & First Connection

### Download APK

- Download `CarMate-<version>.apk` (and `SHA256SUMS.txt`) from [CarMate Releases](https://github.com/wxwuming/CarMate/releases), or build locally below.

### First Connection

1. Use an Android 12+ (API 31+) phone and a head unit supporting **wireless CarPlay**. For the CarWith video source, Xiaomi CarWith and Xiaomi CarLife must be installed on the phone (not bundled here).
2. Enable Bluetooth and Wi-Fi, pair with the head unit, open **CarMate**, and pick your vehicle in **Connect → Ready → Pick device** (keep **Vehicle profile** on **Auto** first).
3. Choose the **Video source** (CarWith or Built-in Dashboard UI) in the Hero card, toggle audio as needed, tap **Start connection**, and approve the hotspot join prompt.
4. While parked, verify map rendering, audio playback, touch gestures, and screen recovery after switching back to the car's native home screen.

The dashboard sidebar shows time, actual signal and battery. Phone-state access enables per-SIM status;
unavailable readings remain unknown.

In phone data mode, if projection Wi-Fi drops during discovery, check the hotspot in Android Wi-Fi settings.
If it matches the car hotspot in the prompt, select **Confirm car hotspot and continue** for this attempt.
Other apps may still use that Wi-Fi for Internet access. Otherwise, choose **Retry projection-only connection**.

## Local Build

Requires JDK 21, Android SDK Platform 35, and Build Tools 35.0.0 (`ANDROID_HOME` or `sdk.dir` in ignored `local.properties`):

```bash
git clone https://github.com/wxwuming/CarMate.git
cd CarMate
./gradlew :app:assembleStandardDebug
```

Run the full verification gate:

```bash
./gradlew spotlessCheck :app:testStandardDebugUnitTest \
  :app:lintStandardDebug :app:assembleStandardDebug \
  :app:testRemoteDebugUnitTest --tests 'com.wxwuming.carmate.bridge.*' --tests 'com.wxwuming.carmate.usb.*'
```

## License & Acknowledgements

**CarMate** is independently developed and maintained by [@wxwuming](https://github.com/wxwuming), building upon the
MIT-licensed protocol foundation of [wangxso/mcarplay](https://github.com/wangxso/mcarplay) (base commit `a9faadf`) and
upstream [CarDeck](https://github.com/shaonialife/cardeck).

Source code is licensed under the [MIT License](LICENSE), retaining the upstream [NOTICE](NOTICE) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). CarMate is not MFi-certified and is not affiliated with Apple Inc.,
Xiaomi, or any vehicle manufacturer. Read [DISCLAIMER.md](DISCLAIMER.md) before use.
