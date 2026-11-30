# Liquidy plugins — plan

Goal (user, 2026-11-30): a lean base launcher; the Control Center (Liquidy-CC) and the Notification Center
(Liquidy-NC) are optional plugins the user downloads inside the app (Settings › Plugins and a setup step) with a
progress display — no browser, no APK install dialog. Once installed they stay as tightly wired into the home screen as
today.

## Principle: one build, one version ("lockstep")

App and plugins are built **together from this repository, in one Gradle build, with one version number**.
A plugin ZIP only ever runs in the app build it was made with. That is what makes "tightly wired" safe:

- the plugin's code calls the app's classes directly (release builds are not minified — `isMinifyEnabled = false` —
  so class and method names are stable within a build);
- it uses the app's resources (strings, drawables) by their R ids, which are identical within one build;
- Compose / Kotlin / AndroidX exist exactly once — in the app; the plugin is compiled against them `compileOnly`.

No public plugin API to keep stable, no third-party plugins (only ours, signed).

## Modules

| Module | Contents |
|---|---|
| `:core` (Android library) | everything shared: `design/`, `motion/`, `glass/`, `tuning/`, `data/` (minus CC/NC-only parts), `ui/common`, the home screen's host hooks |
| `:app` | the launcher shell (`MainActivity`, home, library, search, settings …) → depends on `:core` |
| `:plugin-cc` | `ui/control/*`, `data/SystemControls`, `CcLayoutStore`, `QsTiles`, `PowerMenu`, `StatusOverlay` CC parts — `compileOnly(project(":core"))` |
| `:plugin-nc` | `ui/notifications/*`, `data/NotificationStore`, `LockStyle`, `TestNotifications` — `compileOnly(project(":core"))` |

The `NotificationListenerService` and `AccessibilityService` stay declared in the app's manifest (Android needs them
there) but are thin: they forward to the plugin when it is loaded (badges keep working without NC).

Host hooks in `:core` (`PluginHost`): the home screen asks `Plugins.cc` / `Plugins.nc` (null = not installed) for
`model(scope)`, `Content(...)`, and the gesture entry points it uses today (`pull`, `release`, `back`, `open`). Without
a plugin, the top-left / top-right pulls fall back to Android's shade.

## Build & release (GitHub Actions on every tag)

One workflow builds and uploads, with the same version:

- `liquidy.apk` (base app, release build, debug key as today)
- `liquidy-cc.zip`, `liquidy-nc.zip`: `classes.dex` (d8 of the plugin module), `plugin.json`
  (`id`, `version`, `appVersionCode`, `sha256`), assets; signed with an Ed25519 key (public key baked into the app,
  private key only in the CI secrets)
- `plugins.json` (index: per plugin version, size, sha256, signature, changelog)
- `liquidy-magisk.zip` as today

All three are rebuilt on every release, even if only one changed — simple and always consistent.

**Plugin-only fixes** (no app change): a release with the same `appVersionCode` and a higher plugin revision
(e.g. `0.12.0-nc.1`) — only the ZIP is uploaded; installed apps of that version pick it up.

## In the app

1. **Download**: Settings › Plugins (and a setup step "Control Center / Notification Center — get now?"): a card
   per plugin, "Get" → progress ring (OkHttp/HttpURLConnection stream with byte progress) → verify signature + sha256
   → extract to `filesDir/plugins/<id>/<version>/` → dex `setReadOnly()` (Android 14+) → load with `DexClassLoader`
   (parent = app class loader) → "Installed", the feature is live immediately (no restart).
2. **App update**: after an update the stored plugins no longer match `appVersionCode` → the app fetches the matching
   ZIPs right away in the background (progress in Settings; the feature is off for those seconds). Network missing →
   retried; a small notice in Settings.
3. **Plugin updates**: the app checks `plugins.json` once a day (and when Settings opens). A newer revision for this
   app version → badge on Settings › Plugins + an optional notification "Control Center update available" with the
   changelog; "Update" or automatic updates (toggle, default on).
4. **Remove**: "Remove" deletes the folder and falls back to Android's shade / no lock face.
5. **Play Store build** (later): code download is not allowed there → a `play` flavour bundles both plugins; the
   Plugins page only switches them on/off.

## Development

- Debug builds load `:plugin-cc` / `:plugin-nc` directly (flavour `dev`, `implementation` instead of download) →
  edit, build, install exactly as today; the emulator workflow in CLAUDE.md doesn't change.
- `./gradlew :plugin-nc:pluginZip` builds a signed test ZIP; `adb push` + a debug intent installs it to test the
  download path without a release.

## Phases

1. **Spike** — `:core` split skeleton, `PluginHost`, a trivial test plugin ZIP downloaded from a local URL, verified,
   loaded and shown. Decide go / no-go.
2. **NC as plugin** (fewer hooks: pull top-left, back, home) — move `ui/notifications`, keep badges in the app.
3. **CC as plugin** (more hooks: status column, overlay over apps, power menu, QS tiles).
4. **Release workflow** — CI builds + signs the three files and `plugins.json`.
5. **In-app UX** — Settings › Plugins, setup step, progress, update checks, notification, remove.
6. **Play flavour** (only if a Play release is planned).

Risks: the `:core` split touches many files (mechanical but large — best done in one go between feature work);
Compose across class loaders works only because Compose exists once (parent class loader) — verified in phase 1.
