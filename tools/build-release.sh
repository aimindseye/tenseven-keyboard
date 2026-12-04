#!/usr/bin/env bash
# Build, verify and package a signed release of TenSeven Keyboard (same usage as tenseven-launcher).
#
#   bash tools/build-release.sh KEYSTORE ALIAS VERSION [VERSION_CODE]
#   bash tools/build-release.sh VERSION [VERSION_CODE]        (key from keystore.properties or TENSEVEN_* variables)
#
# VERSION is MAJOR.MINOR.PATCH, for example 0.2.1. VERSION_CODE defaults to MAJOR*10000 + MINOR*100 + PATCH
# (0.2.1 -> 201); it must be higher than any code already installed or published. The passwords come from
# TENSEVEN_KEYSTORE_PASSWORD and TENSEVEN_KEY_PASSWORD, or are asked for. The key password defaults to the
# keystore password. Nothing is written to the repository.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
PACKAGE="io.github.aimindseye.tenseven.keyboard"

usage() {
  sed -n '4,5p' "$0" | sed 's/^# *//' >&2
  exit 2
}

if [[ $# -ge 3 ]]; then
  export TENSEVEN_KEYSTORE="$1" TENSEVEN_KEY_ALIAS="$2"
  shift 2
fi
[[ $# -ge 1 && $# -le 2 ]] || usage
version="${1#v}"
[[ "$version" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || { echo "ERROR: VERSION must look like 0.2.1, not '$version'." >&2; exit 2; }
code="${2:-$((BASH_REMATCH[1] * 10000 + BASH_REMATCH[2] * 100 + BASH_REMATCH[3]))}"
[[ "$code" =~ ^[0-9]+$ && "$code" -gt 2 ]] || { echo "ERROR: VERSION_CODE must be a number above 2 (0.2.0)." >&2; exit 2; }

if [[ ! -f keystore.properties ]]; then
  [[ -n "${TENSEVEN_KEYSTORE:-}" && -n "${TENSEVEN_KEY_ALIAS:-}" ]] || usage
  [[ -f "$TENSEVEN_KEYSTORE" ]] || { echo "ERROR: keystore not found: $TENSEVEN_KEYSTORE" >&2; exit 2; }
  if [[ -z "${TENSEVEN_KEYSTORE_PASSWORD:-}" ]]; then
    read -r -s -p "Keystore password: " TENSEVEN_KEYSTORE_PASSWORD
    echo
  fi
  export TENSEVEN_KEYSTORE_PASSWORD
  export TENSEVEN_KEY_PASSWORD="${TENSEVEN_KEY_PASSWORD:-$TENSEVEN_KEYSTORE_PASSWORD}"
fi

if ! git diff --quiet || ! git diff --cached --quiet; then
  echo "ERROR: Commit tracked source changes before packaging a release." >&2
  exit 2
fi

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
bt="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -n1)"
apksigner="$bt/apksigner"
aapt2="$bt/aapt2"
[[ -x "$apksigner" && -x "$aapt2" ]] || { echo "ERROR: build-tools not found under $sdk (set ANDROID_HOME)." >&2; exit 2; }

./gradlew --no-daemon -Ptenseven.versionName="$version" -Ptenseven.versionCode="$code" \
  :app:testDebugUnitTest :app:lintRelease :app:assembleRelease

apk="$(find app/build/outputs/apk/release -maxdepth 1 -name '*-release.apk' -print -quit 2>/dev/null || true)"
[[ -n "$apk" ]] || { echo "ERROR: no signed release APK was produced; the key was not picked up." >&2; exit 1; }

# Verify before packaging: signature, package, version, and no debug flag.
"$apksigner" verify --print-certs "$apk" | sed -n '1,3p'
badging="$("$aapt2" dump badging "$apk")"
grep -q "package: name='$PACKAGE' versionCode='$code' versionName='$version'" <<< "$badging" \
  || { echo "ERROR: package or version in the APK does not match $PACKAGE $version ($code)." >&2; exit 1; }
if "$aapt2" dump xmltree --file AndroidManifest.xml "$apk" | grep -q "debuggable.*=true"; then
  echo "ERROR: the release APK is debuggable." >&2
  exit 1
fi

out="${TENSEVEN_RELEASE_DIR:-$HOME/Downloads/tenseven-keyboard-release/$version}"
mkdir -p "$out"
cp "$apk" "$out/TenSeven-Keyboard-$version.apk"
if [[ -f "docs/releases/$version.md" ]]; then
  cp "docs/releases/$version.md" "$out/RELEASE_NOTES.md"
else
  echo "NOTE: docs/releases/$version.md does not exist; no release notes copied."
fi
git rev-parse HEAD > "$out/SOURCE_COMMIT.txt"
if command -v shasum >/dev/null 2>&1; then sum=(shasum -a 256); else sum=(sha256sum); fi
(cd "$out" && "${sum[@]}" "TenSeven-Keyboard-$version.apk" > SHA256SUMS)
printf 'Signed APK (version %s, code %s): %s\nSource commit: %s\n' "$version" "$code" "$out" "$(git rev-parse HEAD)"
echo "Install: adb install -r \"$out/TenSeven-Keyboard-$version.apk\""
echo "Publish: gh release create v$version \"$out/TenSeven-Keyboard-$version.apk\" \"$out/SHA256SUMS\" --title \"TenSeven Keyboard $version\""
