# Liquidy

**An iOS 27–inspired home screen for Android — with Liquid Glass, a lock screen Notification Center and a Control Center.**

Liquidy is a complete launcher, not a theme or an icon pack. It doesn't just look like the original, it *moves* like
it: every page swipe, folder, menu and pull-down is matched to the real thing — sizes, spacing, glass and spring feel.

> Not affiliated with or endorsed by Apple. No Apple assets: the fonts are [Inter](docs/Inter-OFL.txt),
> [Playfair Display](docs/PlayfairDisplay-OFL.txt) and [Source Serif 4](docs/SourceSerif4-OFL.txt) (SIL OFL); glyphs,
> widgets and wallpapers are drawn in code; app icons come from Android or your icon pack.

## Measured, not guessed

Every motion is rebuilt **frame by frame** from 60 fps screen recordings of the original: the moving edges are
tracked in every frame, a spring is fitted to them by least squares, and our own model is then checked against the
video, value for value, before it ships. More than 60 mechanics are done this way — page swipes, folders, edit mode and
its badges, app open and close (including the home screen blurring and darkening behind the app), the Notification
Center's sheet, cards and stacks, the Control Center's pull, pages and resize, the volume bar — most of them within
1–2 pt of the original. Every fit, with its video segment and remaining error, is listed in
[`RESEARCH.md`](docs/RESEARCH.md); what has no recording yet is marked as estimated there, not passed off as measured.

## What you get

### 🏠 A home screen that feels right
- Grid, dock, page dots and widgets exactly where you expect them — drag, drop and rearrange across pages
- **Edit mode** with jiggling icons, minus badges and smooth reflow; page overview to hide or reorder pages
- **Folders** that grow out of their icon and morph back into it; create one by holding an app over another
- **Long-press menus** with your apps' real Android shortcuts
- **Today view** on the left, **App Library** on the right with smart categories and an A–Z list
- **Search** for apps, contacts, settings, photos, files and quick calculations — pull down anywhere

### 💧 Liquid Glass everywhere
Dock, folders, menus, search and widgets are real glass: they refract and light up what lies behind them, with the
same *Clear ↔ Tinted* choice as the original. Tuned to stay smooth on mid-range phones.

### 🔔 Notification Center (plugin)
Pull down from the top left for a full lock screen:
- A huge glass **clock in six faces** — Sans, Rounded, Stencil, Didone, Serif and Rails — with weight, colour and
  height you choose
- **Notifications that behave like the original:** stacked per app, tap to fan them out, swipe left for *Options* and
  *Clear*, reply right from the card, push the list away for a clean lock screen and pull it back
- **Widgets** under the clock or at the bottom, flashlight and camera buttons
- **As many lock screens as you like** — gradients, colours, stripes, your photos — paired with your home screen in
  one tap

### 🎛️ Control Center (plugin)
Wi-Fi, Bluetooth, flight mode, Focus, flashlight, brightness, volume and media in one glass panel. Rearrange and
resize every control, and add Android's Quick Settings tiles. On foldables it unfolds from the status symbols — even
over other apps.

### 🔊 Volume (plugin)
Press a volume button and a glass pill grows out of the screen edge right beside it. Keep pressing and it turns into a
slim bar that stretches at full and at silent; tap it to make it big again and slide to set the volume. You place it
next to your buttons once.

### 📱 Made for foldables and tablets too
**Duo style:** two pages side by side with the dock along the edge when unfolded, one page when folded — scaled so
every device keeps the same proportions.

### 🎨 Make it yours
Icon packs (ADW/Nova format) and icon styles **Default, Dark, Clear and Tinted** · wallpaper editor with photo,
colour and gradient · your own fonts · weather, calendar, batteries, photos, reminders and clock widgets — plus any
Android widget, fitted to the original sizes.

## Plugins: take only what you want

The launcher stays lean. **Control Center**, **Notification Center** and **Volume** are optional plugins you add in
*Settings › Plugins* with one tap — no extra app, no store detour. Every plugin is **signed and checked** before it
loads and always matches your Liquidy version: when Liquidy updates, your plugins follow automatically.

Every plugin works **without root**. Small *+ Shizuku* / *+ Root* tags on each plugin show what they add — tap one
for a short explanation. With Shizuku or root, Liquidy also **unlocks itself once** (Android's secure-settings
permission): Night Light, Location and the volume bar's service then keep working after every restart, even when
Shizuku isn't running. Without either, one `adb` command from *Settings › Permissions › Unlock Once* does the same.

## Always up to date

*Settings › About* checks GitHub for the newest release, shows what's new and installs it right inside the app —
your home screen, settings and plugins stay as they are.

## 🍎 Quirks — the original's rules, your choice

Liquidy keeps the original's rules on by default (widgets in row pairs, four apps in the dock, only the first clock
face stretches …), because they are part of the look. *Settings › 🍎 Quirks* lets you relax each one:
**Widgets in Any Row**, **More Apps in Dock**, **Stretch Every Clock Face**.

## Install

Requires Android 13 or newer.

1. Download `liquidy-<version>.apk` from [Releases](../../releases/latest) and install it.
2. Follow the welcome flow, set Liquidy as your home app and pick the plugins you want.

**Optional – Animation Module (root/Magisk):** lets Liquidy open apps with its own zoom animation, like the original.
Install `liquidy-magisk.zip` in Magisk and reboot — *Settings › Advanced › Animation Module* explains it.

## Privacy

Everything runs on your device. Network is only used for weather (Open-Meteo), plugin downloads and update checks
(GitHub) and — if you turn them on — web search suggestions. All permissions are optional and each one is explained
in *Settings › Permissions*. Problems? *Settings › Advanced › Report a Problem* — nothing is sent without you.

## For developers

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
