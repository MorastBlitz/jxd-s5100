#!/bin/bash
# Builds vsyncd/build/s5100-vsyncd (static ARMv7 executable, no PIE for Android 4.0)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ln -sfn "$HERE" ~/.cache/s5100/vsyncd      # ndk-build cannot handle spaces in the path
cd ~/.cache/s5100/vsyncd
arch -x86_64 ~/.cache/s5100/android-ndk-r18b/ndk-build NDK_PROJECT_PATH=. NDK_OUT=$HOME/.cache/s5100/obj/vsyncd NDK_LIBS_OUT=$HOME/.cache/s5100/obj/vsyncd/libs >/dev/null
mkdir -p "$HERE/build" && cp ~/.cache/s5100/obj/vsyncd/libs/armeabi-v7a/s5100-vsyncd "$HERE/build/"
ls -l "$HERE/build/s5100-vsyncd"
