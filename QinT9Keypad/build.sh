#!/usr/bin/env bash
# Builds QinT9Keypad.apk with the Android SDK only (no Gradle, no AndroidX).
# Needs: JDK 17, Android build-tools 34.0.0, Android platform 34 (android.jar).
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:?set ANDROID_HOME to your Android SDK path}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
[ -x "$BT/aapt2" ] || { echo "aapt2 not found in $BT"; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "android.jar not found at $ANDROID_JAR"; exit 1; }

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/6] compiling resources"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "[2/6] linking resources"
"$BT/aapt2" link -o build/base.apk \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    --min-sdk-version 26 --target-sdk-version 34 \
    --version-code 3 --version-name 2.0 \
    -A assets \
    --java build/gen \
    build/res.zip

echo "[3/6] compiling java"
javac -nowarn -encoding UTF-8 --release 11 -classpath "$ANDROID_JAR" \
    -d build/classes \
    $(find src build/gen -name '*.java')

echo "[4/6] dexing"
java -Xmx640m -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
    --lib "$ANDROID_JAR" --min-api 26 --output build/dex \
    $(find build/classes -name '*.class')
( cd build/dex && zip -q ../base.apk classes.dex )

echo "[5/6] aligning"
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk

echo "[6/6] signing"
if [ ! -f debug.keystore ]; then
    keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=IN" >/dev/null 2>&1
fi
java -Xmx320m -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out QinT9Keypad.apk build/aligned.apk
java -Xmx320m -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool verify --print-certs QinT9Keypad.apk | head -4
echo "built: $(pwd)/QinT9Keypad.apk"
