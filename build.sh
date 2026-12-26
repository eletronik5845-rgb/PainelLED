#!/bin/bash
# Monta o APK do PainelLED sem Gradle, usando só as ferramentas do Android SDK.
set -e
cd "$(dirname "$0")"

SDK="$HOME/android-sdk"
export JAVA_HOME="$SDK/jdk21"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$SDK/build-tools/35.0.0"
AJAR="$SDK/platforms/android-35/android.jar"
JAVAC="$SDK/jdk21/bin/javac.exe"
AAPT2="$BT/aapt2.exe"
D8="$BT/d8.bat"
ZIPALIGN="$BT/zipalign.exe"
APKSIGNER="$BT/apksigner.bat"

VER="0.15.0"
VCODE="31"
# A senha da chave não fica no código: vem da variável PAINELLED_PW ou de keystore/senha.txt
PW="${PAINELLED_PW:-$(cat keystore/senha.txt)}"
OUT="APKs/PainelLED-v${VER}.apk"
# PUBLICO=1 monta a versão para distribuir, sem os arquivos da pasta particular/
[ -n "$PUBLICO" ] && OUT="APKs/PainelLED-v${VER}-publico.apk"

echo "== limpando =="
rm -rf build/res.zip build/gen build/classes build/dex build/base.apk build/unaligned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex APKs
rm -rf build/assets; cp -r app/assets build/assets
if [ -z "$PUBLICO" ] && [ -d particular ]; then cp particular/* build/assets/; echo "com a pasta particular"; fi

"$AAPT2" compile --dir app/res -o build/res.zip
echo "== 1. recursos + manifesto (aapt2 link) =="
"$AAPT2" link \
  -I "$AJAR" \
  --manifest app/AndroidManifest.xml \
  -A build/assets \
  build/res.zip \
  -o build/base.apk \
  --java build/gen \
  --min-sdk-version 24 \
  --target-sdk-version 35 \
  --version-code "$VCODE" \
  --version-name "$VER"

echo "== 2. compilar Java (javac) =="
RJAVA=$(find build/gen -name R.java 2>/dev/null || true)
"$JAVAC" -source 17 -target 17 -encoding UTF-8 -nowarn \
  -classpath "$AJAR" \
  -d build/classes \
  $(find app/src -name '*.java') $RJAVA

echo "== 3. gerar DEX (d8) =="
CLASSES=$(find build/classes -name '*.class')
"$D8" --release --min-api 24 --lib "$AJAR" --output build/dex $CLASSES

echo "== 4. inserir classes.dex no APK =="
cp build/base.apk build/unaligned.apk
python3 -I - "$PWD/build/unaligned.apk" "$PWD/build/dex/classes.dex" <<'PY'
import sys, zipfile, shutil, os
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
print("classes.dex adicionado")
PY

echo "== 5. alinhar (zipalign) =="
"$ZIPALIGN" -p -f 4 build/unaligned.apk build/aligned.apk

echo "== 6. assinar (apksigner) =="
"$APKSIGNER" sign \
  --ks keystore/painelled.keystore \
  --ks-pass "pass:$PW" \
  --ks-key-alias painelled \
  --key-pass "pass:$PW" \
  --out "$OUT" \
  build/aligned.apk

echo "== verificar =="
"$APKSIGNER" verify --verbose "$OUT" | head -5
ls -la "$OUT"
echo "PRONTO: $OUT"
