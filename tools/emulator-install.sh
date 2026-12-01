#!/usr/bin/env bash
# Installs Liquidy on the emulator the way users get it from GitHub: the Control Center and Notification Center are NOT
# built in, they are downloaded as signed plugin ZIPs (Settings › Plugins / setup / automatic re-fetch). The emulator
# can't reach GitHub (no DNS) and unreleased code isn't there anyway, so the freshly built ZIPs + plugins.json go to
# /sdcard/Download/liquidy-plugins and the app's plugin index points there (debug builds only).
#
#   tools/emulator-install.sh            build + install; plugins you had are re-fetched like after an app update
#   tools/emulator-install.sh --fresh    also forget the installed plugins (shows "Get" like a new user)
set -euo pipefail
cd "$(dirname "$0")/.."
ADB="${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}"
FRESH=0; [ "${1:-}" = "--fresh" ] && FRESH=1

./gradlew -q :app:assembleDebug :plugin-cc:pluginZipDebug :plugin-nc:pluginZipDebug :plugin-vol:pluginZipDebug -PbundlePlugins=false

OUT=build/plugins-emulator; rm -rf "$OUT"; mkdir -p "$OUT"
cp plugin-cc/build/pluginDebug/liquidy-cc.zip plugin-nc/build/pluginDebug/liquidy-nc.zip plugin-vol/build/pluginDebug/liquidy-vol.zip "$OUT/"
VERSION_CODE=$(sed -nE 's/.*versionCode *= *([0-9]+).*/\1/p' app/build.gradle.kts | head -1)
VERSION_NAME=$(sed -nE 's/.*versionName *= *"([^"]+)".*/\1/p' app/build.gradle.kts | head -1)
python3 -I - "$OUT" "$VERSION_CODE" "$VERSION_NAME" <<'PY'
import hashlib, json, os, sys
out, code, name = sys.argv[1:4]
plugins = []
for pid in ("cc", "nc", "vol"):
    data = open(os.path.join(out, f"liquidy-{pid}.zip"), "rb").read()
    plugins.append({"id": pid, "revision": 0, "file": f"liquidy-{pid}.zip", "size": len(data),
                    "sha256": hashlib.sha256(data).hexdigest(), "changelog": ""})
json.dump({"appVersionCode": int(code), "appVersionName": name, "plugins": plugins}, open(os.path.join(out, "plugins.json"), "w"), indent=2)
PY

DEV=/sdcard/Download/liquidy-plugins
APP=io.github.janhurn9400.liquidy
"$ADB" shell mkdir -p "$DEV"
"$ADB" push "$OUT/." "$DEV/" >/dev/null
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
# same versionCode as before → the stored plugins would be loaded although they were built against older app code:
# drop them; the app re-fetches the wanted ones from the new index (exactly the after-an-app-update path)
"$ADB" root >/dev/null 2>&1 || true
"$ADB" shell am force-stop "$APP"
"$ADB" shell rm -rf "/data/data/$APP/files/plugins"
[ "$FRESH" = 1 ] && "$ADB" shell rm -f "/data/data/$APP/shared_prefs/plugins.xml"
"$ADB" shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null
sleep 3
"$ADB" shell am start -n "$APP/.MainActivity" --es testpluginindex "file://$DEV/plugins.json" >/dev/null
echo "installed; plugins served from $DEV"
