#!/usr/bin/env bash
# Builds the Liquidy plugin ZIPs (liquidy-cc.zip, liquidy-nc.zip, liquidy-vol.zip) + plugins.json for the current app version,
# signed with the RELEASE key, into build/plugins/. See docs/PLUGINS.md.
#
#   tools/build-plugins.sh [--revision N] [--changelog-cc TEXT] [--changelog-nc TEXT] [--changelog-vol TEXT] [--upload]
#
# Normal release: run it right after building the release APK (same commit) and attach the three files to the
# release v<versionName> — the app fetches its plugins from exactly that tag (lockstep).
# Plugin-only fix: same app version, --revision N (> the uploaded one), --upload replaces the files in that release;
# installed apps of that version pick it up on their daily check. The plugin is compiled against the app's classes, so a
# fix release must be built from the released app code: the script refuses if anything outside plugin-*/ changed
# since the tag v<versionName> (--skip-tag-check only for local tests that never get uploaded).
#
# Key: ~/.liquidy/plugin-signing-ed25519.pk8.b64 (never in the repo; back it up). Override with PLUGIN_KEY=<file>.
set -euo pipefail
cd "$(dirname "$0")/.."

REVISION=0; UPLOAD=0; CL_CC=""; CL_NC=""; CL_VOL=""; TAG_CHECK=1
while [ $# -gt 0 ]; do
  case "$1" in
    --revision) REVISION="$2"; shift 2 ;;
    --changelog-cc) CL_CC="$2"; shift 2 ;;
    --changelog-nc) CL_NC="$2"; shift 2 ;;
    --changelog-vol) CL_VOL="$2"; shift 2 ;;
    --upload) UPLOAD=1; shift ;;
    --skip-tag-check) TAG_CHECK=0; shift ;;
    *) echo "unknown option $1" >&2; exit 2 ;;
  esac
done

VERSION_NAME=$(sed -nE 's/.*versionName *= *"([^"]+)".*/\1/p' app/build.gradle.kts | head -1)
if [ "$REVISION" != 0 ] && [ "$TAG_CHECK" = 1 ]; then
  if ! git diff --quiet "v$VERSION_NAME" -- . ':(exclude)plugin-cc' ':(exclude)plugin-nc' ':(exclude)plugin-vol' ':(exclude)docs' ':(exclude)*.md'; then
    echo "app code changed since v$VERSION_NAME — a plugin-only fix must be built from the released app code" >&2
    git diff --stat "v$VERSION_NAME" -- . ':(exclude)plugin-cc' ':(exclude)plugin-nc' ':(exclude)plugin-vol' ':(exclude)docs' ':(exclude)*.md' >&2
    exit 1
  fi
fi
[ "$UPLOAD" = 1 ] && [ "$TAG_CHECK" = 0 ] && { echo "--skip-tag-check builds must not be uploaded" >&2; exit 1; }

KEY="${PLUGIN_KEY:-$HOME/.liquidy/plugin-signing-ed25519.pk8.b64}"
[ -f "$KEY" ] || { echo "signing key $KEY missing" >&2; exit 1; }

./gradlew -q :plugin-cc:pluginZip :plugin-nc:pluginZip :plugin-vol:pluginZip -PpluginSigningKey="$KEY" -PpluginRevision="$REVISION"

OUT=build/plugins; rm -rf "$OUT"; mkdir -p "$OUT"
cp plugin-cc/build/plugin/liquidy-cc.zip plugin-nc/build/plugin/liquidy-nc.zip plugin-vol/build/plugin/liquidy-vol.zip "$OUT/"
VERSION_CODE=$(sed -nE 's/.*versionCode *= *([0-9]+).*/\1/p' app/build.gradle.kts | head -1)

python3 -I - "$OUT" "$VERSION_CODE" "$VERSION_NAME" "$REVISION" "$CL_CC" "$CL_NC" "$CL_VOL" <<'PY'
import hashlib, json, os, sys
out, code, name, rev, cl_cc, cl_nc, cl_vol = sys.argv[1:8]
def entry(pid, changelog):
    path = os.path.join(out, f"liquidy-{pid}.zip")
    data = open(path, "rb").read()
    return {"id": pid, "revision": int(rev), "file": f"liquidy-{pid}.zip", "size": len(data),
            "sha256": hashlib.sha256(data).hexdigest(), "changelog": changelog}
index = {"appVersionCode": int(code), "appVersionName": name,
         "plugins": [entry("cc", cl_cc), entry("nc", cl_nc), entry("vol", cl_vol)]}
json.dump(index, open(os.path.join(out, "plugins.json"), "w"), indent=2)
print(json.dumps(index, indent=2))
PY

if [ "$UPLOAD" = 1 ]; then
  gh release upload "v$VERSION_NAME" "$OUT/liquidy-cc.zip" "$OUT/liquidy-nc.zip" "$OUT/liquidy-vol.zip" "$OUT/plugins.json" --clobber
  echo "uploaded to release v$VERSION_NAME"
fi
