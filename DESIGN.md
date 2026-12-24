# CarMate Design System — Airy Minimalist (简约轻盈)

## Visual Direction
CarMate uses a **Jetpack Compose + Material 3 Airy Minimalist** design system engineered for effortless readability before driving and calm low-glare legibility at night:

- **Daylight (Cloud & Mist):** Soft mist canvas (`#F6F8FA`), crisp paper surfaces (`#FFFFFF`), whisper-thin 1dp hairline borders (`#E3E9EF`), surgical Horizon Teal accent (`#0E7C90` / fill `#0B6E7F`), and Sage Mint live-connected tone (`#168A62`).
- **Night (Midnight Mist):** Calm slate-mist ground (`#0E1116`), lifted panel (`#151921`), soft hairline dividers (`#262D3A`), Luminous Mist Teal accent (`#38B2C6` / fill `#0F7A8C`), and gentle Sage Mint (`#34C78A`).
- **Accessibility:** Every foreground/background token pair in `values/colors_ui.xml` and `values-night/colors_ui.xml` meets **WCAG AA >= 4.5:1**, continuously guarded by `UiTokenContrastTest`.

## Navigation & Information Architecture
- **Adaptive Shell (`CarMateApp`):** Clean 4-destination bottom `NavigationBar` in portrait, switching automatically to a compact `NavigationRail` on landscape/wide viewports (`>= 680dp`).
  1. **Drive (驾驶台):** Single-focus launch screen with breathing `LiveLinkOrbCanvas`, active target vehicle pill, interactive `Ready X/4` checklist bottom sheet, live FPS/audio telemetry, 7-stage handshake bar, and anchored primary action pill.
  2. **Garage (车库):** Paired target head unit, auto-detection wizard, vehicle preset, hotspot SSID & WLAN shortcut, car audio channel, Internet priority, Shizuku helper, and local Bluetooth MAC identity.
  3. **Lab (诊断):** Redacted diagnostics export card (recent / full history), CarWith self-test, External HU probe, Notification access, BtSnoop HCI analyzer, raw HID log toggle, interactive filterable Compose log console, and collapsible Shell state inspector.
  4. **Settings (设置):** Featured entry to simplified tiered Car Display & Audio Settings, Driving experience (Always-on dimmer, instant dim, auto-play music), App Appearance Theme (`System / Light / Dark`), Language selector, In-app Updater, and Disclaimer.

## Tiered Car Display & Audio Settings (`CarDisplaySettingsScreen`)
- **Tier 1 (日常显示与连接):** Auto-connect on BT, Resolution scale slider + 75%/100%/125% quick presets, Target FPS (30/60), Phone physical screen-off, and verified Screen Handoff video behavior (`Pause / Keep sending / Release`).
- **Tier 2 (声音与座舱主题):** Default audio mode, Navigation music ducking slider, Music base attenuation slider, and Built-in Cockpit Theme (shown only when Dashboard video source is selected).
- **Tier 3 (车机兼容与实验项 — Collapsed by default):** Plain-language troubleshooting toggles with one-tap **Reset to Recommended Defaults**; Chery and Volkswagen brand-specific items appear dynamically only when the corresponding vehicle preset is active. Shizuku main media audio capture is enabled automatically when Shizuku is ready.

## Built-in Car Dashboard (2026-12-20)

The encoder-display dashboard remains native Android Views and uses the same Airy Minimalist day/night semantic palette.
The background is a solid surface. Navigation owns the main content area; a music sidebar appears only when both available
width and height can accommodate the current font scale. Compact dashboards place music in the scrollable home content.
The persistent control rail grows with font scale and scrolls vertically on short displays. Application choices use full-width,
content-height buttons. All interactive controls retain at least 48dp targets.

System SIM measurements drive signal bars; unavailable readings use an explicit unknown state. Signal collection, measurement
freshness, vector drawing, music rendering and responsive layout live in separate modules, sharing one widget/theme factory.
Configuration changes rebuild layout while saving the current application; day/night color changes update in place.
Source review is complete; actual day/night rendering, larger text and vehicle interaction require device verification.
