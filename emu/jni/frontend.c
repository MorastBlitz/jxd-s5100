/*
 * S5100 Emu - minimal libretro frontend for the JXD S5100 (Android 4.0, Cortex-A9, Mali-400).
 *
 * Threads:
 *   emu thread   runs retro_run(); its speed is governed by the audio ring buffer
 *                (it blocks while the buffer is full), so game speed follows the audio clock
 *   GL thread    (GLSurfaceView) draws the newest finished frame at display refresh
 *   audio        OpenSL ES buffer-queue callback pulls 44.1 kHz stereo from the ring buffer
 * When the emulation falls behind (ring buffer nearly empty) the core is told to skip
 * rendering via RETRO_ENVIRONMENT_GET_AUDIO_VIDEO_ENABLE (frameskip, keeps speed and sound).
 */
#include <jni.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdarg.h>
#include <math.h>
#include <time.h>
#include <unistd.h>
#include <sys/resource.h>
#include <sched.h>
#include <sys/syscall.h>
#include <android/log.h>
#include <GLES2/gl2.h>
#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>
#include "libretro.h"

#define TAG "S5100Emu"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

#define OUT_RATE 44100
#define RING_FRAMES 8192            /* stereo frames, ~186 ms; the HAL pulls ~90 ms bursts */
#define RING_TARGET 4096            /* keep the ring about half full (dynamic rate control) */
#define CHUNK_FRAMES 512            /* OpenSL buffer size, ~11.6 ms */

/* ------------------------------------------------------------------ core */

static void *core_handle;
static struct {
    void (*init)(void);
    void (*deinit)(void);
    void (*set_environment)(retro_environment_t);
    void (*set_video_refresh)(retro_video_refresh_t);
    void (*set_audio_sample)(retro_audio_sample_t);
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t);
    void (*set_input_poll)(retro_input_poll_t);
    void (*set_input_state)(retro_input_state_t);
    void (*get_system_info)(struct retro_system_info *);
    void (*get_system_av_info)(struct retro_system_av_info *);
    void (*set_controller_port_device)(unsigned, unsigned);
    void (*reset)(void);
    void (*run)(void);
    size_t (*serialize_size)(void);
    bool (*serialize)(void *, size_t);
    bool (*unserialize)(const void *, size_t);
    bool (*load_game)(const struct retro_game_info *);
    void (*unload_game)(void);
    void *(*get_memory_data)(unsigned);
    size_t (*get_memory_size)(unsigned);
} core;

static char system_dir[512], save_dir[512];
static struct retro_system_av_info av;
static enum retro_pixel_format pixfmt = RETRO_PIXEL_FORMAT_0RGB1555;
static void *game_data;
static bool game_loaded;

/* ------------------------------------------------------------------ video (shared) */

static pthread_mutex_t frame_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t frame_cond = PTHREAD_COND_INITIALIZER;
static uint16_t *frame_buf;         /* converted to RGB565, width*height */
static unsigned frame_w, frame_h, frame_cap;
static volatile int frame_new;
static volatile int skip_video;
static float aspect = 4.f / 3.f;
static volatile int scale_mode;     /* 0 aspect, 1 integer, 2 stretch */

/* ------------------------------------------------------------------ audio ring */

static int16_t ring[RING_FRAMES * 2];
static volatile unsigned ring_r, ring_w;   /* frame indices, monotonically increasing */
static pthread_mutex_t ring_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t ring_cond = PTHREAD_COND_INITIALIZER;
static int hw_rate_set;                    /* 1 = locked to the panel (see hw vsync below) */
static double rs_base = 1.0, rs_step = 1.0, rs_pos = 0.0; /* linear resampler, in -> 44.1k */
static int16_t rs_prev[2];

/* ------------------------------------------------------------------ input / state */

static volatile unsigned buttons;          /* RETRO_DEVICE_ID_JOYPAD_* bitmask */

/*
 * Touch -> relative mouse (ScummVM only reads a real mouse on Android).
 * On touch-down the cursor is first pinned to the top-left corner with a huge
 * negative delta (the core clamps it), then moved to the finger; afterwards the
 * finger's movement is sent as deltas and the left button is held while touching.
 */
static volatile int touch_down, touch_fx, touch_fy;   /* finger in core frame pixels */
static int mouse_phase, mouse_cx, mouse_cy, mouse_dy_pending, mouse_left;
static float out_x0, out_y0, out_w, out_h;           /* last output rectangle (surface px) */
static volatile int running, paused, quit, in_run, shutdown_req;
static volatile float fps_emu;
static volatile int st_peak;
static double st_run_ms, st_up_ms, st_frame_ms, st_last_draw;
static volatile unsigned st_skipped, st_draws, st_callbacks, st_minfill = RING_FRAMES, st_newframes;

static const char *option_override(const char *key);

/* ================================================================== core options */

#define MAX_OPTS 96
#define MAX_VALS 128
typedef struct {
    char *key, *desc, *def;
    char *vals[MAX_VALS], *labels[MAX_VALS];
    int count, cur;
} opt_t;
static opt_t opts[MAX_OPTS];
static int nopts;
static volatile int opts_changed;
static char *pending_keys[MAX_OPTS], *pending_vals[MAX_OPTS];   /* set by Java before load */
static int npending;

static char *dupstr(const char *s) { return s ? strdup(s) : strdup(""); }

static const char *pending_value(const char *key) {
    for (int i = npending - 1; i >= 0; i--) if (!strcmp(pending_keys[i], key)) return pending_vals[i];
    return NULL;
}

static void opt_select(opt_t *o, const char *value) {
    for (int i = 0; value && i < o->count; i++) if (!strcmp(o->vals[i], value)) { o->cur = i; return; }
}

static opt_t *opt_add(const char *key, const char *desc) {
    for (int i = 0; i < nopts; i++) if (!strcmp(opts[i].key, key)) return NULL;   /* first wins */
    if (nopts >= MAX_OPTS) return NULL;
    opt_t *o = &opts[nopts++];
    memset(o, 0, sizeof *o);
    o->key = dupstr(key);
    o->desc = dupstr(desc);
    return o;
}

static void opt_finish(opt_t *o, const char *def) {
    o->def = dupstr(def ? def : (o->count ? o->vals[0] : ""));
    o->cur = 0;
    opt_select(o, o->def);
    const char *ov = option_override(o->key);
    if (ov) opt_select(o, ov);
    opt_select(o, pending_value(o->key));
}

