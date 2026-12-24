# CarMate Brand Assets

The **CarMate** mark follows the **Airy Minimalist（简约轻盈）** design system (see [`DESIGN.md`](../../DESIGN.md)):
a cloud-white to mist field (`#FFFFFF → #F1F7F9 → #E1EFF3`), a quiet Horizon Teal halo (`#0E7C90` at 9%),
an obsidian C-arc (`#161B22`) reading as the cabin horizon, a Horizon Teal bridge-and-chevron flow arrow
(`#0E7C90`), and a Sage Mint anchor dot (`#168A62`) for the live link. The palette comes from
`app/src/main/res/values/colors_ui.xml` (`ui_text`, `ui_accent`, `ui_ok`).

## Mark anatomy

- **Background layer (108 × 108dp):** diagonal gradient from `(18, 8)` to `(94, 102)` and a 1.2dp Horizon Teal
  halo ring centered at `(54, 54)` with radius 29 (`strokeAlpha 0.09`). The ring's outer edge (`r 29.6`) stays
  inside the 66dp adaptive safe circle, so circular and squircle launcher masks never clip it.
- **Foreground layer (108 × 108dp):** a 47 × 40 mark optically centered inside the halo (all paths shifted
  `translateX="2.5"`): rounded C-arc (`#161B22`, 6.2 stroke, round caps/joins), Horizon Teal link line and
  forward chevron (`#0E7C90`, 5.4 stroke, round caps/joins), and a Sage Mint anchor dot (`#168A62`, radius 3.6
  at `45, 54`). All strokes remain inside the 66dp safe circle.
- **Monochrome layer:** on Android 13+ the foreground layer is reused as `monochrome`; the system drops the
  background and tints the silhouette for themed icons.

## Files

- [carmate-icon.svg](carmate-icon.svg) — master vector artwork (`viewBox 0 0 108 108`) with a rounded-square
  tile (`x/y 4`, `100 × 100`, `rx 24`, `#DCE6EB` 1.5 hairline) for standalone display.
- [carmate-icon.png](carmate-icon.png) — 512 × 512 export rendered from the master SVG.
- `app/src/main/res/drawable/ic_launcher_background.xml` — adaptive background layer.
- `app/src/main/res/drawable/ic_launcher_foreground.xml` — adaptive foreground layer (also the monochrome layer).
- `app/src/main/res/drawable/ic_carmate_badge.xml` — 24dp in-app emblem built on theme tokens
  (`@color/ui_text`, `@color/ui_accent`, `@color/ui_ok`).
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `app/src/main/res/mipmap-anydpi-v33/ic_launcher.xml`
  — adaptive icon declarations; `AndroidManifest.xml` points both `icon` and `roundIcon` at `@mipmap/ic_launcher`.
