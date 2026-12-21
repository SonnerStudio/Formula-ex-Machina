#!/usr/bin/env bash
# Baut die Formula-ex-Machina-APK ohne Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Voraussetzung: Android-Toolchain unter ~/workspace/android-toolchain (wie beim Zeitmeister).
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk-17.0.21.1+2}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/android-toolchain/sdk"
BT="$SDK/build-tools/android-14"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/classes" "$OUT/dex"

echo "== Katalog aus den Swift-Quellen erzeugen =="
python3 tools/extract_catalog.py
python3 tools/make_assets.py

echo "== Ressourcen =="
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  -A app/src/main/assets \
  --java "$OUT" --min-sdk-version 26 --target-sdk-version 34 \
  "$OUT/res.zip"

echo "== Java =="
find app/src/main/java "$OUT" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "== Dex =="
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')

echo "== Packen =="
cp "$OUT/unsigned.apk" "$OUT/app.apk"
cd "$OUT/dex" && zip -q ../app.apk classes.dex && cd ../..
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/aligned.apk"

echo "== Signieren (Debug-Schlüssel) =="
KEYSTORE="debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=SonnerStudio Debug,O=SonnerStudio,C=DE" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out FormulaExMachina-Android.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose FormulaExMachina-Android.apk | head -3
ls -la FormulaExMachina-Android.apk
