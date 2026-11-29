#!/bin/bash
# Builds S5100Home.apk without Gradle: javac -> d8 -> aapt2 -> zipalign -> apksigner
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
SDK=/opt/homebrew/share/android-commandlinetools
BT=$SDK/build-tools/34.0.0
JAR=$SDK/platforms/android-15/android.jar
OUT=build

rm -rf $OUT && mkdir -p $OUT/classes $OUT/dex
find src -name '*.java' > $OUT/sources.txt
if ! $JAVA_HOME/bin/javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" \
    -d $OUT/classes @$OUT/sources.txt 2> $OUT/javac.log; then
  grep -v "^warning: \[options\]" $OUT/javac.log; echo "javac failed"; exit 1
fi

$BT/d8 --release --min-api 15 --lib "$JAR" --output $OUT/dex $(find $OUT/classes -name '*.class')

$BT/aapt2 link -o $OUT/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml \
    --min-sdk-version 15 --target-sdk-version 15 -A assets
(cd $OUT/dex && zip -q ../unsigned.apk classes.dex)

$BT/zipalign -f 4 $OUT/unsigned.apk $OUT/aligned.apk

# dev signing key (not secret, only keeps updates compatible)
if [ ! -f dev.keystore ]; then
  $JAVA_HOME/bin/keytool -genkeypair -keystore dev.keystore -storepass s5100dev -keypass s5100dev \
    -alias dev -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=S5100 Home Dev" >/dev/null 2>&1
fi
$BT/apksigner sign --ks dev.keystore --ks-pass pass:s5100dev --key-pass pass:s5100dev \
    --v1-signing-enabled true --v2-signing-enabled true --min-sdk-version 15 \
    --out $OUT/S5100Home.apk $OUT/aligned.apk
ls -l $OUT/S5100Home.apk