static void opts_from_defs(const struct retro_core_option_definition *d) {
    for (; d && d->key; d++) {
        opt_t *o = opt_add(d->key, d->desc);
        if (!o) continue;
        for (int i = 0; i < MAX_VALS && d->values[i].value; i++) {
            o->vals[o->count] = dupstr(d->values[i].value);
            o->labels[o->count] = dupstr(d->values[i].label ? d->values[i].label : d->values[i].value);
            o->count++;
        }
        opt_finish(o, d->default_value);
    }
}

/* old style: "Description; a|b|c", first value is the default */
static void opts_from_variables(const struct retro_variable *v) {
    for (; v && v->key; v++) {
        const char *semi = strchr(v->value, ';');
        if (!semi) continue;
        char desc[256];
        size_t n = semi - v->value < 255 ? semi - v->value : 255;
        memcpy(desc, v->value, n);
        desc[n] = 0;
        opt_t *o = opt_add(v->key, desc);
        if (!o) continue;
        const char *p = semi + 1;
        while (*p == ' ') p++;
        while (*p && o->count < MAX_VALS) {
            const char *bar = strchr(p, '|');
            size_t len = bar ? (size_t)(bar - p) : strlen(p);
            char *val = (char *)malloc(len + 1);
            memcpy(val, p, len);
            val[len] = 0;
            o->vals[o->count] = val;
            o->labels[o->count] = dupstr(val);
            o->count++;
            if (!bar) break;
            p = bar + 1;
        }
        opt_finish(o, NULL);
    }
}

static const char *opt_value(const char *key) {
    for (int i = 0; i < nopts; i++)
        if (!strcmp(opts[i].key, key) && opts[i].count) return opts[i].vals[opts[i].cur];
    const char *p = pending_value(key);
    return p ? p : option_override(key);
}

/* ================================================================== libretro callbacks */

static void core_log(enum retro_log_level level, const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    __android_log_vprint(level >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, TAG, fmt, ap);
    va_end(ap);
}

static const char *option_override(const char *key) {
    /* sensible defaults for this device; everything else keeps the core's default */
    if (!strcmp(key, "gpsp_bios")) return "auto";
    if (!strcmp(key, "gpsp_drc")) return "enabled";
    if (!strcmp(key, "gambatte_gb_colorization")) return "auto";
    if (!strcmp(key, "picodrive_renderer")) return "fast";
    if (!strcmp(key, "picodrive_sound_rate")) return "44100";
    /* ScummVM: launcher GUI in SD 4:3 (640x480) instead of HD - software rendering on one core */
    if (!strcmp(key, "scummvm_gui_h_res")) return "480";
    if (!strcmp(key, "scummvm_gui_aspect_ratio")) return "0";
    if (!strcmp(key, "scummvm_samplerate")) return "44100 Hz";
    if (!strcmp(key, "scummvm_video_hw_acceleration")) return "disabled";
    /* the S5100 has no L/R: mouse buttons on A/B (defaults would be Space/Return) */
    if (!strcmp(key, "scummvm_mapper_a")) return "RETROKE_LEFT_BUTTON";
    if (!strcmp(key, "scummvm_mapper_b")) return "RETROKE_RIGHT_BUTTON";
    return NULL;
}

static bool environment(unsigned cmd, void *data) {
    switch (cmd) {
    case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
        ((struct retro_log_callback *)data)->log = core_log;
        return true;
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
        enum retro_pixel_format f = *(const enum retro_pixel_format *)data;
        if (f == RETRO_PIXEL_FORMAT_RGB565 || f == RETRO_PIXEL_FORMAT_XRGB8888 || f == RETRO_PIXEL_FORMAT_0RGB1555) {
            pixfmt = f;
            LOGI("pixel format %d (0=0RGB1555 1=XRGB8888 2=RGB565)", f);
            return true;
        }
        return false;
    }
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        *(const char **)data = system_dir;
        return true;
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        *(const char **)data = save_dir;
        return true;
    case RETRO_ENVIRONMENT_GET_CAN_DUPE:
        *(bool *)data = true;
        return true;
    case RETRO_ENVIRONMENT_GET_VARIABLE: {
        struct retro_variable *v = (struct retro_variable *)data;
        v->value = opt_value(v->key);
        return v->value != NULL;
    }
    case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
        *(bool *)data = opts_changed != 0;
        opts_changed = 0;
        return true;
    case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
        *(unsigned *)data = 1;
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS:
        opts_from_defs((const struct retro_core_option_definition *)data);
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL:
        opts_from_defs(((const struct retro_core_options_intl *)data)->us);
        return true;
    case RETRO_ENVIRONMENT_SET_VARIABLES:
        opts_from_variables((const struct retro_variable *)data);
        return true;
    case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY:
        return true;
    case RETRO_ENVIRONMENT_GET_AUDIO_VIDEO_ENABLE:
        /* bit 0 video, bit 1 audio */
        *(int *)data = skip_video ? 2 : 3;
        return true;
    case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
        return true;
    case RETRO_ENVIRONMENT_GET_LANGUAGE:
        *(unsigned *)data = RETRO_LANGUAGE_GERMAN;
        return true;
    case RETRO_ENVIRONMENT_SET_GEOMETRY: {
        const struct retro_game_geometry *g = (const struct retro_game_geometry *)data;
        av.geometry = *g;
        aspect = g->aspect_ratio > 0 ? g->aspect_ratio : (float)g->base_width / g->base_height;
        return true;
    }
    case RETRO_ENVIRONMENT_SHUTDOWN:            /* e.g. "Quit" in ScummVM's launcher */
        shutdown_req = 1;
        paused = 1;
        return true;
    case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
    case RETRO_ENVIRONMENT_SET_PERFORMANCE_LEVEL:
    case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
    case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
    case RETRO_ENVIRONMENT_SET_MEMORY_MAPS:
    case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO:
        return true;
    default:
        return false;
    }
}

