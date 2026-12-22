#!/usr/bin/env bash
# Build NinjaDesa.apk tanpa Gradle/Android Studio. Butuh JDK 17 + SDK platform 34.
set -euo pipefail
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk}"
ANDROID_HOME="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"
if [ -d "$ANDROID_HOME/build-tools/35.0.0" ]; then BT="$ANDROID_HOME/build-tools/35.0.0"; else BT="$ANDROID_HOME/build-tools/34.0.0"; fi
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
KS_PASS="${KS_PASS:-ninjadesa}"
rm -rf build
mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/app-unsigned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java build/gen -A assets build/res.zip
find src build/gen -name '*.java' > build/sources.txt
javac -source 11 -target 11 -encoding UTF-8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
jar cf build/classes.jar -C build/classes .
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex build/classes.jar
# classes.dex disimpan TANPA kompresi: APK sedikit lebih besar, tetapi
# patch delta antarversi jadi jauh lebih kecil (data terkompresi berubah
# total bila ada perubahan kecil, data mentah sebagian besar sama).
(cd build/dex && zip -q -0 ../app-unsigned.apk classes*.dex)
"$BT/zipalign" -f -p 4 build/app-unsigned.apk build/app-aligned.apk
if [ ! -f ninjadesa.keystore ]; then
  keytool -genkeypair -keystore ninjadesa.keystore -alias ninjadesa -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$KS_PASS" -keypass "$KS_PASS" -dname "CN=Ninja Desa, O=AnimasiID, C=ID"
fi
"$BT/apksigner" sign --ks ninjadesa.keystore --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out NinjaDesa.apk build/app-aligned.apk
"$BT/apksigner" verify --verbose NinjaDesa.apk
"$BT/aapt2" dump badging NinjaDesa.apk | sed -n '1,5p'
ls -lh NinjaDesa.apk
echo "Selesai: NinjaDesa.apk"
