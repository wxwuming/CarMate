# CarMate Design System — Mineral & Obsidian Console

## Visual World

CarMate uses a **Scandinavian-industrial automotive console** design system (Mineral & Obsidian Console) inspired by minimalist EV cockpit switchgear. It deliberately replaces generic mobile card stacks and blue gradient bubbles with full-bleed architectural surfaces, 1dp hairline dividers, live hardware bridge telemetry, and an anchored bottom thumb-zone master actuator.

- **Brand Name:** Strictly **CarMate** across all UI surfaces, launcher labels, notifications, dialogs, and docs.
- **Mode:** Operate (native Android Views, light & dark first-class).

## Color Tokens (`colors_ui.xml` / `values-night/colors_ui.xml`)

Every text/control pair meets or exceeds WCAG AA (`>= 4.5:1`), enforced continuously by `UiTokenContrastTest`.

| Role | Daylight (Mineral Stone) | Night (Anodized Obsidian) | Usage |
| --- | --- | --- | --- |
| `ui_bg` | `#F3F2EE` | `#0B0D10` | Primary ground |
| `ui_card` | `#FAF9F6` | `#13161B` | Flat hairline-ruled bands, sheets, dock |
| `ui_field` | `#E8E6DF` | `#1C2027` | Recessed inputs, chips, switch tracks |
| `ui_track` | `#D5D1C7` | `#292E37` | 1dp architectural hairline dividers & borders |
| `ui_text` | `#141618` | `#F0F2F5` | Primary ink |
| `ui_text_secondary` | `#545961` | `#949CA8` | Supporting labels, monochrome row icons |
| `ui_accent` | `#D45217` | `#F0642A` | Signal Copper live indicators & active rail |
| `ui_accent_fill` | `#BF420B` | `#C2410C` | Primary Connect actuator & active switch track |
| `ui_accent_text` | `#A83808` | `#FF8A54` | High-contrast copper text labels & links |
| `ui_ok` / `ui_ok_text` | `#168A5B` / `#0F6E47` | `#2BD185` / `#46E09A` | Emerald live link & completed pipeline stages |
| `ui_error` / `ui_error_text` | `#D6302C` / `#B0211D` | `#F25757` / `#FF7A7A` | Disconnect outline & failure states |
| `ui_warn` / `ui_warn_text` | `#C97A0A` / `#8A5100` | `#F5A623` / `#FFBE55` | Pending readiness & borrowed screen alerts |

## Layout Architecture & Components

1. **Two-Zone Link Console (`activity_main.xml` Tab 0):**
   - **Full-Bleed Recessed Link Stage (`bg_hero`):** Edge-to-edge recessed instrument surface with left-aligned status headline, square LED status detent, live Canvas `LinkConsoleView` (Phone/CarWith ↔ CarPlay bridge topology with animated copper/emerald signal conduit), 7-stage `StepperView` (4dp rectangular segments), and horizontal monospace telemetry strip (`heroStats`, `audioTag`, `btnVideoSource`).
   - **Flat Hairline-Ruled Lists (`bg_card`):** Full-width flat `ui_card` bands separated by 1dp `ui_track` hairlines and `52dp` inset row dividers. Zero rounded bubble cards; zero repetitive icon-tile boxes.
   - **Thumb-Zone Master Connect Dock (`masterActionDock`):** Permanently anchored above the bottom navigation bar on Tab 0, holding the 52dp Signal Copper `ctaButton` (`8dp` radius) for effortless one-handed operation.
2. **Bottom Navigation (`tabBar`):** Precision `2.5dp` Signal Copper top-edge indicator rail (`bg_tab_pill`) on `ui_card` with `1dp` top hairline.
3. **Controls & Switchgear:**
   - Primary buttons: flat Signal Copper fill, `8dp` corners (`bg_cta_fill` / `ui_btn_primary`).
   - Secondary buttons: crisp `1dp` hairline outlined `ui_card`, `6dp`–`8dp` corners (`bg_btn_tonal` / `ui_btn_secondary`).
   - Switches: rectangular automotive rocker track (`5dp` corners) with `3dp` machined detent thumb (`ui_sw_track` / `ui_sw_thumb`).
   - Monospace terminals (`bg_console`): dark obsidian `#0C0E12` with `#6AE3AA` output in both light and dark modes.
4. **In-Car Cockpit (`DashboardPalette` + `CarDashboardActivity`):** Mirrors the exact Mineral Stone / Anodized Obsidian palette, `1dp` hairline-bordered `8dp`–`10dp` machined controls, Signal Copper primary media accent, and monospace cockpit clock.