static void video_refresh(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data) return;                      /* dupe frame: keep the old one */
    pthread_mutex_lock(&frame_lock);
    if (w * h > frame_cap) {
        free(frame_buf);
        frame_cap = w * h;
        frame_buf = (uint16_t *)malloc(frame_cap * 2);
    }
    if (w != frame_w || h != frame_h) LOGI("frame %ux%u pitch %u", w, h, (unsigned)pitch);
    frame_w = w;
    frame_h = h;
    const uint8_t *src = (const uint8_t *)data;
    if (pixfmt == RETRO_PIXEL_FORMAT_RGB565) {
        for (unsigned y = 0; y < h; y++) memcpy(frame_buf + y * w, src + y * pitch, w * 2);
    } else if (pixfmt == RETRO_PIXEL_FORMAT_XRGB8888) {
        for (unsigned y = 0; y < h; y++) {
            const uint32_t *s = (const uint32_t *)(src + y * pitch);
            uint16_t *d = frame_buf + y * w;
            for (unsigned x = 0; x < w; x++) {
                uint32_t c = s[x];
                d[x] = (uint16_t)(((c >> 8) & 0xf800) | ((c >> 5) & 0x07e0) | ((c >> 3) & 0x001f));
            }
        }
    } else {                                /* 0RGB1555 -> RGB565 */
        for (unsigned y = 0; y < h; y++) {
            const uint16_t *s = (const uint16_t *)(src + y * pitch);
            uint16_t *d = frame_buf + y * w;
            for (unsigned x = 0; x < w; x++) {
                uint16_t c = s[x];
                d[x] = (uint16_t)(((c & 0x7fe0) << 1) | ((c & 0x0200) >> 4) | (c & 0x001f));
            }
        }
    }
    frame_new = 1;
    pthread_cond_signal(&frame_cond);
    pthread_mutex_unlock(&frame_lock);
}

static unsigned ring_fill(void) { return ring_w - ring_r; }

/* push core samples through the linear resampler into the ring; blocks while full */
static size_t audio_batch(const int16_t *data, size_t frames) {
    /* dynamic rate control: fuller ring -> slightly fewer output samples (max +-0.5 %) */
    double dev = ((double)ring_fill() - RING_TARGET) / RING_TARGET;
    if (dev > 1) dev = 1;
    if (dev < -1) dev = -1;
    /* +-0.5 %; +-1 % when locked to the panel (missed refreshes make the game a bit slower) */
    rs_step = rs_base * (1.0 + (hw_rate_set == 1 ? 0.01 : 0.005) * dev);
    for (size_t i = 0; i < frames; i++) {
        int16_t l = data[i * 2], r = data[i * 2 + 1];
        if (abs(l) > st_peak) st_peak = abs(l);
        while (rs_pos < 1.0) {
            int16_t ol = (int16_t)(rs_prev[0] + (l - rs_prev[0]) * rs_pos);
            int16_t or_ = (int16_t)(rs_prev[1] + (r - rs_prev[1]) * rs_pos);
            pthread_mutex_lock(&ring_lock);
            if (ring_fill() < RING_FRAMES) {      /* full ring (should not happen): drop */
                unsigned idx = (ring_w % RING_FRAMES) * 2;
                ring[idx] = ol;
                ring[idx + 1] = or_;
                ring_w++;
            }
            pthread_mutex_unlock(&ring_lock);
            rs_pos += rs_step;
        }
        rs_pos -= 1.0;
        rs_prev[0] = l;
        rs_prev[1] = r;
    }
    return frames;
}

static void audio_sample(int16_t l, int16_t r) {
    int16_t s[2] = {l, r};
    audio_batch(s, 1);
}

static void input_poll(void) {}

static int16_t mouse_state(unsigned id) {
    if (id == RETRO_DEVICE_ID_MOUSE_X) {          /* the core asks X first, then Y, then buttons */
        int dx = 0;
        if (touch_down && mouse_phase == 0) { mouse_phase = 1; }
        if (!touch_down && mouse_phase) { mouse_phase = 0; }
        if (mouse_phase == 1) { dx = -30000; mouse_dy_pending = -30000; mouse_cx = mouse_cy = 0; mouse_phase = 2; }
        else if (mouse_phase >= 2) {
            dx = touch_fx - mouse_cx; mouse_dy_pending = touch_fy - mouse_cy;
            mouse_cx = touch_fx; mouse_cy = touch_fy;
            if (mouse_phase == 2) mouse_phase = 3; else mouse_phase = 4;
        } else mouse_dy_pending = 0;
        return (int16_t)dx;
    }
    if (id == RETRO_DEVICE_ID_MOUSE_Y) { int d = mouse_dy_pending; mouse_dy_pending = 0; return (int16_t)d; }
    if (id == RETRO_DEVICE_ID_MOUSE_LEFT) return touch_down && mouse_phase >= 4;   /* click once the cursor is there */
    return 0;
}

static int16_t input_state(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port == 0 && device == RETRO_DEVICE_MOUSE) return mouse_state(id);
    if (port != 0 || device != RETRO_DEVICE_JOYPAD) return 0;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)buttons;
    return (buttons >> id) & 1;
}

/* ================================================================== OpenSL ES */

static SLObjectItf sl_engine_obj, sl_mix_obj, sl_player_obj;
static SLEngineItf sl_engine;
static SLPlayItf sl_play;
static SLAndroidSimpleBufferQueueItf sl_queue;
static int16_t sl_buf[2][CHUNK_FRAMES * 2];
static int sl_cur;

static void sl_callback(SLAndroidSimpleBufferQueueItf q, void *ctx) {
    int16_t *b = sl_buf[sl_cur];
    sl_cur ^= 1;
    pthread_mutex_lock(&ring_lock);
    unsigned avail = ring_fill();
    unsigned n = avail < CHUNK_FRAMES ? avail : CHUNK_FRAMES;
    if (paused) n = 0;
    for (unsigned i = 0; i < n; i++) {
        unsigned idx = ((ring_r + i) % RING_FRAMES) * 2;
        b[i * 2] = ring[idx];
        b[i * 2 + 1] = ring[idx + 1];
    }
    ring_r += n;
    st_callbacks++;
    if (avail < st_minfill) st_minfill = avail;
    pthread_cond_signal(&ring_cond);
    pthread_mutex_unlock(&ring_lock);
    if (n < CHUNK_FRAMES) memset(b + n * 2, 0, (CHUNK_FRAMES - n) * 4);   /* underrun: silence */
    (*q)->Enqueue(q, b, CHUNK_FRAMES * 4);
}

