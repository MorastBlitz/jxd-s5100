# Hardware notes on the JXD S5100

English · [Deutsch](hardware.de.md) · [Back to the README](../README.md)

What was found out about the device during the project. Measured on one S5100 with Skelrom v1.2 ICS.

## Key data

| | |
| --- | --- |
| SoC | Amlogic AML8726-M ("Meson3"), 1× Cortex-A9 up to 1 GHz, NEON, Mali-400 |
| RAM | 512 MB (≈ 390 MB visible to Linux) |
| Display | 800×480, Goodix touchscreen (capacitive), connected internally in portrait orientation (`ro.sf.hwrotation=270`) |
| Charging chip | X-Powers AXP209 (I²C, `/sys/devices/i2c-2/2-0034`) |
| Storage | NAND with MTD partitions: bootloader, logo, aml_logo, recovery, boot, system (UBIFS), cache, userdata (UBIFS), NFTL (`/mnt/flash`) |
| Kernel | 2.6.34, LZMA uImage, built-in initramfs, **no high-resolution timers** (10 ms ticks) |
| Bluetooth | none |
| Analog stick | reports as a D-pad only (up/down/left/right keys), no analog values |

## Buttons

Driver `matrix_keyboard`: D-pad, `BTN_A/B/X/Y`, ENTER (Start), SPACE (Select).
`adc_keypad`: Home, Back, Menu, volume. `key_input`: power. There are no shoulder buttons.

### Buttons → touch (driver `matrix_key`)

`/sys/devices/platform/matrix_key.0/key` takes 17 numbers (worked out from the kernel function):

```
[0]    Mode: 0 off, 1 single points, 2 D-pad as joystick
Mode 1: A(x,y) B(x,y) X(x,y) Y(x,y) Up(x,y) Right(x,y) Down(x,y) Left(x,y)
Mode 2: joystick center(x,y), radius, A(x,y) B(x,y) X(x,y) Y(x,y), rest unused
```

Coordinates are screen pixels (800×480); (0,0) = not assigned. **While a mode is active, the assigned buttons send only touch
points instead of key presses.** The launcher therefore sets the mapping per app at launch and switches it off as soon as it is in
the foreground again.

## Charging chip AXP209

Register access (root only): write the register number in hexadecimal to `axp20_reg`, then read it (`REG[5e]=88`).

| Register | Meaning |
| --- | --- |
| `0x00` bit 0 | 1 = switched on by charger/USB, 0 = by the power button (measured: 0x39 vs. 0x38) |
| `0x5e`/`0x5f` | Chip temperature: `T = ((0x5e << 4) \| (0x5f & 0xf)) × 0.1 − 144.7 °C` |

The battery driver always reports 30.0 °C (a placeholder). The startup script publishes the temperature and the power-on reason for
the launcher in `/dev/s5100_pmic` and `/dev/s5100_bootsrc` (tmpfs, no flash wear).

## Display timing and refresh

Panel configuration in the kernel: 800×480 active, 928 clocks per line, **525 lines → 61.58 Hz** (measured; one line takes
30.93 µs). The games run at 59.7–60.1 frames per second.

| Register (CBUS) | Physical | Meaning |
| --- | --- | --- |
| `0x1c7b` ENCT_VIDEO_MAX_LNCNT | `0xc11071ec` | Lines per frame − 1. 540 → 541 lines → **59.76 Hz**. The kernel resets it to 524 whenever the display turns on. |
| `0x1d25` | `0xc1107494` | Current scan position: bits 0–15 line (0…484), bits 16–31 pixel (0…799). When the line jumps to 0, a new frame begins. |

**Android does not wait for the panel's refresh on this device.** `FBIO_WAITFORVSYNC` does not exist, `FBIOPAN_DISPLAY` returns
immediately, and there is no vsync interrupt. The time base is coarse as well: `clock_getres` reports 10 ms, the clock counts in
whole milliseconds, and `usleep(1000)` takes 10–17 ms. Apps therefore send their frames at a random phase (measured: 9–19.5 ms
apart), and the panel occasionally shows a frame twice or skips one. In fast motion, such as pinball, this is visible.

**Solution:** `vsyncd/`, a small root service (`/system/xbin/s5100-vsyncd`, started by the startup script):

- It reads the scan line twice per second and calculates when the current frame began (no waiting, hardly any CPU load). It refines
  the period over time and writes `"<frame start in ms> <period in ms> <counter>"` to `/dev/s5100_vsync` (CLOCK_MONOTONIC).
- It keeps the panel at 541 lines (59.76 Hz), also after every standby.
- `s5100-vsyncd -m` measures the refresh rate, `-c` checks the published phase against real refreshes.

The emulator reads these values, computes exactly one game frame per panel frame and sends it 1 ms after the frame begins (up to
4 ms later is still fine). SurfaceFlinger then has almost the whole frame for compositing, and each game frame appears exactly
once. The sound is stretched by the small difference in speed (59.76 instead of 59.73 Hz). Measured: 60 out of 60 frames per
second, at a constant 16.7 ms apart. The price: the emulator actively waits for the moment to send (with `sched_yield`), so the
CPU load rises during play.

## USB / Wi-Fi

The Wi-Fi chip (Realtek RTL8188CUS, `0bda:8176`) is connected internally to the second USB host (`dwc_otg`, IRQ 31) and stays
registered even when Wi-Fi is off. The controller then constantly generates **≈ 16,400 interrupts per second**. Unregistering it
through `authorized` crashes the kernel, and runtime power management for USB is not built into the kernel.

## Boot images

1. **Bootloader logo:** BMP, 800×480, 24-bit, in the partitions `logo` and `aml_logo` (`flash_image`).
2. **Kernel/init:** `/initlogo.rle` (565 RLE) in the kernel's initramfs (`boot` partition, LZMA uImage). `boot/repack_kernel.py`
   can replace it (it keeps the content the same size and recalculates the CRCs).
3. **Android:** `/system/media/bootanimation.zip` (frames rotated by 90° because of `hwrotation=270`).

On this device the `recovery` partition contains only a JXD picture: there is **no recovery**.

## Things to know about Android 4.0

- With an equal `versionCode`, the copy in `/system/app` wins over an update in `/data/app` after a restart.
- `pm disable` is not enough for "persistent" apps (SystemUI, Phone, HDMISwitch): Android loads them anyway. Only moving the APK out
  of `/system/app` frees the memory.
- Without SystemUI the battery warning is missing (the launcher provides one), and the lock screen stays invisibly in front of
  everything (launcher and emulator lift it with a window flag).
- The audio output fetches samples in bursts of ≈ 90 ms: do not time emulators by the sound.
- Command-line programs: build without PIE and preferably link statically (Android 4.0 does not start PIE programs).
- `usleep(1000)` sleeps 10–20 ms because of the missing high-resolution timers (this affected ScummVM).
