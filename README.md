<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/media/hero-dark.jpg">
    <img src="docs/media/hero-light.jpg" alt="Liquidy — a home screen for Android that looks and moves like iOS 27" width="100%">
  </picture>
</p>

<p align="center">
  <a href="../../releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/janhurn9400/liquidy?style=flat-square&label=release&color=0A84FF"></a>
  <img alt="Android 13+" src="https://img.shields.io/badge/Android-13%2B-34C759?style=flat-square">
  <img alt="No root needed" src="https://img.shields.io/badge/root-optional-8E8E93?style=flat-square">
  <a href="LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-AF52DE?style=flat-square"></a>
</p>

<p align="center">
  <a href="#home">Home screen</a> ·
  <a href="#nc">Notification Center</a> ·
  <a href="#cc">Control Center</a> ·
  <a href="#volume">Volume</a> ·
  <a href="#install">Install</a>
</p>

**Liquidy is a complete launcher, not a theme or an icon pack.** It doesn't just look like the original, it *moves*
like it: every page swipe, folder, menu and pull-down is matched to the real thing — sizes, spacing, glass and spring
feel.

> Not affiliated with or endorsed by Apple. No Apple assets: the fonts are [Inter](docs/Inter-OFL.txt),
> [Playfair Display](docs/PlayfairDisplay-OFL.txt) and [Source Serif 4](docs/SourceSerif4-OFL.txt) (SIL OFL); glyphs,
> widgets and wallpapers are drawn in code; app icons come from Android or your icon pack.

<a id="measured"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/measured-dark.png">
  <img alt="Measured, not guessed" src="docs/media/headers/measured-light.png" width="100%">
</picture>

Every motion is rebuilt **frame by frame** from 60 fps screen recordings of the original: the moving edges are
tracked in every frame, a spring is fitted to them by least squares, and our own model is then checked against the
video, value for value, before it ships. More than 60 mechanics are done this way — page swipes, folders, edit mode and
its badges, app open and close, the Notification Center's sheet, cards and stacks, the Control Center's pull, pages and
resize, the volume bar — most of them within 1–2 pt of the original. Every fit, with its video segment and remaining
error, is listed in [`RESEARCH.md`](docs/RESEARCH.md); what has no recording yet is marked as estimated there.

*The clips below are recorded on an Android foldable emulator in Duo style — two pages side by side.*

<a id="home"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/home-dark.png">
  <img alt="A home screen that feels right" src="docs/media/headers/home-light.png" width="100%">
</picture>

<p align="center">
  <img src="docs/media/framed/pages.webp" alt="Swiping to the Today view and the App Library" width="49%">
  <img src="docs/media/framed/folder.webp" alt="A folder grows out of its icon and morphs back" width="49%">
</p>
<p align="center"><sub><b>Today view</b> on the left, <b>App Library</b> on the right &nbsp;·&nbsp; <b>Folders</b> grow out of their icon and morph back into it</sub></p>

<img align="right" src="docs/media/framed/edit.webp" alt="Edit mode: jiggling icons, dragging, reflow and a new folder" width="48%">

- Grid, dock, page dots and widgets exactly where you expect them
- **Edit mode** with jiggling icons, minus badges and smooth reflow — hold an app over another to make a folder; page
  overview to hide or reorder pages
- **Long-press menus** with your apps' real Android shortcuts
- **Search** for apps, contacts, settings, photos, files and quick calculations — pull down anywhere
- **Liquid Glass everywhere:** dock, folders, menus, search and widgets refract and light up what lies behind them,
  with the same *Clear ↔ Tinted* choice as the original — tuned to stay smooth on mid-range phones

<br clear="right">

<a id="nc"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/nc-dark.png">
  <img alt="Notification Center" src="docs/media/headers/nc-light.png" width="100%">
</picture>

<img align="right" src="docs/media/framed/nc.webp" alt="Pulling down the Notification Center and opening a stack" width="48%">

*Plugin.* Pull down from the top left — on the home screen or over any app — for a full lock screen:

- A huge glass **clock in six faces** — Sans, Rounded, Stencil, Didone, Serif and Rails — with weight, colour and
  height you choose
- **Notifications that behave like the original:** stacked per app, tap to fan them out, swipe left for *Options*
  and *Clear*, reply right from the card, push the list away for a clean lock screen and pull it back
- **Widgets** under the clock or at the bottom, flashlight and camera buttons
- **As many lock screens as you like** — gradients, colours, stripes, your photos — paired with your home screen in
  one tap

<br clear="right">

<a id="cc"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/cc-dark.png">
  <img alt="Control Center" src="docs/media/headers/cc-light.png" width="100%">
</picture>

<img align="right" src="docs/media/framed/cc.webp" alt="Pulling down the Control Center" width="48%">

*Plugin.* Wi-Fi, Bluetooth, flight mode, Focus, flashlight, brightness, volume and media in one glass panel.

- Rearrange and resize every control, spread them over several pages
- Add Android's **Quick Settings tiles**
- On foldables it unfolds from the status symbols — **even over other apps**

<br clear="right">

<a id="volume"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/volume-dark.png">
  <img alt="Volume" src="docs/media/headers/volume-light.png" width="100%">
</picture>