static int audio_init(void) {
    if (slCreateEngine(&sl_engine_obj, 0, NULL, 0, NULL, NULL) != SL_RESULT_SUCCESS) return -1;
    (*sl_engine_obj)->Realize(sl_engine_obj, SL_BOOLEAN_FALSE);
    (*sl_engine_obj)->GetInterface(sl_engine_obj, SL_IID_ENGINE, &sl_engine);
    (*sl_engine)->CreateOutputMix(sl_engine, &sl_mix_obj, 0, NULL, NULL);
    (*sl_mix_obj)->Realize(sl_mix_obj, SL_BOOLEAN_FALSE);

    SLDataLocator_AndroidSimpleBufferQueue loc_q = {SL_DATALOCATOR_ANDROIDSIMPLEBUFFERQUEUE, 2};
    SLDataFormat_PCM fmt = {SL_DATAFORMAT_PCM, 2, SL_SAMPLINGRATE_44_1, SL_PCMSAMPLEFORMAT_FIXED_16,
                            SL_PCMSAMPLEFORMAT_FIXED_16, SL_SPEAKER_FRONT_LEFT | SL_SPEAKER_FRONT_RIGHT,
                            SL_BYTEORDER_LITTLEENDIAN};
    SLDataSource src = {&loc_q, &fmt};
    SLDataLocator_OutputMix loc_mix = {SL_DATALOCATOR_OUTPUTMIX, sl_mix_obj};
    SLDataSink sink = {&loc_mix, NULL};
    const SLInterfaceID ids[1] = {SL_IID_BUFFERQUEUE};
    const SLboolean req[1] = {SL_BOOLEAN_TRUE};
    if ((*sl_engine)->CreateAudioPlayer(sl_engine, &sl_player_obj, &src, &sink, 1, ids, req) != SL_RESULT_SUCCESS)
        return -2;
    (*sl_player_obj)->Realize(sl_player_obj, SL_BOOLEAN_FALSE);
    (*sl_player_obj)->GetInterface(sl_player_obj, SL_IID_PLAY, &sl_play);
    (*sl_player_obj)->GetInterface(sl_player_obj, SL_IID_BUFFERQUEUE, &sl_queue);
    (*sl_queue)->RegisterCallback(sl_queue, sl_callback, NULL);
    memset(sl_buf, 0, sizeof(sl_buf));
    (*sl_queue)->Enqueue(sl_queue, sl_buf[0], CHUNK_FRAMES * 4);
    (*sl_queue)->Enqueue(sl_queue, sl_buf[1], CHUNK_FRAMES * 4);
    (*sl_play)->SetPlayState(sl_play, SL_PLAYSTATE_PLAYING);
    return 0;
}

static void audio_shutdown(void) {
    if (sl_player_obj) { (*sl_player_obj)->Destroy(sl_player_obj); sl_player_obj = NULL; }
    if (sl_mix_obj) { (*sl_mix_obj)->Destroy(sl_mix_obj); sl_mix_obj = NULL; }
    if (sl_engine_obj) { (*sl_engine_obj)->Destroy(sl_engine_obj); sl_engine_obj = NULL; }
}

/* ================================================================== emu thread */

static double now_s(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec + t.tv_nsec / 1e9;
}

/*
 * Emulation is stepped from the GL thread, locked to the display refresh: every vsync
 * runs as many core frames as real time requires (time accumulator at the core's fps).
 * Display ~62 Hz vs. core 59.7 Hz -> now and then one frame is shown twice, every
 * emulated frame is shown. If the device is too slow the accumulator runs two frames
 * per vsync and the first one is not rendered (frameskip), speed stays correct.
 */
static double acc, last_t, stat_t0;
static int realtime_core;   /* core keeps its own wall-clock timing (ScummVM): one run per vsync */
/* vsync lock: if the measured display refresh is within 1.2 % of the core's fps, run exactly
   one core frame per display frame (perfectly even motion); audio rate control absorbs the
   small speed difference. Otherwise fall back to the time accumulator. */
static double vs_interval;          /* display frame interval (median of samples, s) */
static int vs_samples, vsync_lock;
static float vs_buf[240];
/* Real panel timing from s5100-vsyncd (JXD S5100): frame start phase + period in
   CLOCK_MONOTONIC ms. With it each frame is posted 1 ms after a refresh starts, so
   SurfaceFlinger has the whole frame to compose it before the next scan-out:
   every emulated frame is displayed exactly once. */
static double hw_phase, hw_period;
static int hw_vsync, hw_reads, hw_rate_set;
#define HW_POST_OFFSET_MS 1.0
#define HW_LATE_TOLERANCE_MS 4.0    /* up to this late after the ideal post time: post at once */
static unsigned st_late, st_waitsum;     /* diagnostics: frames that missed their refresh */

static void hw_vsync_read(void) {
    FILE *f = fopen("/dev/s5100_vsync", "r");
    double ph = 0, per = 0; int k = 0;
    if (f) {
        if (fscanf(f, "%lf %lf %d", &ph, &per, &k) == 3 && per > 12 && per < 25) {
            double age = now_s() * 1000.0 - ph;
            if (age >= -100 && age < 5000) { hw_phase = ph; hw_period = per; hw_vsync = 1; }
            else hw_vsync = 0;
        }
        fclose(f);
    } else hw_vsync = 0;
}

/* busy-yield until 1 ms after the next refresh start (clock and sleeps are too coarse for usleep) */
static void hw_vsync_wait(void) {
    if (!hw_vsync) return;
    double now = now_s() * 1000.0;
    double k = ceil((now - hw_phase - HW_POST_OFFSET_MS - HW_LATE_TOLERANCE_MS) / hw_period);
    double target = hw_phase + k * hw_period + HW_POST_OFFSET_MS;
    if (target - now > hw_period - 3) st_late++;          /* just missed the previous slot */
    st_waitsum += (unsigned)(target - now);
    while (now_s() * 1000.0 < target) sched_yield();
}
static int stat_frames;

