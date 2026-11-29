#!/bin/bash
# Builds the libretro cores for the JXD S5100 (Cortex-A9, NEON, Android 4.0 / API 14+).
# Sources live on the local disk (~/.cache/s5100/cores), output goes to emu/cores/<name>.so
set -uo pipefail
NDK=~/.cache/s5100/android-ndk-r18b
SRC=~/.cache/s5100/cores
OUT="$(cd "$(dirname "$0")" && pwd)/cores"
mkdir -p "$OUT"
FLAGS="-O2 -mcpu=cortex-a9 -mtune=cortex-a9 -mfpu=neon -fomit-frame-pointer"

build() {   # name  jni-dir  [extra ndk-build args]
  local name=$1 dir=$2; shift 2
  echo "== $name"
  local obj=~/.cache/s5100/obj/$name
  arch -x86_64 "$NDK/ndk-build" -C "$dir" -j10 \
      APP_ABI=armeabi-v7a APP_PLATFORM=android-14 APP_STL=c++_static \
      NDK_TOOLCHAIN_VERSION=clang APP_OPTIM=release \
      APP_CFLAGS="$FLAGS" APP_CPPFLAGS="$FLAGS" \
      NDK_OUT="$obj" NDK_LIBS_OUT="$obj/libs" "$@" > ~/.cache/s5100/obj/$name.log 2>&1
  local so=$(find "$obj/libs/armeabi-v7a" -name '*.so' | head -1)
  if [ -n "$so" ]; then cp "$so" "$OUT/$name.so"; ls -l "$OUT/$name.so"; else echo "FAILED, see ~/.cache/s5100/obj/$name.log"; tail -15 ~/.cache/s5100/obj/$name.log; fi
}

mkdir -p ~/.cache/s5100/obj
for c in "${@:-gambatte gpsp fceumm snes9x2005 picodrive}"; do
  case $c in
    gambatte)   build gambatte   "$SRC/gambatte-libretro/libgambatte/libretro/jni" ;;
    gpsp)       build gpsp       "$SRC/gpsp/jni" ;;
    fceumm)     build fceumm     "$SRC/fceumm/jni" ;;
    snes9x2005) build snes9x2005 "$SRC/snes9x2005/jni" ;;
    picodrive)  build picodrive  "$SRC/picodrive/jni" ;;
    # ScummVM 2.9.1 libretro core: software rendering (frontend has no GL context for cores)
    scummvm)    build scummvm    "$SRC/scummvm/backends/platform/libretro/jni" HAVE_OPENGLES2= APP_SHORT_COMMANDS=true -j10 ;;
  esac
done
