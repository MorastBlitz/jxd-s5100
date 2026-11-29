LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE    := s5100emu
LOCAL_SRC_FILES := frontend.c
LOCAL_CFLAGS    := -O2 -std=gnu99 -Wall -Wno-unused-parameter
LOCAL_LDLIBS    := -llog -lGLESv2 -lOpenSLES -ldl -lm
LOCAL_ARM_MODE  := arm
include $(BUILD_SHARED_LIBRARY)