static void emu_step(void) {
    double period = av.timing.fps > 1 ? 1.0 / av.timing.fps : 1.0 / 60.0;
    double t = now_s();
    if (last_t == 0 || paused) { last_t = t; acc = period; stat_t0 = t; }
    if (paused) return;
    double dt = t - last_t;
    acc += dt;
    last_t = t;
    if ((hw_reads++ % 30) == 0) hw_vsync_read();
    if (hw_vsync && !realtime_core) {
        if (!hw_rate_set) {        /* game runs at the panel rate: stretch audio by the same factor */
            double fps = av.timing.fps > 1 ? av.timing.fps : 60.0, refresh = 1000.0 / hw_period;
            if (fabs(refresh - fps) / fps < 0.03) {
                rs_base = (av.timing.sample_rate > 0 ? av.timing.sample_rate / OUT_RATE : 1.0) * refresh / fps;
                LOGI("hw vsync: panel %.3f Hz, core %.3f fps -> locked", refresh, fps);
            } else LOGI("hw vsync: panel %.3f Hz, core %.3f fps -> too far apart, time accumulator", refresh, fps);
            hw_rate_set = fabs(refresh - fps) / fps < 0.03 ? 1 : -1;
        }
        if (hw_rate_set == 1) {
            int n = dt > 2.5 * hw_period / 1000.0 ? 2 : 1;
            for (int i = 0; i < n && !paused; i++) {
                skip_video = (i + 1 < n);
                if (skip_video) st_skipped++;
                in_run = 1;
                double r0 = now_s();
                core.run();
                st_run_ms += (now_s() - r0) * 1000;
                in_run = 0;
                stat_frames++;
            }
            acc = 0;
            goto stats;
        }
    }
    if (!realtime_core && vs_samples < 240 && dt > 0.008 && dt < 0.025) {   /* learn the refresh */
        vs_buf[vs_samples] = (float)dt;
        if (++vs_samples == 240) {
            /* median: late frames (missed vsyncs) must not bias the estimate */
            for (int i = 1; i < 240; i++) {
                float v = vs_buf[i];
                int j = i - 1;
                while (j >= 0 && vs_buf[j] > v) { vs_buf[j + 1] = vs_buf[j]; j--; }
                vs_buf[j + 1] = v;
            }
            vs_interval = (vs_buf[119] + vs_buf[120]) / 2;
            double refresh = 1.0 / vs_interval, fps = av.timing.fps > 1 ? av.timing.fps : 60.0;
            /* up to 3 % off: run the game at the display rate (perfectly even motion) and
               stretch the audio by the same factor (pitch change below 1/2 semitone) */
            vsync_lock = fabs(refresh - fps) / fps < 0.03;
            if (vsync_lock) rs_base *= refresh / fps;
            LOGI("display %.2f Hz, core %.2f fps -> %s", refresh, fps, vsync_lock ? "vsync lock" : "time accumulator");
        }
    }
    if (vsync_lock) {
        /* one frame per vsync; a missed vsync (slow frame) gets one catch-up frame */
        int n = dt > 2.5 * vs_interval ? 2 : 1;   /* only a real stall gets a catch-up frame */
        for (int i = 0; i < n && !paused; i++) {
            skip_video = (i + 1 < n);
            if (skip_video) st_skipped++;
            in_run = 1;
            double r0 = now_s();
            core.run();
            st_run_ms += (now_s() - r0) * 1000;
            in_run = 0;
            stat_frames++;
        }
        acc = 0;
        goto stats;
    }
    if (acc > 4 * period) acc = 4 * period;    /* after a hiccup: no long catch-up burst */
    int runs = 0;
    if (realtime_core) {            /* no catch-up: the core paces itself by getMillis() */
        skip_video = 0;
        in_run = 1;
        double r0 = now_s();
        core.run();
        st_run_ms += (now_s() - r0) * 1000;
        in_run = 0;
        acc = 0;
        stat_frames++;
    }
    /* display (63 Hz) is faster than the cores (~60 fps): normally 0 or 1 frame per vsync.
       Only a real backlog (> 2.5 frames) runs extra frames, so timing jitter never drops one. */
    int maxruns = acc >= 2.5 * period ? 3 : 1;
    while (!realtime_core && acc >= period && runs < maxruns && !paused) {
        /* skip rendering only if another run follows in this vsync: the last one always renders */
        skip_video = (acc - period >= period) && (runs + 1 < maxruns);
        if (skip_video) st_skipped++;
        in_run = 1;
        core.run();
        in_run = 0;
        acc -= period;
        runs++;
        stat_frames++;
    }
stats:
    if (t - stat_t0 >= 1.0) {
        fps_emu = stat_frames / (t - stat_t0);
        LOGI("stats: emu %.1f fps, skipped %u, draws %u (new %u), audio cb %u, min fill %u, step %.4f, peak %d",
             fps_emu, st_skipped, st_draws, st_newframes, st_callbacks, st_minfill, rs_step / rs_base, st_peak);
        if (st_draws) LOGI("timing per draw: run %.1f ms, upload %.1f ms, whole frame %.1f ms, late %u, wait avg %u ms",
             st_run_ms / st_draws, st_up_ms / st_draws, st_frame_ms / st_draws, st_late, st_waitsum / st_draws);
        st_late = st_waitsum = 0;
        st_run_ms = st_up_ms = st_frame_ms = 0;
        st_skipped = st_draws = st_callbacks = st_newframes = 0;
        st_minfill = RING_FRAMES;
        st_peak = 0;
        stat_frames = 0;
        stat_t0 = t;
    }
}

/* ================================================================== GL */

static GLuint prog, tex, vbo;
static GLint u_grid, u_tsz;
/* bezel: picture around the game (assets/bezels), game fitted into bez_rect (0..1 screen) */
static GLuint bez_tex;
static uint8_t *bez_pending;            /* RGBA pixels waiting for upload on the GL thread */
static int bez_w, bez_h, bez_tw, bez_th, have_bezel, bez_dirty;
static float bez_rect[4];
static volatile float grid_strength;    /* LCD pixel grid, 0 = off */
static GLint a_pos, a_uv, u_tex;
static int surf_w, surf_h;
static unsigned tex_w, tex_h;
static int gl_filter_linear;

static GLuint shader(GLenum type, const char *src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, NULL);
    glCompileShader(s);
    return s;
}

static void gl_init(void) {
    const char *vs =
        "attribute vec2 pos; attribute vec2 uv; varying vec2 v;"
        "void main(){ v = uv; gl_Position = vec4(pos, 0.0, 1.0); }";
    const char *fs =
        "precision mediump float; varying vec2 v; uniform sampler2D t; uniform float grid; uniform vec2 tsz;"
        "void main(){ vec4 c = texture2D(t, v);"
        "  if (grid > 0.0) { vec2 f = fract(v * tsz); float e = max(step(0.78, f.x), step(0.78, f.y));"
        "    c.rgb *= 1.0 - grid * e; }"
        "  gl_FragColor = c; }";
    prog = glCreateProgram();
    glAttachShader(prog, shader(GL_VERTEX_SHADER, vs));
    glAttachShader(prog, shader(GL_FRAGMENT_SHADER, fs));
    glLinkProgram(prog);
    a_pos = glGetAttribLocation(prog, "pos");
    a_uv = glGetAttribLocation(prog, "uv");
    u_tex = glGetUniformLocation(prog, "t");
    u_grid = glGetUniformLocation(prog, "grid");
    u_tsz = glGetUniformLocation(prog, "tsz");
    glGenTextures(1, &bez_tex);
    bez_dirty = 1;
    glGenTextures(1, &tex);
    glGenBuffers(1, &vbo);
    tex_w = tex_h = 0;
}

static unsigned pot(unsigned v) { unsigned p = 1; while (p < v) p <<= 1; return p; }

