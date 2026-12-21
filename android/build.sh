#!/usr/bin/env bash
# Standalone build using JDK 17/21 and the Android SDK. No Gradle downloads.
set -euo pipefail
umask 077
root="$(cd "$(dirname "$0")" && pwd)"
src="$root/app/src/main"
out="$root/build"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
if [[ -z "$sdk" || ! -f "$platform" || ! -x "$tools/aapt2" ]]; then
  echo 'Set ANDROID_HOME and install platforms;android-35 and build-tools;35.0.0.' >&2
  exit 1
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi

mkdir -p "$out"
tmp="$(mktemp -d "$out/tmp.XXXXXXXX")"
trap 'rm -rf -- "$tmp"' EXIT
mkdir "$tmp/java" "$tmp/classes" "$tmp/dex"
"$tools/aapt2" compile --dir "$src/res" -o "$tmp/resources.zip"
"$tools/aapt2" link -o "$tmp/base.apk" -I "$platform" \
  --manifest "$src/AndroidManifest.xml" --java "$tmp/java" \
  -A "$src/assets" "$tmp/resources.zip"

sources=()
while IFS= read -r -d '' file; do sources+=("$file"); done \
  < <(find "$src/java" "$tmp/java" -name '*.java' -print0)
javac -encoding UTF-8 -Xlint:-options -source 8 -target 8 \
  -bootclasspath "$platform:$tools/core-lambda-stubs.jar" \
  -d "$tmp/classes" "${sources[@]}"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$tools/d8" --release --min-api 26 --lib "$platform" --output "$tmp/dex" "$tmp/classes.jar"
(cd "$tmp/dex" && zip -q -0 "$tmp/base.apk" classes*.dex)
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"

# Never silently fall back to a test key with incomplete release configuration.
if [[ -n "${JLPT_KEYSTORE:-}${JLPT_KEY_ALIAS:-}${JLPT_STORE_PASSWORD:-}${JLPT_KEY_PASSWORD:-}" ]]; then
  : "${JLPT_KEYSTORE:?Missing path to signing keystore}"
  : "${JLPT_KEY_ALIAS:?Missing signing key alias}"
  : "${JLPT_STORE_PASSWORD:?Missing keystore password}"
  export JLPT_KEY_PASSWORD="${JLPT_KEY_PASSWORD:-$JLPT_STORE_PASSWORD}"
  credentials=(--ks "$JLPT_KEYSTORE" --ks-key-alias "$JLPT_KEY_ALIAS"
    --ks-pass env:JLPT_STORE_PASSWORD --key-pass env:JLPT_KEY_PASSWORD)
else
  echo 'Using a local test key. Keep android/build/signing/ to install future updates.'
  signing="$out/signing"
  mkdir -p "$signing"
  if [[ ! -f "$signing/test.p12" ]]; then
    openssl rand -hex 32 > "$signing/password"
    keytool -genkeypair -noprompt -keystore "$signing/test.p12" -storetype PKCS12 \
      -storepass:file "$signing/password" -alias local -keyalg RSA -keysize 3072 \
      -validity 10000 -dname 'CN=JLPT Practice Local Test'
  fi
  credentials=(--ks "$signing/test.p12" --ks-key-alias local --ks-pass "file:$signing/password")
fi
"$tools/apksigner" sign "${credentials[@]}" --v4-signing-enabled false \
  --out "$tmp/JLPTPractice.apk" "$tmp/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$tmp/JLPTPractice.apk"
"$tools/zipalign" -c 4 "$tmp/JLPTPractice.apk"
"$tools/aapt" dump badging "$tmp/JLPTPractice.apk" | grep -E '^(package|sdkVersion|targetSdkVersion|launchable-activity):'
mv -f "$tmp/JLPTPractice.apk" "$out/JLPTPractice.apk"
echo "Built $out/JLPTPractice.apk"
