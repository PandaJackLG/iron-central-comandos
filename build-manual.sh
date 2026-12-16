#!/usr/bin/env bash
# Build manual do APK do Iron — sem Gradle (mesmo padrão provado do
# Órbita Tenno): javac (JDK 17) + aapt2/d8/zipalign/apksigner (build-tools 34).
# Casca WebView leve da web completa, orientação livre (retrato/paisagem); nenhuma mídia pesada embutida.
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-$HOME/jdk17}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/sdk}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_HOME/build-tools/34.0.0"
AJAR="$ANDROID_HOME/platforms/android-34/android.jar"
PROJ="$HOME/workspace/iron-android/app"
WORK="$HOME/workspace/iron-android/build-manual"
OUT="$HOME/workspace/iron-android/iron-central-comandos.apk"
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"

rm -rf "$WORK"; mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/dex"
cd "$PROJ"

echo "== 1. keystore de assinatura (se faltar) =="
KS="$HOME/workspace/iron-android/iron.keystore"
if [ ! -f "$KS" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v -keystore "$KS" \
    -storepass android -alias iron -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Iron Central de Comandos,O=Pandinha,C=BR" >/dev/null 2>&1
  echo "keystore criada: $KS"
fi

echo "== 2. aapt2 compile resources =="
"$BT/aapt2" compile --dir app/src/main/res -o "$WORK/compiled.zip"

echo "== 3. aapt2 link (R.java + APK sem assinatura) =="
"$BT/aapt2" link -o "$WORK/app-unsigned.apk" -I "$AJAR" \
  --manifest app/src/main/AndroidManifest.xml \
  --java "$WORK/gen" \
  -A app/src/main/assets \
  --auto-add-overlay \
  -R "$WORK/compiled.zip" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --min-sdk-version 24 --target-sdk-version 34

echo "== 4. javac MainActivity + R.java =="
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 8 -cp "$AJAR" \
  -d "$WORK/classes" \
  app/src/main/java/com/iron/centralcomandos/MainActivity.java \
  "$WORK/gen/com/iron/centralcomandos/R.java"

echo "== 5. jar + d8 -> classes.dex =="
(cd "$WORK/classes" && "$JAVA_HOME/bin/jar" cf "$WORK/classes.jar" .)
"$BT/d8" --release --lib "$AJAR" --output "$WORK/dex" "$WORK/classes.jar"

echo "== 6. classes.dex no APK =="
cp "$WORK/app-unsigned.apk" "$WORK/app-with-dex.apk"
(cd "$WORK/dex" && zip -q "$WORK/app-with-dex.apk" classes.dex)

echo "== 7. zipalign + apksigner =="
"$BT/zipalign" -f -p 4 "$WORK/app-with-dex.apk" "$WORK/app-aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" "$WORK/app-aligned.apk"

echo "== 8. conferência =="
"$BT/apksigner" verify --verbose "$OUT" | tail -5
"$BT/zipalign" -c -p 4 "$OUT" && echo "zipalign OK"
"$BT/aapt2" dump badging "$OUT" | grep -E "package:|application-label|launchable-activity|sdkVersion|targetSdkVersion"
unzip -l "$OUT"
ls -la "$OUT"
echo "BUILD OK: $OUT"
