LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := s5100-vsyncd
LOCAL_SRC_FILES := vsyncd.c
LOCAL_CFLAGS := -O2 -Wall
LOCAL_LDFLAGS := -static
LOCAL_LDLIBS := -lm
include $(BUILD_EXECUTABLE)