static void gl_draw(void) {
    if (running) emu_step();
    pthread_mutex_lock(&frame_lock);
    unsigned w = frame_w, h = frame_h;
    if (!frame_buf || !w) {
        pthread_mutex_unlock(&frame_lock);
        glClearColor(0, 0, 0, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        return;
    }
    glBindTexture(GL_TEXTURE_2D, tex);
    if (pot(w) != tex_w || pot(h) != tex_h) {
        tex_w = pot(w);
        tex_h = pot(h);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB, tex_w, tex_h, 0, GL_RGB, GL_UNSIGNED_SHORT_5_6_5, NULL);
        frame_new = 1;
    }
    GLint f = gl_filter_linear ? GL_LINEAR : GL_NEAREST;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, f);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, f);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    st_draws++;
    { double tn = now_s(); if (st_last_draw > 0) st_frame_ms += (tn - st_last_draw) * 1000; st_last_draw = tn; }
    if (frame_new) {
        st_newframes++;
        double u0 = now_s();
        glPixelStorei(GL_UNPACK_ALIGNMENT, 2);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGB, GL_UNSIGNED_SHORT_5_6_5, frame_buf);
        st_up_ms += (now_s() - u0) * 1000;
        frame_new = 0;
    }
    pthread_mutex_unlock(&frame_lock);
    glViewport(0, 0, surf_w, surf_h);
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);

    /* bezel first (full screen), the game is drawn on top inside its window */
    pthread_mutex_lock(&frame_lock);
    if (bez_dirty && bez_pending) {
        bez_tw = pot(bez_w); bez_th = pot(bez_h);
        glBindTexture(GL_TEXTURE_2D, bez_tex);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, bez_tw, bez_th, 0, GL_RGBA, GL_UNSIGNED_BYTE, NULL);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, bez_w, bez_h, GL_RGBA, GL_UNSIGNED_BYTE, bez_pending);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        free(bez_pending);
        bez_pending = NULL;
        bez_dirty = 0;
    }
    int use_bezel = have_bezel && !bez_pending && bez_tw;
    pthread_mutex_unlock(&frame_lock);
    glUseProgram(prog);
    glActiveTexture(GL_TEXTURE0);
    glUniform1i(u_tex, 0);
    if (use_bezel) {
        float bu = (float)bez_w / bez_tw, bv = (float)bez_h / bez_th;
        float bq[] = {-1, -1, 0, bv,   1, -1, bu, bv,   -1, 1, 0, 0,   1, 1, bu, 0};
        glBindTexture(GL_TEXTURE_2D, bez_tex);
        glUniform1f(u_grid, 0);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, sizeof(bq), bq, GL_STREAM_DRAW);
        glEnableVertexAttribArray(a_pos);
        glEnableVertexAttribArray(a_uv);
        glVertexAttribPointer(a_pos, 2, GL_FLOAT, GL_FALSE, 16, (void *)0);
        glVertexAttribPointer(a_uv, 2, GL_FLOAT, GL_FALSE, 16, (void *)8);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        glBindTexture(GL_TEXTURE_2D, tex);
    }

    /* output rectangle */
    float dw, dh;
    float a = aspect > 0 ? aspect : (float)w / h;
    float cx = 0, cy = 0;                          /* centre offset in NDC (bezel window) */
    if (use_bezel) {
        float rw = (bez_rect[2] - bez_rect[0]) * surf_w, rh = (bez_rect[3] - bez_rect[1]) * surf_h;
        dh = rh; dw = dh * a;
        if (dw > rw) { dw = rw; dh = dw / a; }
        cx = (bez_rect[0] + bez_rect[2]) - 1.0f;   /* centre of the window, -1..1 */
        cy = 1.0f - (bez_rect[1] + bez_rect[3]);
    } else if (scale_mode == 2) { dw = surf_w; dh = surf_h; }
    else if (scale_mode == 1) {
        /* integer scale of the core's base height, width follows aspect */
        int k = surf_h / (int)h; if (k < 1) k = 1;
        dh = h * k; dw = dh * a;
        if (dw > surf_w) { dw = surf_w; dh = dw / a; }
    } else {
        dh = surf_h; dw = dh * a;
        if (dw > surf_w) { dw = surf_w; dh = dw / a; }
    }
    out_w = dw; out_h = dh;
    out_x0 = (surf_w - dw) / 2 + cx * surf_w / 2;
    out_y0 = (surf_h - dh) / 2 - cy * surf_h / 2;
    float x = dw / surf_w, y = dh / surf_h;
    float u = (float)w / tex_w, v = (float)h / tex_h;
    float quad[] = {cx - x, cy - y, 0, v,   cx + x, cy - y, u, v,   cx - x, cy + y, 0, 0,   cx + x, cy + y, u, 0};
    glUniform1f(u_grid, grid_strength);
    glUniform2f(u_tsz, (float)tex_w, (float)tex_h);
    glUseProgram(prog);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(quad), quad, GL_STREAM_DRAW);
    glEnableVertexAttribArray(a_pos);
    glEnableVertexAttribArray(a_uv);
    glVertexAttribPointer(a_pos, 2, GL_FLOAT, GL_FALSE, 16, (void *)0);
    glVertexAttribPointer(a_uv, 2, GL_FLOAT, GL_FALSE, 16, (void *)8);
    glActiveTexture(GL_TEXTURE0);
    glUniform1i(u_tex, 0);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    if (hw_rate_set == 1 && !paused) hw_vsync_wait();   /* GLSurfaceView swaps right after this */
}

/* ================================================================== save files */

static bool write_file(const char *path, const void *data, size_t size) {
    FILE *f = fopen(path, "wb");
    if (!f) return false;
    bool ok = fwrite(data, 1, size, f) == size;
    fclose(f);
    return ok;
}

static void *read_file(const char *path, size_t *size) {
    FILE *f = fopen(path, "rb");
    if (!f) return NULL;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    void *buf = malloc(n > 0 ? n : 1);
    if (fread(buf, 1, n, f) != (size_t)n) { free(buf); fclose(f); return NULL; }
    fclose(f);
    *size = n;
    return buf;
}

/* ================================================================== JNI */

#define JNIFN(name) Java_org_s5100_emu_Native_##name

static void stop_thread(void) {
    quit = 1;
    paused = 1;
    for (int i = 0; i < 50 && in_run; i++) usleep(10000);
    running = 0;
}

