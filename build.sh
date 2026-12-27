#!/bin/bash
# Manual build, no Gradle.
# Requires: JDK 17 + Android platform 34 + build-tools (aapt2/d8/zipalign/apksigner).
# By default expects them under toolchain/ (not in this repo); override with
# JAVA_HOME and ANDROID_SDK environment variables if yours live elsewhere.
# Signing: place your own keystore as worldclock.keystore (never commit it)
# and set KEYSTORE_PASS (and optionally KEY_PASS, defaults to KEYSTORE_PASS).
# If no keystore exists, one is generated with KEYSTORE_PASS.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/toolchain/jdk-17.0.21.1+2}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_SDK:-$PWD/toolchain/android-sdk}"
BT="$SDK/build-tools/android-14"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="$PWD/build"
: "${KEYSTORE_PASS:?Set KEYSTORE_PASS to your keystore password}"
KEY_PASS="${KEY_PASS:-$KEYSTORE_PASS}"
rm -rf "$OUT" && mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml --java "$OUT/gen" -A assets "$OUT/res.zip"

find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -source 17 -target 17 -encoding UTF-8 \
  -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT" \
  $(find "$OUT/classes" -name '*.class')

cd "$OUT" && zip -q unsigned.apk classes.dex && cd ..
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f worldclock.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore worldclock.keystore \
    -alias worldclock -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEYSTORE_PASS" -keypass "$KEY_PASS" \
    -dname "CN=World Clock Flip, O=Personal, C=TW"
fi
"$BT/apksigner" sign --ks worldclock.keystore \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEY_PASS" \
  --out WorldClockFlip.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose WorldClockFlip.apk
ls -lh WorldClockFlip.apk
