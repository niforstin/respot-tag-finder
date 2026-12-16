#!/usr/bin/env bash
# Build Tag Finder with plain Android SDK tools. No Gradle, no dependencies.
#
#   ./build.sh                                Debug build, signed with a throwaway local key
#   TAG_SIGNING_DIR=/path/to/keys ./build.sh  Release build, needs tagfinder.p12 and password in there
#
# Optional overrides: ANDROID_HOME, TAG_BUILD_TOOLS, TAG_ANDROID_JAR, TAG_OUTPUT
set -euo pipefail
umask 077
cd "$(dirname "$0")"

sdk=${ANDROID_HOME:-"$HOME/Android/Sdk"}
bt=${TAG_BUILD_TOOLS:-"$sdk/build-tools/35.0.0"}
jarfile=${TAG_ANDROID_JAR:-"$sdk/platforms/android-36.1/android.jar"}
dest=${TAG_OUTPUT:-"$PWD/build"}
test -x "$bt/aapt2" || { echo "Build Tools 35.0.0 not found at $bt. Run: sdkmanager 'build-tools;35.0.0'" >&2; exit 1; }
test -f "$jarfile" || { echo "Platform 36.1 not found at $jarfile. Run: sdkmanager 'platforms;android-36.1'" >&2; exit 1; }

mkdir -p "$dest"
work=$(mktemp -d)
trap 'rm -r -- "$work"' EXIT

# Writes the manifest, colours and Brand.java for this version and prints the APK name.
file=$(python3 brand.py "$work")

if [[ -n "${TAG_SIGNING_DIR:-}" ]]; then
  keystore="$TAG_SIGNING_DIR/tagfinder.p12"; keyalias=tagfinder; pass="file:$TAG_SIGNING_DIR/password"
  test -f "$keystore" || { echo "Missing release signing key: $keystore" >&2; exit 1; }
else
  keystore="$dest/debug.p12"; keyalias=debug; pass=pass:android
  file="${file%.apk}-debug.apk"
  test -f "$keystore" || keytool -genkeypair -keystore "$keystore" -storetype PKCS12 -storepass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Tag Finder local debug build"
fi
apk="$dest/$file"

mkdir -p "$work/gen" "$work/classes"
"$bt/aapt2" compile --dir "$work/res" -o "$work/res.zip"
"$bt/aapt2" link -I "$jarfile" --manifest "$work/AndroidManifest.xml" --custom-package app.tagfinder.ap864097 \
  -A assets -o "$work/app.apk" --java "$work/gen" "$work/res.zip"
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$jarfile" -d "$work/classes" \
  src/*.java "$work/Brand.java" "$work/gen/app/tagfinder/ap864097/R.java"
"$bt/d8" --min-api 26 --lib "$jarfile" --output "$work" "$work"/classes/app/tagfinder/ap864097/*.class
jar uf "$work/app.apk" -C "$work" classes.dex
"$bt/zipalign" -f -p 4 "$work/app.apk" "$work/aligned.apk"
"$bt/apksigner" sign --ks "$keystore" --ks-key-alias "$keyalias" --ks-pass "$pass" --v4-signing-enabled false \
  --out "$apk" "$work/aligned.apk"

"$bt/apksigner" verify --print-certs "$apk"
"$bt/zipalign" -c 4 "$apk"
(cd "$dest" && sha256sum "$file" | tee "$file.sha256")
echo "Built $apk"