JNIEXPORT jstring JNICALL JNIFN(load)(JNIEnv *env, jclass cls, jstring jcore, jstring jrom,
                                      jstring jsys, jstring jsave) {
    const char *corep = (*env)->GetStringUTFChars(env, jcore, NULL);
    const char *romp = (*env)->GetStringUTFChars(env, jrom, NULL);
    const char *sysp = (*env)->GetStringUTFChars(env, jsys, NULL);
    const char *savep = (*env)->GetStringUTFChars(env, jsave, NULL);
    strncpy(system_dir, sysp, sizeof(system_dir) - 1);
    strncpy(save_dir, savep, sizeof(save_dir) - 1);
    char err[256] = "";

    core_handle = dlopen(corep, RTLD_LAZY | RTLD_LOCAL);
    if (!core_handle) { snprintf(err, sizeof err, "Kern nicht ladbar: %s", dlerror()); goto out; }
#define SYM(n) core.n = dlsym(core_handle, "retro_" #n); if (!core.n) { snprintf(err, sizeof err, "Symbol fehlt: retro_%s", #n); goto out; }
    SYM(init) SYM(deinit) SYM(set_environment) SYM(set_video_refresh) SYM(set_audio_sample)
    SYM(set_audio_sample_batch) SYM(set_input_poll) SYM(set_input_state) SYM(get_system_info)
    SYM(get_system_av_info) SYM(set_controller_port_device) SYM(reset) SYM(run) SYM(serialize_size)
    SYM(serialize) SYM(unserialize) SYM(load_game) SYM(unload_game) SYM(get_memory_data) SYM(get_memory_size)

    core.set_environment(environment);
    core.init();
    core.set_video_refresh(video_refresh);
    core.set_audio_sample(audio_sample);
    core.set_audio_sample_batch(audio_batch);
    core.set_input_poll(input_poll);
    core.set_input_state(input_state);

    struct retro_system_info si;
    memset(&si, 0, sizeof si);
    core.get_system_info(&si);
    LOGI("core %s %s, need_fullpath=%d", si.library_name, si.library_version, si.need_fullpath);
    realtime_core = si.library_name && strstr(si.library_name, "ScummVM") != NULL;

    struct retro_game_info gi = {romp, NULL, 0, NULL};
    if (!romp[0]) {                             /* no content: e.g. ScummVM's own launcher */
        if (!core.load_game(NULL)) { snprintf(err, sizeof err, "Kern startet nicht ohne Spiel"); goto out; }
        game_loaded = true;
        goto loaded;
    }
    if (!si.need_fullpath) {
        size_t n = 0;
        game_data = read_file(romp, &n);
        if (!game_data) { snprintf(err, sizeof err, "ROM nicht lesbar"); goto out; }
        gi.data = game_data;
        gi.size = n;
    }
    if (!core.load_game(&gi)) { snprintf(err, sizeof err, "Spiel konnte nicht geladen werden"); goto out; }
    game_loaded = true;
loaded:
    core.set_controller_port_device(0, RETRO_DEVICE_JOYPAD);

    core.get_system_av_info(&av);
    aspect = av.geometry.aspect_ratio > 0 ? av.geometry.aspect_ratio
                                          : (float)av.geometry.base_width / av.geometry.base_height;
    rs_base = rs_step = av.timing.sample_rate > 0 ? av.timing.sample_rate / OUT_RATE : 1.0;
    rs_pos = 0;
    LOGI("av: %ux%u aspect %.3f fps %.3f rate %.1f", av.geometry.base_width, av.geometry.base_height,
         aspect, av.timing.fps, av.timing.sample_rate);
out:
    (*env)->ReleaseStringUTFChars(env, jcore, corep);
    (*env)->ReleaseStringUTFChars(env, jrom, romp);
    (*env)->ReleaseStringUTFChars(env, jsys, sysp);
    (*env)->ReleaseStringUTFChars(env, jsave, savep);
    if (err[0]) LOGE("%s", err);
    return err[0] ? (*env)->NewStringUTF(env, err) : NULL;
}

JNIEXPORT void JNICALL JNIFN(start)(JNIEnv *env, jclass cls) {
    if (running || !game_loaded) return;
    ring_r = 0;
    ring_w = RING_TARGET;
    memset(ring, 0, sizeof(ring));
    quit = 0;
    paused = 0;
    audio_init();
    last_t = 0;
    running = 1;
}

JNIEXPORT void JNICALL JNIFN(setPaused)(JNIEnv *env, jclass cls, jboolean p) {
    paused = p;
    pthread_mutex_lock(&ring_lock);
    pthread_cond_broadcast(&ring_cond);
    pthread_mutex_unlock(&ring_lock);
    if (p) {   /* wait until the current retro_run() has returned (max ~0.5 s) */
        for (int i = 0; i < 50 && in_run; i++) usleep(10000);
    }
    if (sl_play) (*sl_play)->SetPlayState(sl_play, p ? SL_PLAYSTATE_PAUSED : SL_PLAYSTATE_PLAYING);
    if (!p) {   /* restart with a half-full silent ring */
        pthread_mutex_lock(&ring_lock);
        memset(ring, 0, sizeof(ring));
        ring_r = 0;
        ring_w = RING_TARGET;
        pthread_mutex_unlock(&ring_lock);
    }
}

JNIEXPORT void JNICALL JNIFN(shutdown)(JNIEnv *env, jclass cls) {
    stop_thread();
    audio_shutdown();
    if (game_loaded) { core.unload_game(); game_loaded = false; }
    if (core_handle) { core.deinit(); dlclose(core_handle); core_handle = NULL; }
    free(game_data);
    game_data = NULL;
}

JNIEXPORT void JNICALL JNIFN(setButtons)(JNIEnv *env, jclass cls, jint mask) { buttons = (unsigned)mask; }

JNIEXPORT void JNICALL JNIFN(setScale)(JNIEnv *env, jclass cls, jint mode, jboolean linear) {
    scale_mode = mode;
    gl_filter_linear = linear;
}

JNIEXPORT jfloat JNICALL JNIFN(fps)(JNIEnv *env, jclass cls) { return fps_emu; }

JNIEXPORT void JNICALL JNIFN(reset)(JNIEnv *env, jclass cls) { if (game_loaded) core.reset(); }

/* The following run while the emu thread is paused (Java pauses first). */

JNIEXPORT jboolean JNICALL JNIFN(saveState)(JNIEnv *env, jclass cls, jstring jpath) {
    if (!game_loaded) return JNI_FALSE;
    size_t n = core.serialize_size();
    if (!n) return JNI_FALSE;
    void *buf = malloc(n);
    bool ok = core.serialize(buf, n);
    const char *p = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (ok) ok = write_file(p, buf, n);
    (*env)->ReleaseStringUTFChars(env, jpath, p);
    free(buf);
    return ok;
}

JNIEXPORT jboolean JNICALL JNIFN(loadState)(JNIEnv *env, jclass cls, jstring jpath) {
    if (!game_loaded) return JNI_FALSE;
    const char *p = (*env)->GetStringUTFChars(env, jpath, NULL);
    size_t n = 0;
    void *buf = read_file(p, &n);
    (*env)->ReleaseStringUTFChars(env, jpath, p);
    if (!buf) return JNI_FALSE;
    bool ok = core.unserialize(buf, n);
    free(buf);
    return ok;
}

