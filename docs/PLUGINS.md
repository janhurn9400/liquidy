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

Decided 2026-11-30 (after phase 1): **no big `:core` split.** A plugin is compiled `compileOnly` against the app's own
compiled release classes + its `R.jar` (packed by the plugin module's `appClassesJar` task), so it calls any app class
directly — glass, fonts, Motion, DesignTokens, widgets' weather/calendar code stay where they are. Only the plugin's
own feature code moves. (A `:core` split would have meant moving about half the app.)

| Module | Contents |
|---|---|
| `:app` | everything shared + the launcher shell; the hook interfaces (`plugins/NcHooks.kt`, `plugins/CcHooks.kt`); `PluginInstaller`; `SystemControls`, `PowerMenu`, `StatusOverlay`, the services |
| `:core` | only `PluginHost` / `LiquidyPlugin` / `Plugins` (from the spike) |
| `:plugin-nc` | `ui/notifications/*`, `data/LockStyle` (packages unchanged) |
| `:plugin-cc` | `ui/control/*`, `data/CcLayoutStore`, `data/QsTiles` (packages unchanged) |
| `:plugin-vol` | `ui/volume/*`: the volume bar (VolumeHud) + its setup (VolumeSetup, VolumePosition); hooks `plugins/VolHooks.kt`, keys from `data/PowerButtonService` |
| `:plugin-test` | the phase-1 spike plugin |

Rules that follow from it:
- **Debug builds compile the plugin sources straight into the app** (`app/build.gradle.kts`: the debug source set adds
  `../plugin-nc/src/main/java` and `../plugin-cc/src/main/java`) → editing the NC/CC works exactly as before: edit, `assembleDebug`, install.
  `-PbundlePlugins=false` builds a debug app without them.
- The app never names a plugin class directly, only the hook interfaces; `PluginInstaller.loadAll` registers the bundled
  entry class (debug) or loads the installed ZIP (release) at app start.
- App code a plugin uses must not be `internal` (Kotlin modules) — make it public.
- R ids get inlined into the plugin: fine, because a ZIP only runs in the app build it was made with (lockstep check
  on `appVersionCode`).
- `NotificationStore`, `TestNotifications` and the listener service stay in the app (badges work without the NC).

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

- Debug builds compile `:plugin-nc` (later `:plugin-cc`) sources directly into the app → edit, build, install exactly
  as today; the emulator workflow in CLAUDE.md doesn't change.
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

## Phase 1 result (spike, 2026-11-30): GO

Built and verified in the emulator (debug build, Android 17 image):

- `:core` (Android library, namespace `io.github.janhurn9400.liquidy.core`) with `plugin/PluginHost.kt`:
  `PluginHost` (context, appVersionCode, close), `LiquidyPlugin` (id, onLoad, `@Composable Content`), `Plugins.loaded`
  (observable map). `:app` depends on it with `implementation`.
- `:plugin-test`: `compileOnly(project(":core"))` + `compileOnly` Compose. `./gradlew :plugin-test:pluginZip` →
  `plugin-test/build/plugin/liquidy-test.zip` (≈ 9.5 KB). Logic shared in `gradle/plugin-zip.gradle.kts`: classes.jar
  from the release AAR → d8 (taken from AGP's builder jar; the SDK build-tools d8 is too old for Kotlin 2.4 metadata
  and warns) → `plugin.json` + `plugin.sig` (Ed25519 over the exact plugin.json bytes; plugin.json holds the dex
  sha256). The dex contains only the plugin's 6 classes — no Compose/Kotlin/core.
- Test key: `tools/plugin-keys/TEST-ONLY-ed25519.pk8.b64` (public in the repo, accepted only by debug builds;
  `PluginKeys.RELEASE` is empty until phase 4). `-PpluginSigningKey=<file>` overrides it.
- App (`plugins/PluginInstaller.kt`): URLConnection download with byte progress (state for the UI) → optional ZIP sha256
  (from plugins.json later) → only the three known entries are read (no paths from the ZIP) → signature → id/version
  whitelist regex → `appVersionCode` must equal the running app's → dex sha256 → write to
  `filesDir/plugins/<id>/<version>/classes.dex` via a temp dir, `setReadOnly()`, old versions deleted →
  `DexClassLoader(parent = app class loader)` → entry class instantiated → `Plugins.loaded[id]`. Ed25519 verification is
  our own (`plugins/Ed25519.kt`, RFC 8032 reference) because the platform provider lacks Ed25519 on API 33; ≈ 20–90 ms.
- Debug intent (debug builds; cleartext allowed only for 10.0.2.2/localhost via `src/debug` network security config):
  `adb shell am start -n io.github.janhurn9400.liquidy/.MainActivity --es testplugin http://10.0.2.2:8765/liquidy-test.zip [--es testpluginsha <sha>]`
  (serve with `python3 -m http.server 8765 --bind 127.0.0.1` in `plugin-test/build/plugin`).

Proven: the plugin's Composable renders inside the app's composition (state, `clickable`, `LaunchedEffect`,
`Animatable` spring), reads a `:core` string via `core.R` (R ids resolve across class loaders), and calls back into the
host (`close()`). Rejected as expected: modified plugin.json (signature invalid), modified dex (sha256 mismatch), wrong
ZIP sha256.

Open for later phases: not yet tried in a release build (no release key yet — needs phase 4's key or a temporary
debug-key override); the app version for plugins is read from `app/build.gradle.kts` by regex (phase 4: one shared
version property); plugin `R` resources of its own are not supported (plugins use `:core`/app resources, as planned).

## Phase 2 result (2026-11-30): NC is a plugin

- `ui/notifications/*` + `data/LockStyle.kt` moved to `plugin-nc/` (git mv, packages unchanged). Entry
  `NotificationCenterPlugin` (implements `NcPlugin`); `NotificationCenterModel` implements `NcModel`.
- Hooks (`app/…/plugins/NcHooks.kt`): `createModel`, `open`, `pull`, `release`, `show`, `hide`, `back`, `debugStripes`,
  `@Composable Content(...)`. `HomeModel.notifications` is null without the plugin; the top-left pull then opens
  Android's shade (`SystemControls.expandNotifications`).
- Five app functions used by the NC lost `internal` (PhotoPicker, WeatherIcon, conditionText, CalEvent, loadEvents).
- Release build: the APK contains no NC classes (only the hook interfaces); `liquidy-nc.zip` ≈ 173 KB.
  `./gradlew :app:assembleRelease :plugin-nc:pluginZip -PpluginTestKey` builds both; `-PpluginTestKey` lets that
  release build accept the TEST key and the `testplugin` / `testnc` intents (never for published builds).
- Verified in the emulator (release build): no plugin → no NC; ZIP installed via
  `--es testplugin file:///sdcard/Download/liquidy-nc.zip` (release builds refuse cleartext HTTP, debug builds allow
  10.0.2.2/localhost) → NC opens (lock face, glass clock); after a force-stop it is loaded from disk at start (1 ms).
  Debug build with the bundled NC opens it as before.

## Phase 3 result (2026-11-30): CC is a plugin

- `ui/control/ControlCenter.kt` + `data/CcLayoutStore.kt` + `data/QsTiles.kt` moved to `plugin-cc/` (git mv; the
  uncommitted CC edits that were in the working tree moved along). Entry `ControlCenterPlugin`; `ControlCenterModel`
  implements `CcModel` (`plugins/CcHooks.kt`: shown, open, visible, duo, unfold value/velocity, pull, release, show,
  hide, back, `@Composable Content`).
- Stay in the app: `SystemControls` (the NC uses it too), `PowerMenu`, `StatusOverlay` + `PowerButtonService` (Android
  needs the service in the app manifest). `StatusOverlay` creates the CC through the hook and calls
  `PluginInstaller.loadAll` itself (the accessibility service can run before the launcher activity started).
- Without the plugin: top-right pull, Duo status column tap/pull and the overlay over apps open Android's quick settings
  (`SystemControls.expandQuickSettings`); the pull over Settings does nothing.
- Release APK: no CC/NC classes; `liquidy-cc.zip` ≈ 145 KB. `pluginZip` now declares its inputs (it was treated as
  up to date and would have shipped a stale dex).
- Verified in the emulator (release build): no plugin → status column opens Android's quick settings; CC + NC
  installed via `testplugin` → both work (Duo layout, right-page blur); after a force-stop both load from disk
  (4 ms / 1 ms). Debug build (both bundled) works as before. **Not tested:** the CC over other apps (StatusOverlay) — the
  accessibility service isn't enabled in the emulator.

## Phases 4 + 5 result (2026-11-30): release tooling + in-app UX

**Release (no CI — releases are made locally with `gh`, like the APK):**
- Release key: `~/.liquidy/plugin-signing-ed25519.pk8.b64` (outside the repo, back it up); public key in
  `PluginKeys.RELEASE`. Losing it only means future app versions need a new key baked in.
- `tools/build-plugins.sh` builds `liquidy-cc.zip`, `liquidy-nc.zip` and `plugins.json` into `build/plugins/`
  (signed with the release key); `--upload` attaches them to release `v<versionName>`.
- The app reads `https://github.com/janhurn9400/liquidy/releases/download/v<versionName>/plugins.json` — the release of
  exactly its own version, so lockstep needs no extra bookkeeping. `file` entries resolve next to the index.
- Normal release: build APK and plugins from the same commit, upload all of them to the new release.
- Plugin-only fix: `tools/build-plugins.sh --revision N --upload` (N above the uploaded one). The script refuses when
  anything outside `plugin-*/` (and docs) changed since the tag — the plugin is compiled against the app's classes and
  must match the released APK. `revision` is inside the signed plugin.json.

**In the app (`plugins/PluginRepo.kt`, `PluginUi.kt`):**
- Settings › Plugins (own category, green puzzle tile): per plugin tile + name + what it does + App-Store-like action
  (Get → progress ring → Installed / Update / Try Again; Built In in debug builds), version + Remove per installed
  plugin, Automatic Updates toggle (default on), footer with the source and the last index error.
- Setup step "Control Center & Notification Center" (after Appearance/Foldable, before the switch rights; skipped
  in debug builds).
- "Wanted" plugins (prefs `plugins`): after an app update the stored ZIPs don't match → fetched right at start.
- Daily check when the launcher comes to the front (retry after 30 min when offline) and when the page opens; newer
  revision → installed automatically, or a notification "… update available" (opens Settings › Plugins) + Update.
- Test hooks (debug / `-PpluginTestKey` builds): `--es testpluginindex <url>` points the index elsewhere
  ("" = GitHub), `--ez openPlugins true` opens the page.

Verified in the emulator (release build, plugins signed with the release key, index via file://): Get CC/NC with the
page updating; r0 → r1 auto update at start; auto updates off → notification → page shows Update → updates; app
update simulated (stored plugin built for another versionCode) → skipped and refetched at start; Remove → Get again,
status column opens Android's panel. **Not tested:** the real GitHub download (the emulator has no internet; first
real test with the next release), the setup step on screen (compiled, same composables as the page).

## Phase 6 result (2026-11-30): Play build

- No product flavours (they would rename every task, e.g. `assembleDebug` → `assembleGithubDebug`, and break the
  workflow in CLAUDE.md): `-Pplay` compiles both plugins into the app (also in release; `BuildConfig.PLAY`).
  `./gradlew :app:assembleRelease -Pplay`. `pluginZip` refuses to run with `-Pplay`.
- Bundled plugins (debug and Play builds) get an on/off switch in Settings › Plugins instead of Get/Remove (prefs
  `plugins` › `disabled`); off = Android's own panel, applies at once and after restarts. No index is fetched.
- Why not download in the Play build: Play's Device and Network Abuse policy forbids downloading executable code
  (dex, native libraries) from anywhere but Play; data (images, levels, sounds — what games load) is allowed. Our
  ZIPs carry `classes.dex`, so they are code. The Play-conform way to download on demand would be Play Feature
  Delivery (dynamic feature modules + `SplitInstallManager`, progress included) — an option for later if the APK size
  matters on Play.

## Emulator workflow + presentation (2026-11-30)

- `tools/emulator-install.sh [--fresh]`: debug app with `-PbundlePlugins=false` + `pluginZipDebug` ZIPs (compiled
  against the DEBUG app classes/R — every plugin module now gets `debugCompileOnly`/`releaseCompileOnly` app classes
  from gradle/plugin-zip.gradle.kts) + plugins.json → /sdcard/Download/liquidy-plugins, index override via
  `testpluginindex` (which now also triggers a check). It deletes the stored plugin files after installing (same
  versionCode, newer app code) so the app re-fetches the wanted ones — the after-an-app-update path.
- Settings › Plugins presents each plugin like a store page (`PluginShowcase`): 64 pt tile, name, tagline, download
  size, blue Get/Update button, two screenshots (tap = full screen), description and a checked feature list; the
  setup step uses the compact form (one screenshot). Screenshots are our own emulator captures (Duo unfolded) in
  `res/drawable-nodpi/plugin_*_shot*.jpg` (≈ 320 KB together; they live in the base app so they show before the
  download). Re-capture them when the CC/NC look changes.
- Setup step (user, 2026-11-30): the plugins are *offered*, never forced — one compact card per plugin with its own
  Get button, the page's main button is always just "Continue" (no "Get Both"). Downloads keep running while setup
  goes on. The step only appears in builds without built-in plugins (GitHub release, `tools/emulator-install.sh`).
- Store button (user, 2026-11-30, M-GET): Get → capsule shrinks into a ring → spinner → ring fills → "Activate".
  A download alone switches nothing on: the plugin is verified and on disk but stays off (prefs `plugins` › `pending`,
  also across restarts and app updates) until "Activate" — then it goes live and the button reads "Installed".
  Updates of a live plugin stay live.
- After "Activate" Settings stay open (user, 2026-11-30) and show a gesture hint (`plugins/GestureHint.kt`, M-HINT):
  the screen dims a little, a finger dot appears where the pull starts (top right / the Duo status column for the CC,
  top left for the NC), presses, slides down with a trail, in a loop, next to a card "Activated – try it now". Both
  pulls work over Settings (`controlCenterPull` in HomeScreen now also takes the top-left zone for the NC), so it can
  be tried right there; the hint goes away on tap, "Got It", or once the feature really opens.
