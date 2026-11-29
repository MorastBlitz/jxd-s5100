# Android 4.0 cannot run PIE executables; static so it does not depend on the device libc
APP_ABI := armeabi-v7a
APP_PLATFORM := android-16
APP_PIE := false
