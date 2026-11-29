#!/bin/bash
# Builds S5100Emu.apk: native frontend (ndk-build) + cores (emu/cores/*.so) + Java (javac/d8/aapt2).
# Cores are built separately with build_cores.sh.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
cd "$HERE"
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
SDK=/opt/homebrew/share/android-commandlinetools
BT=$SDK/build-tools/34.0.0
JAR=$SDK/platforms/android-15/android.jar
NDK=~/.cache/s5100/android-ndk-r18b
OBJ=~/.cache/s5100/obj/frontend
OUT=build

# ndk-build refuses paths with spaces: build through a symlink
ln -sfn "$HERE" ~/.cache/s5100/emu
(cd ~/.cache/s5100/emu && arch -x86_64 "$NDK/ndk-build" NDK_PROJECT_PATH=. NDK_OUT="$OBJ" NDK_LIBS_OUT="$OBJ/libs" 2>&1 \
  | grep -v "android-14 is unsupported" | grep -v "^\[armeabi-v7a\] Install")

rm -rf $OUT && mkdir -p $OUT/classes $OUT/dex $OUT/apk/lib/armeabi-v7a
find src -name '*.java' > $OUT/sources.txt
if ! $JAVA_HOME/bin/javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" \
    -d $OUT/classes @$OUT/sources.txt 2> $OUT/javac.log; then
  grep -v "^warning: \[options\]" $OUT/javac.log; echo "javac failed"; exit 1
fi
$BT/d8 --release --min-api 15 --lib "$JAR" --output $OUT/dex $(find $OUT/classes -name '*.class')
$BT/aapt2 link -o $OUT/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml \
    --min-sdk-version 15 --target-sdk-version 15 -A assets

cp "$OBJ/libs/armeabi-v7a/libs5100emu.so" $OUT/apk/lib/armeabi-v7a/
for c in cores/*.so; do cp "$c" "$OUT/apk/lib/armeabi-v7a/lib$(basename "$c")"; done
cp $OUT/dex/classes.dex $OUT/apk/
(cd $OUT/apk && zip -q -r ../unsigned.apk classes.dex lib)

$BT/zipalign -f 4 $OUT/unsigned.apk $OUT/aligned.apk
KS=../launcher/dev.keystore
$BT/apksigner sign --ks $KS --ks-pass pass:s5100dev --key-pass pass:s5100dev \
    --v1-signing-enabled true --v2-signing-enabled true --min-sdk-version 15 \
    --out $OUT/S5100Emu.apk $OUT/aligned.apk 2>/dev/null
ls -l $OUT/S5100Emu.apk
unzip -l $OUT/S5100Emu.apk | grep -E "\.so|dex"
