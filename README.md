<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/media/hero-dark.webp">
    <img src="docs/media/hero-light.webp" alt="Liquidy — a home screen for Android that looks and moves like iOS 27" width="100%">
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
  <a href="#plugins">Plugins</a> ·
  <a href="#yours">Customise</a> ·
  <a href="#install">Install</a>
</p>

Liquidy is an Android launcher that looks and behaves like the iOS 27 home screen — the layout, the Liquid Glass and
the way things move. It replaces your home screen; your apps stay Android apps. Works on phones, and on foldables and
tablets with two pages side by side.

<sub>Not affiliated with Apple. No Apple assets: fonts are Inter, Playfair Display and Source Serif 4 (SIL OFL),
glyphs, widgets and wallpapers are drawn in code, app icons come from Android or your icon pack.</sub>

<a id="home"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/home-dark.png">
  <img alt="Home screen" src="docs/media/headers/home-light.png" width="100%">
</picture>

<p align="center">
  <img src="docs/media/framed/pages.webp" alt="Swiping to the Today view and the App Library" width="49%">
  <img src="docs/media/framed/folder.webp" alt="A folder grows out of its icon and morphs back" width="49%">
</p>
<p align="center"><sub>Today view on the left, App Library on the right &nbsp;·&nbsp; folders open out of their icon</sub></p>

<img align="right" src="docs/media/framed/edit.webp" alt="Edit mode: jiggling icons, dragging, reflow and a new folder" width="48%">

- **Edit mode:** hold an icon, drag it anywhere, the others make room. Drop it on another app to make a folder.
- **Today view** with widgets on the left, **App Library** with automatic categories on the right.
- **Search:** pull down anywhere — apps, contacts, settings, files, quick maths.
- **Long-press an app** for its shortcuts.
- **Liquid Glass** on the dock, folders, menus and widgets: it bends and lights up what's behind it.

<br clear="right">

<a id="plugins"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/plugins-dark.png">
  <img alt="Plugins" src="docs/media/headers/plugins-light.png" width="100%">
</picture>

Three optional extras. Add them with one tap in *Settings › Plugins* — no extra app to install, and they update
together with Liquidy. All three work without root.

### Notification Center

<img align="right" src="docs/media/framed/nc.webp" alt="Pulling down the Notification Center and opening a stack" width="48%">

Pull down from the top left — on the home screen or over any app.

- Notifications grouped by app: tap a stack to open it, swipe left to clear, reply from the card
- A big glass clock in six styles, on a lock screen with its own wallpaper and widgets
- Flashlight and camera buttons

*Replaces:* Android's notification shade.

<br clear="right">

### Control Center

<img align="right" src="docs/media/framed/cc.webp" alt="Pulling down the Control Center" width="48%">

Pull down from the top right.

- Wi-Fi, Bluetooth, flight mode, Focus, flashlight, brightness, volume, media
- Move and resize every control, add Android's Quick Settings tiles
- On foldables it opens from the status icons, also over other apps

*Replaces:* Android's quick settings.

<br clear="right">

### Volume

<p align="center">
  <img src="docs/media/framed/vol-buttons.webp" alt="Pressing the volume buttons: the glass pill, the slim bar, stretching at full volume" width="36%">
  &nbsp;&nbsp;
  <img src="docs/media/framed/vol-drag.webp" alt="A finger on the slim bar turns it into the big pill and drags the volume" width="36%">
</p>
<p align="center"><sub>With the buttons &nbsp;·&nbsp; with a finger on the bar</sub></p>

Press a volume button and a glass bar appears right next to it. Tap it to make it big and slide to set the volume.
You place it beside your device's buttons once, during setup.

*Replaces:* Android's volume panel.

**Root or Shizuku?** Not needed. With one of them, a few extras work without asking: switches like mobile data in the
Control Center, hiding Android's own status bar, and keeping the plugins' background service on after a restart. Each
plugin card in Settings shows what it adds — tap its *+ Shizuku* / *+ Root* tag for the details.

<a id="foldables"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/foldables-dark.png">
  <img alt="Made for foldables and tablets" src="docs/media/headers/foldables-light.png" width="100%">
</picture>

Unfolded you get two pages side by side with the dock along the edge, folded one page — scaled so every screen keeps
the same proportions.

