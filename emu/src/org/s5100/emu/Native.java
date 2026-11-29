package org.s5100.emu;

/** JNI bridge to libs5100emu.so (jni/frontend.c). */
final class Native {
    static { System.loadLibrary("s5100emu"); }
    private Native() {}

    static native String load(String corePath, String romPath, String systemDir, String saveDir);
    static native void start();
    static native void setPaused(boolean paused);
    static native void shutdown();
    static native void setButtons(int mask);
    static native void setScale(int mode, boolean linear);
    static native float fps();
    static native void reset();
    static native boolean saveState(String path);
    static native boolean loadState(String path);
    static native boolean saveSram(String path);
    static native boolean loadSram(String path);
    static native void glInit();
    static native void glResize(int w, int h);
    static native void glDraw();
    static native void presetOption(String key, String value);
    static native String[] options();
    static native void setOption(String key, String value);
    static native void touch(int action, float x, float y);
    static native boolean shutdownRequested();
    static native void setBezel(int[] argb, int w, int h, float x0, float y0, float x1, float y1);
    static native void setGrid(float strength);

    // libretro joypad ids
    static final int B = 0, Y = 1, SELECT = 2, START = 3, UP = 4, DOWN = 5, LEFT = 6, RIGHT = 7,
        A = 8, X = 9, L = 10, R = 11;
}