JNIEXPORT jboolean JNICALL JNIFN(saveSram)(JNIEnv *env, jclass cls, jstring jpath) {
    if (!game_loaded) return JNI_FALSE;
    void *d = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t n = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!d || !n) return JNI_FALSE;
    const char *p = (*env)->GetStringUTFChars(env, jpath, NULL);
    bool ok = write_file(p, d, n);
    (*env)->ReleaseStringUTFChars(env, jpath, p);
    return ok;
}

JNIEXPORT jboolean JNICALL JNIFN(loadSram)(JNIEnv *env, jclass cls, jstring jpath) {
    if (!game_loaded) return JNI_FALSE;
    void *d = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t n = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!d || !n) return JNI_FALSE;
    const char *p = (*env)->GetStringUTFChars(env, jpath, NULL);
    size_t fn = 0;
    void *buf = read_file(p, &fn);
    (*env)->ReleaseStringUTFChars(env, jpath, p);
    if (!buf) return JNI_FALSE;
    memcpy(d, buf, fn < n ? fn : n);
    free(buf);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL JNIFN(glInit)(JNIEnv *env, jclass cls) {
    setpriority(PRIO_PROCESS, (id_t)syscall(__NR_gettid), -16);   /* same as the emu thread */
    gl_init();
}

JNIEXPORT void JNICALL JNIFN(glResize)(JNIEnv *env, jclass cls, jint w, jint h) { surf_w = w; surf_h = h; }

JNIEXPORT void JNICALL JNIFN(glDraw)(JNIEnv *env, jclass cls) { gl_draw(); }

/* ---------------------------------------------------------------- options for the Java menu */

JNIEXPORT void JNICALL JNIFN(presetOption)(JNIEnv *env, jclass cls, jstring jk, jstring jv) {
    if (npending >= MAX_OPTS) return;
    const char *k = (*env)->GetStringUTFChars(env, jk, NULL);
    const char *v = (*env)->GetStringUTFChars(env, jv, NULL);
    pending_keys[npending] = strdup(k);
    pending_vals[npending] = strdup(v);
    npending++;
    (*env)->ReleaseStringUTFChars(env, jk, k);
    (*env)->ReleaseStringUTFChars(env, jv, v);
}

/* one line per option: key \t description \t default \t current \t v1 \x1f l1 \x1e v2 \x1f l2 ... */
JNIEXPORT jobjectArray JNICALL JNIFN(options)(JNIEnv *env, jclass cls) {
    jobjectArray arr = (*env)->NewObjectArray(env, nopts, (*env)->FindClass(env, "java/lang/String"), NULL);
    for (int i = 0; i < nopts; i++) {
        opt_t *o = &opts[i];
        size_t len = strlen(o->key) + strlen(o->desc) + strlen(o->def) + 16;
        for (int j = 0; j < o->count; j++) len += strlen(o->vals[j]) + strlen(o->labels[j]) + 2;
        len += strlen(o->count ? o->vals[o->cur] : "");
        char *b = (char *)malloc(len);
        int p = sprintf(b, "%s\t%s\t%s\t%s\t", o->key, o->desc, o->def, o->count ? o->vals[o->cur] : "");
        for (int j = 0; j < o->count; j++)
            p += sprintf(b + p, "%s%s\x1f%s", j ? "\x1e" : "", o->vals[j], o->labels[j]);
        (*env)->SetObjectArrayElement(env, arr, i, (*env)->NewStringUTF(env, b));
        free(b);
    }
    return arr;
}

JNIEXPORT void JNICALL JNIFN(setOption)(JNIEnv *env, jclass cls, jstring jk, jstring jv) {
    const char *k = (*env)->GetStringUTFChars(env, jk, NULL);
    const char *v = (*env)->GetStringUTFChars(env, jv, NULL);
    for (int i = 0; i < nopts; i++) if (!strcmp(opts[i].key, k)) { opt_select(&opts[i], v); opts_changed = 1; }
    (*env)->ReleaseStringUTFChars(env, jk, k);
    (*env)->ReleaseStringUTFChars(env, jv, v);
}

/* touch on the game surface, in surface pixels; action 0 down/move, 1 up */
JNIEXPORT void JNICALL JNIFN(touch)(JNIEnv *env, jclass cls, jint action, jfloat x, jfloat y) {
    if (action == 1) { touch_down = 0; return; }
    if (out_w <= 0 || !frame_w) return;
    float fx = (x - out_x0) / out_w * frame_w, fy = (y - out_y0) / out_h * frame_h;
    if (fx < 0) fx = 0;
    if (fy < 0) fy = 0;
    if (fx > frame_w - 1) fx = frame_w - 1;
    if (fy > frame_h - 1) fy = frame_h - 1;
    touch_fx = (int)fx;
    touch_fy = (int)fy;
    touch_down = 1;
}

JNIEXPORT jboolean JNICALL JNIFN(shutdownRequested)(JNIEnv *env, jclass cls) { return shutdown_req != 0; }

/* bezel picture (ARGB ints from Android) + game window in 0..1 screen coordinates; null = off */
JNIEXPORT void JNICALL JNIFN(setBezel)(JNIEnv *env, jclass cls, jintArray px, jint w, jint h,
                                       jfloat x0, jfloat y0, jfloat x1, jfloat y1) {
    pthread_mutex_lock(&frame_lock);
    free(bez_pending);
    bez_pending = NULL;
    if (!px) { have_bezel = 0; pthread_mutex_unlock(&frame_lock); return; }
    jint *src = (*env)->GetIntArrayElements(env, px, NULL);
    bez_pending = (uint8_t *)malloc(w * h * 4);
    for (int i = 0; i < w * h; i++) {
        uint32_t c = (uint32_t)src[i];
        bez_pending[i * 4] = (c >> 16) & 0xff;
        bez_pending[i * 4 + 1] = (c >> 8) & 0xff;
        bez_pending[i * 4 + 2] = c & 0xff;
        bez_pending[i * 4 + 3] = 0xff;
    }
    (*env)->ReleaseIntArrayElements(env, px, src, JNI_ABORT);
    bez_w = w; bez_h = h;
    bez_rect[0] = x0; bez_rect[1] = y0; bez_rect[2] = x1; bez_rect[3] = y1;
    have_bezel = 1;
    bez_dirty = 1;
    pthread_mutex_unlock(&frame_lock);
}

JNIEXPORT void JNICALL JNIFN(setGrid)(JNIEnv *env, jclass cls, jfloat strength) { grid_strength = strength; }
