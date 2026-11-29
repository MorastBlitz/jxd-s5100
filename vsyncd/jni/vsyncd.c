/*
 * s5100-vsyncd - publishes the real display refresh of the JXD S5100.
 *
 * Android on this device never waits for the panel's vertical sync (no FBIO_WAITFORVSYNC,
 * pan_display returns at once), and timers are coarse (10 ms ticks, 1 ms clock). Apps
 * therefore post frames at random phases and fast motion judders. The display encoder has
 * a scan position register (CBUS 0x1d25: bits 0-15 line, 16-31 pixel); when the line
 * number drops, a new frame started. Twice a second this daemon catches such a wrap
 * (busy-polling at most one frame, ~3 % CPU) and writes
 *     /dev/s5100_vsync:  "<wrap time ms> <period ms> <samples>\n"
 * with CLOCK_MONOTONIC milliseconds and the period averaged over a long window, so that
 * the emulator can place each frame right after a refresh. Runs as root from 90gametune.
 */
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include <time.h>
#include <unistd.h>
#include <sched.h>
#include <math.h>

#define CBUS_PHYS 0xC1100000u
#define REG_SCAN  0x1d25
#define OUT       "/dev/s5100_vsync"
#define REG_LNCNT 0x1c7b                 /* ENCT_VIDEO_MAX_LNCNT: lines per frame - 1 */
#define PANEL_DEFAULT_LNCNT 524           /* S5100 panel as set by the kernel: 61.58 Hz */
#define PANEL_GAME_LNCNT 540              /* 541 lines: 59.76 Hz, next to the consoles' 59.7-60.1 */
#define LINE_US (16239.1 / 525.0)         /* measured: 525 lines = 16.2391 ms */

static double now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1e6;
}