<p align="center">
  <img src="docs/media/framed/home.webp" alt="Home screen in Duo style" width="49%">
  <img src="docs/media/framed/today.webp" alt="Today view" width="49%">
  <img src="docs/media/framed/library-category.webp" alt="App Library: a category opens out of its tile and folds back" width="49%">
  <img src="docs/media/framed/nc2.webp" alt="Notification Center with an open stack" width="49%">
</p>

<a id="yours"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/yours-dark.png">
  <img alt="Customise" src="docs/media/headers/yours-light.png" width="100%">
</picture>

- **Icons:** icon packs (ADW/Nova format), styles Default, Dark, Clear and Tinted
- **Wallpaper editor:** photo, colour or gradient
- **Widgets:** weather, calendar, batteries, photos, reminders, clocks — and any Android widget
- **Fonts:** pick a system font or add your own
- **🍎 Quirks:** Liquidy follows the original's rules by default (four apps in the dock, widgets in pairs of rows …).
  *Settings › 🍎 Quirks* lets you turn each one off.

<a id="install"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/install-dark.png">
  <img alt="Install" src="docs/media/headers/install-light.png" width="100%">
</picture>

1. Download `liquidy-<version>.apk` from [Releases](../../releases/latest) and install it (Android 13 or newer).
2. Open it and set it as your home app.
3. Pick the plugins you want during setup — or later in *Settings › Plugins*.

That's it: everything works without root. Updates install from *Settings › About*; your layout and plugins stay.

**Optional — Shizuku or root.** Lets the plugins do a little more on their own (see [Plugins](#plugins)): the Control
Center flips Wi-Fi, Bluetooth, mobile data and flight mode directly, and Liquidy *unlocks itself once* so Night Light,
Location and the volume bar keep working after every restart. No root and no Shizuku? *Settings › Permissions ›
Unlock Once* copies the one `adb` command that does the same.

**Optional — Animation Module (Magisk).** `liquidy-magisk.zip` lets Liquidy open and close apps with the original's
zoom instead of Android's. *Settings › Advanced › Animation Module* explains it.

<a id="measured"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/measured-dark.png">
  <img alt="How the motion is matched" src="docs/media/headers/measured-light.png" width="100%">
</picture>

Each animation is measured from 60 fps screen recordings of the original: the moving edges are tracked frame by frame,
a spring is fitted to them, and Liquidy's version is checked against the same frames. Most land within 1–2 pt. The
values, with the video they come from, are in [`RESEARCH.md`](docs/RESEARCH.md); anything not measured yet is marked
as estimated.

<a id="privacy"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/privacy-dark.png">
  <img alt="Privacy" src="docs/media/headers/privacy-light.png" width="100%">
</picture>

Everything runs on your device. The network is only used for weather (Open-Meteo), plugin downloads and update checks
(GitHub) and, if you turn them on, web search suggestions. Every permission is optional and explained in
*Settings › Permissions*. Found a problem? *Settings › Advanced › Report a Problem* — nothing is sent without you.

<a id="dev"></a>
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/headers/dev-dark.png">
  <img alt="For developers" src="docs/media/headers/dev-light.png" width="100%">
</picture>

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Judge performance with a release build (`./gradlew :app:assembleRelease`). `./gradlew :notiftest:installDebug`
installs a small app that posts test notifications. More in [`ARCHITECTURE.md`](docs/ARCHITECTURE.md),
[`PLUGINS.md`](docs/PLUGINS.md), [`RESEARCH.md`](docs/RESEARCH.md) and [`GLASS.md`](docs/GLASS.md).

Built by [janhurn9400](https://github.com/janhurn9400) with AI pair programming (Claude). Early preview (0.x) — please
report what you find.

## Support

Liquidy is free and open source. If you like it, you can [buy me a coffee](https://buymeacoffee.com/janhurn9400). It's entirely voluntary and unlocks nothing extra.

## License

[GPL-3.0](LICENSE). Forks are welcome; anything built on this code and distributed must stay open source under the
same license. Fonts: [Inter](docs/Inter-OFL.txt), [Playfair Display](docs/PlayfairDisplay-OFL.txt),
[Source Serif 4](docs/SourceSerif4-OFL.txt) (SIL Open Font License).