<p align="center">
  <img src="docs/media/framed/vol1.webp" alt="The big glass volume pill" width="32%">
  <img src="docs/media/framed/vol2.webp" alt="The slim bar while a button is held" width="32%">
  <img src="docs/media/framed/vol3.webp" alt="The bar stretched at full volume" width="32%">
</p>

*Plugin.* Press a volume button and a glass pill grows out of the screen edge right beside it. Keep pressing and it
turns into a slim bar that stretches at full and at silent; tap it to make it big again and slide to set the volume.
You place it next to your buttons once.

<a id="foldables"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/foldables-dark.png">
  <img alt="Made for foldables and tablets" src="docs/media/headers/foldables-light.png" width="100%">
</picture>

**Duo style:** two pages side by side with the dock along the edge when unfolded, one page when folded — scaled so
every device keeps the same proportions.

<p align="center">
  <img src="docs/media/framed/home.webp" alt="Home screen in Duo style" width="49%">
  <img src="docs/media/framed/today.webp" alt="Today view" width="49%">
  <img src="docs/media/framed/library.webp" alt="App Library" width="49%">
  <img src="docs/media/framed/nc2.webp" alt="Notification Center with an open stack" width="49%">
</p>

<a id="yours"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/yours-dark.png">
  <img alt="Make it yours" src="docs/media/headers/yours-light.png" width="100%">
</picture>

Icon packs (ADW/Nova format) and icon styles **Default, Dark, Clear and Tinted** · wallpaper editor with photo,
colour and gradient · your own fonts · weather, calendar, batteries, photos, reminders and clock widgets — plus any
Android widget, fitted to the original sizes.

<a id="plugins"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/plugins-dark.png">
  <img alt="Plugins" src="docs/media/headers/plugins-light.png" width="100%">
</picture>

The launcher stays lean. **Control Center**, **Notification Center** and **Volume** are optional plugins you add in
*Settings › Plugins* with one tap — no extra app, no store detour. Every plugin is **signed and checked** before it
loads and always matches your Liquidy version: when Liquidy updates, your plugins follow automatically.

Every plugin works **without root**. Small *+ Shizuku* / *+ Root* tags on each plugin show what they add — tap one
for a short explanation. With Shizuku or root, Liquidy also **unlocks itself once** (Android's secure-settings
permission): Night Light, Location and the volume bar's service then keep working after every restart, even when
Shizuku isn't running. Without either, one `adb` command from *Settings › Permissions › Unlock Once* does the same.

<a id="updates"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/updates-dark.png">
  <img alt="Always up to date" src="docs/media/headers/updates-light.png" width="100%">
</picture>

*Settings › About* checks GitHub for the newest release, shows what's new and installs it right inside the app —
your home screen, settings and plugins stay as they are.

<a id="quirks"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/quirks-dark.png">
  <img alt="Quirks" src="docs/media/headers/quirks-light.png" width="100%">
</picture>

Liquidy keeps the original's rules on by default (widgets in row pairs, four apps in the dock, only the first clock
face stretches …), because they are part of the look. *Settings › 🍎 Quirks* lets you relax each one:
**Widgets in Any Row**, **More Apps in Dock**, **Stretch Every Clock Face**.

<a id="install"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/install-dark.png">
  <img alt="Install" src="docs/media/headers/install-light.png" width="100%">
</picture>

Requires Android 13 or newer.

1. Download `liquidy-<version>.apk` from [Releases](../../releases/latest) and install it.
2. Follow the welcome flow, set Liquidy as your home app and pick the plugins you want.

**Optional – Animation Module (root/Magisk):** lets Liquidy open apps with its own zoom animation, like the original.
Install `liquidy-magisk.zip` in Magisk and reboot — *Settings › Advanced › Animation Module* explains it.

<a id="privacy"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/privacy-dark.png">
  <img alt="Privacy" src="docs/media/headers/privacy-light.png" width="100%">
</picture>

Everything runs on your device. Network is only used for weather (Open-Meteo), plugin downloads and update checks
(GitHub) and — if you turn them on — web search suggestions. All permissions are optional and each one is explained
in *Settings › Permissions*. Problems? *Settings › Advanced › Report a Problem* — nothing is sent without you.

<a id="dev"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/dev-dark.png">
  <img alt="For developers" src="docs/media/headers/dev-light.png" width="100%">
</picture>

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Judge performance only with a release build (`./gradlew :app:assembleRelease`). A small **Notification Tester** app
(`./gradlew :notiftest:installDebug`) posts all kinds of notifications to try the Notification Center.
Docs: [`ARCHITECTURE.md`](docs/ARCHITECTURE.md), [`PLUGINS.md`](docs/PLUGINS.md), measured values in
[`RESEARCH.md`](docs/RESEARCH.md), glass rendering and performance in [`GLASS.md`](docs/GLASS.md).

Built by [janhurn9400](https://github.com/janhurn9400) with AI pair programming (Claude). Early preview (0.x) —
expect rough edges, and please report what you find.

## License

[GPL-3.0](LICENSE) — forks and improvements are welcome; anything built on this code and distributed must stay open
source under the same license. The fonts Inter, Playfair Display and Source Serif 4 are under the SIL Open Font License
([Inter](docs/Inter-OFL.txt), [Playfair Display](docs/PlayfairDisplay-OFL.txt), [Source Serif 4](docs/SourceSerif4-OFL.txt)).