int main(int argc, char **argv) {
    int fd = open("/dev/mem", O_RDWR | O_SYNC);
    if (fd < 0) { perror("/dev/mem"); return 1; }
    uint32_t page = (CBUS_PHYS + REG_SCAN * 4) & ~0xfffu;
    volatile uint32_t *base = (volatile uint32_t *)syscall(__NR_mmap2, 0, 0x1000, PROT_READ | PROT_WRITE,
                                                             MAP_SHARED, fd, page >> 12);
    if (base == MAP_FAILED || base == NULL) { perror("mmap"); return 1; }
    volatile uint32_t *scan = base + (((CBUS_PHYS + REG_SCAN * 4) & 0xfff) / 4);
    int once = argc > 1 && !strcmp(argv[1], "-1");

    if (argc > 1 && !strcmp(argv[1], "-t")) {      /* trace raw values (diagnostics) */
        struct sched_param sp = { .sched_priority = 50 };
        sched_setscheduler(0, SCHED_FIFO, &sp);
        double t0 = now_ms(); uint32_t prev = 0xffffffff; int k = 0;
        while (now_ms() - t0 < 120 && k < 400) {
            uint32_t v = *scan;
            if ((v & 0xffff) / 16 != (prev & 0xffff) / 16) { printf("%.0f:%u/%u ", now_ms() - t0, v & 0xffff, v >> 16); k++; }
            prev = v;
        }
        printf("\n");
        return 0;
    }
    if (argc > 1 && !strcmp(argv[1], "-c")) {      /* check: real wraps vs. published phase */
        FILE *f = fopen(OUT, "r");
        double ph = 0, per = 0; int k = 0;
        if (!f || fscanf(f, "%lf %lf %d", &ph, &per, &k) != 3) { puts("no data"); return 1; }
        fclose(f);
        struct sched_param sp = { .sched_priority = 50 };
        sched_setscheduler(0, SCHED_FIFO, &sp);
        double t0 = now_ms(); unsigned prev = *scan & 0xffff; int hist[40] = {0}, n = 0;
        while (now_ms() - t0 < 2000) {
            unsigned line = *scan & 0xffff;
            if (line + 100 < prev) {
                double off = fmod(now_ms() - ph, per); if (off > per / 2) off -= per;
                int b = (int)(off + 20); if (b >= 0 && b < 40) hist[b]++; n++;
            }
            prev = line;
        }
        printf("%d wraps, offset to predicted frame start (ms:count): ", n);
        for (int b = 0; b < 40; b++) if (hist[b]) printf("%d:%d ", b - 20, hist[b]);
        printf("\n");
        return 0;
    }

    if (argc > 1 && !strcmp(argv[1], "-m")) {      /* measure refresh precisely over 6 s */
        struct sched_param sp = { .sched_priority = 50 };
        sched_setscheduler(0, SCHED_FIFO, &sp);
        static double w[1000];
        int n = 0;
        double t0 = now_ms();
        unsigned prev = *scan & 0xffff;
        while (now_ms() - t0 < 6000 && n < 1000) {
            unsigned line = *scan & 0xffff;
            if (line + 100 < prev) w[n++] = now_ms();
            prev = line;
        }
        /* median interval, then count missed wraps by rounding each gap */
        static double d[1000];
        int m = 0;
        for (int i = 1; i < n; i++) d[m++] = w[i] - w[i - 1];
        for (int i = 1; i < m; i++) { double v = d[i]; int j = i - 1; while (j >= 0 && d[j] > v) { d[j + 1] = d[j]; j--; } d[j + 1] = v; }
        double med = d[m / 2];
        long frames = 0;
        for (int i = 1; i < n; i++) frames += (long)((w[i] - w[i - 1]) / med + 0.5);
        double per = (w[n - 1] - w[0]) / frames;
        printf("%d wraps, %ld frames in %.0f ms: period %.4f ms = %.3f Hz (median gap %.1f)\n",
               n, frames, w[n - 1] - w[0], per, 1000.0 / per, med);
        return 0;
    }

    /* ---------------- daemon ----------------
     * Never busy-waits: the scan line number itself tells how long ago the frame started.
     * line time = period / total lines; total lines = ENCT_VIDEO_MAX_LNCNT + 1.
     * The period is refined from the drift of the frame-start estimates over time. */
    volatile uint32_t *lncnt = (volatile uint32_t *)syscall(__NR_mmap2, 0, 0x1000, PROT_READ | PROT_WRITE,
                                MAP_SHARED, fd, ((CBUS_PHYS + REG_LNCNT * 4) & ~0xfffu) >> 12);
    if (lncnt == MAP_FAILED || lncnt == NULL) { perror("mmap lncnt"); return 1; }
    lncnt += ((CBUS_PHYS + REG_LNCNT * 4) & 0xfff) / 4;

    double ref = 0, period = 0;     /* ref: a frame start; period: ms per frame */
    long frames = 0;
    int samples = 0;
    for (;;) {
        /* the LCD driver restores 525 lines whenever the screen turns on: keep ~59.76 Hz */
        if (*lncnt == PANEL_DEFAULT_LNCNT) *lncnt = PANEL_GAME_LNCNT;
        unsigned total = (*lncnt & 0xffff) + 1;
        double nominal = LINE_US * total / 1000.0;
        unsigned line = *scan & 0xffff;
        double t = now_ms();
        if (line > 0 && line < 500) {
            double start = t - line * LINE_US / 1000.0;      /* this frame started here */
            if (period <= 0 || fabs(period - nominal) > nominal * 0.01) {   /* first run or new timing */
                period = nominal; ref = start; frames = 0;
            } else {
                long n = (long)((start - ref) / period + 0.5);
                if (n > 600) {                                /* refine after >10 s */
                    double p = (start - ref) / n;
                    if (fabs(p - nominal) < nominal * 0.005) period = period * 0.8 + p * 0.2;
                }
                frames = n;
                if (n > 36000) { ref = start; frames = 0; }  /* restart after ~10 min */
            }
            /* best current frame start estimate: project ref forward, then nudge toward this sample */
            double proj = ref + (long)((start - ref) / period + 0.5) * period;
            double err = start - proj;
            if (fabs(err) < period / 2) ref += err * 0.1;  /* slow phase tracking, ignores outliers */
            samples++;
            char buf[96];
            int len = snprintf(buf, sizeof buf, "%.2f %.5f %d\n", proj + err * 0.1, period, samples);
            int o = open(OUT ".tmp", O_WRONLY | O_CREAT | O_TRUNC, 0644);
            if (o >= 0) { write(o, buf, len); close(o); rename(OUT ".tmp", OUT); }
            if (once) { fputs(buf, stdout); if (samples >= 20) return 0; }
        }
        usleep(once ? 100000 : 500000);
    }
}
