# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Xiaomi HyperOS / Android phone owners who drive vehicles equipped with wireless CarPlay head units (or CarPlay receiver boxes) and want to run Xiaomi CarWith seamlessly on their car display without buying a separate bridge box. They operate the phone app while parked in the car — across both bright daytime sun and dark night cabins — typically one-handed, needing instant legibility of link readiness and connection progress.

## Product Purpose

CarMate bridges Xiaomi CarWith's native H.264 video, PCM audio, and touch over authenticated local CarLife channels to a wireless CarPlay receiver over Bluetooth iAP2 and Wi-Fi/AirPlay, with an optional built-in car dashboard. Success means opening CarMate, seeing at a glance whether the target vehicle link is ready or active, connecting or disconnecting with one unmistakable action, and reaching vehicle compatibility, settings, updates, or redacted diagnostics without hunting through cluttered menus.

## Positioning

Unlike screen-mirroring hacks or closed hardware dongles, CarMate consumes CarWith's native local CarLife video/audio/touch channels directly on the phone and speaks real iAP2 + AirPlay to the head unit — giving full native-resolution projection, receiver-capability compatibility policies, auto-reconnect, and redacted support diagnostics in a single open-source Android APK (`com.wxwuming.carmate`).

## Operating Context

- **Primary scene:** Inside the vehicle cabin (parked before departure, or stopped during troubleshooting), alternating between harsh daytime glare and dark night interiors.
- **Interaction posture:** One-handed thumb reach for primary connect/disconnect and destination switching; glanceable live status (target vehicle, connection pipeline progress, video resolution/FPS, audio state, Shizuku helper state).
- **Secondary workflows:** Picking/pairing target head units, running receiver capability auto-detection, switching display/audio/network/auto-connect preferences, reviewing in-app GitHub Releases updates, analyzing Bluetooth HCI snoop bug reports, exporting redacted support reports, and operating the in-car dashboard (`CarDashboardActivity`).

## Capabilities and Constraints

- **Android stack:** Native Android Views (Kotlin + XML + custom Views), `minSdk=31`, `targetSdk=34`, `compileSdk=35`, using AndroidX (`core-ktx`, `appcompat`, `viewpager2`, `recyclerview`) with zero Jetpack Compose or heavy Material library dependency.
- **Session separation:** `SessionController` owns all protocol, media, and log state; `MainActivity` and secondary activities attach to it cleanly across rotation and recreation.
- **Existing tests & contracts:** `UiTokenContrastTest` enforces WCAG AA (`>= 4.5:1`) contrast across both light and dark token sets; `ArchitectureRulesTest` enforces strict package boundaries (`ui/` cannot be imported by engine packages); `LogContractTest` locks diagnostic log phrases.
- **Honesty boundary:** CarMate is experimental; UI copy must never claim universal vehicle/phone support or fabricate telemetry.

## Brand Commitments

- **Product name:** Strictly **CarMate** everywhere (no Chinese alias in launcher labels, headers, copy, notifications, dialogs, or docs).
- **Package identity:** `com.wxwuming.carmate` (remote debug variant `com.wxwuming.carmate.rd`), repository `wxwuming/CarMate`.
- **Full redesign mandate:** Completely replace the incumbent card-stack / HyperOS blue-gradient visual style across the phone app (Connect / Settings / Diagnostics), secondary screens (Update, BtSnoop, SettingsContent, Dialogs), in-car dashboard, and app launcher icon.
- **MIT attribution:** Preserve upstream MIT notices in `LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES.md`, `DISCLAIMER.md`, and `DisclaimerContent.kt`.

## Evidence on Hand

- Live Android project at `D:\wuming\CarMate` with full protocol/media/session engine, 2,380+ passing JVM unit tests, and 114 passing remote-flavor unit tests.
- Real runtime telemetry available to display: 7-stage `ConnectionProgress` pipeline (`PRECHECK` -> `BLUETOOTH` -> `WIFI` -> `DISCOVERY` -> `PAIRING` -> `SETUP` -> `CARWITH` -> `STREAMING`), real-time resolution/FPS stats, target vehicle name/preset, Shizuku status, local Bluetooth identity status, audio routing state, and live log stream.

## Product Principles

1. **Glance first, act once:** Connection state, active link pipeline, and the single connect/disconnect control must read immediately under cabin sunlight or darkness.
2. **Progressive depth:** Keep everyday connection calm and immediate; layer receiver presets, auto-detection, settings, and deep diagnostics cleanly without dumping 20 cards on one screen.
3. **Real telemetry, never decoration:** Every indicator, meter, stage segment, and badge maps directly to live session or system state — zero fake gauges or decorative chrome.
4. **Honest native Android ergonomics:** Edge-to-edge insets, >= 48dp touch targets, first-class light and dark modes (WCAG AA >= 4.5:1), responsive portrait/landscape ergonomics, and predictable Back behavior.

## Accessibility & Inclusion

- Both Light and Dark color schemes must pass WCAG AA (`>= 4.5:1`) for all text/control contrast pairs (`UiTokenContrastTest`).
- Minimum 48×48dp interactive touch targets with generous spacing for in-car finger accuracy.
- Respect system font scaling (`sp`) and bilingual Simplified Chinese / English localization (`values/` and `values-en/`).
