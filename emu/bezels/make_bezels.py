"""Bezels (own drawings) for the S5100 Emu, 800x480. Each entry also defines the game
window (x0,y0,x1,y1) in which the game picture is fitted. Writes assets/bezels/<name>.png
and assets/bezels/bezels.txt ("name x0 y0 x1 y1")."""
import os, random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 800, 480
base = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(base, '..', 'assets', 'bezels')
FONT = os.path.join(base, '..', 'assets', 'fonts', 'DejaVuSansMono-Bold.ttf')

def plastic(col, noise=6, seed=1):
    rnd = random.Random(seed)
    im = Image.new('RGB', (W, H), col)
    px = im.load()
    for y in range(H):
        for x in range(0, W, 2):
            d = rnd.randint(-noise, noise)
            c = tuple(max(0, min(255, v + d)) for v in col)
            px[x, y] = c
            if x + 1 < W: px[x + 1, y] = c
    return im.filter(ImageFilter.GaussianBlur(0.6))

def vgrad(im, box, top, bottom, radius=0):
    """vertical gradient fill inside a rounded box"""
    x0, y0, x1, y1 = box
    g = Image.new('RGB', (x1 - x0, y1 - y0))
    d = ImageDraw.Draw(g)
    for y in range(y1 - y0):
        t = y / max(1, y1 - y0 - 1)
        d.line([0, y, x1 - x0, y], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))
    m = Image.new('L', g.size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, g.size[0] - 1, g.size[1] - 1], radius=radius, fill=255)
    im.paste(g, (x0, y0), m)

def led(d, cx, cy, col, label=None, r=10, label_px=9):
    d.ellipse([cx - r - 3, cy - r - 3, cx + r + 3, cy + r + 3], fill=(30, 30, 30))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col)
    h = max(1, r * 2 // 5)
    d.ellipse([cx - r * 0.6, cy - r * 0.7, cx - r * 0.6 + h * 1.5, cy - r * 0.7 + h * 1.5],
              fill=tuple(min(255, c + 90) for c in col))
    if label:
        f = ImageFont.truetype(FONT, label_px)
        w = d.textlength(label, font=f)
        d.text((cx - w / 2, cy + r + 8), label, font=f, fill=(225, 225, 230))

def screen_frame(d, win, border, col):
    x0, y0, x1, y1 = win
    d.rectangle([x0 - border, y0 - border, x1 + border - 1, y1 + border - 1], fill=col)

def handheld(name, body, lens, lens_box, win, led_col, stripes=False, grille=False, round_corner=60, led_r=10):
    im = plastic(body)
    d = ImageDraw.Draw(im)
    x0, y0, x1, y1 = lens_box
    # lens with a big rounded lower-right corner (small radius elsewhere)
    m = Image.new('L', (W, H), 0)
    md = ImageDraw.Draw(m)
    md.rounded_rectangle(lens_box, radius=14, fill=255)
    md.rectangle([x1 - round_corner, y1 - round_corner, x1, y1], fill=0)
    md.pieslice([x1 - 2 * round_corner, y1 - 2 * round_corner, x1, y1], 0, 90, fill=255)
    lens_img = Image.new('RGB', (W, H), lens)
    vgrad(lens_img, (x0, y0, x1, y1), tuple(min(255, c + 14) for c in lens), lens)
    im.paste(lens_img, (0, 0), m)
    d = ImageDraw.Draw(im)
    if stripes:
        d.rectangle([x0 + 24, 6, x1 - 24, 8], fill=(120, 45, 95))
        d.rectangle([x0 + 24, 12, x1 - 24, 14], fill=(45, 45, 110))
    screen_frame(d, win, 6, (20, 22, 26))
    led(d, (x0 + win[0]) // 2, H // 2 - 40, led_col, 'BATTERY' if stripes else None, r=led_r)
    if grille:
        for gy in range(150, 330, 18):
            for gx in range(win[2] + 22, x1 - 16, 18):
                d.ellipse([gx - 4, gy - 4, gx + 4, gy + 4], fill=(12, 12, 12))
    return im

def tv(name, win):
    im = plastic((40, 38, 36), 5, 3)
    d = ImageDraw.Draw(im)
    x0, y0, x1, y1 = win
    # glass surround with rounded corners and a soft highlight
    vgrad(im, (x0 - 22, y0 - 12, x1 + 22, y1 + 12), (28, 28, 30), (8, 8, 10), radius=34)
    d = ImageDraw.Draw(im)
    d.rectangle([x0 - 4, y0 - 4, x1 + 3, y1 + 3], fill=(0, 0, 0))
    # speaker slots left, knobs + power LED right
    for i in range(9):
        d.rounded_rectangle([18, 150 + i * 20, 66, 158 + i * 20], radius=4, fill=(18, 18, 18))
    for cy in (190, 270):
        d.ellipse([W - 70, cy - 20, W - 30, cy + 20], fill=(20, 20, 20))
        d.ellipse([W - 64, cy - 14, W - 36, cy + 14], fill=(70, 68, 66))
        d.line([W - 50, cy - 12, W - 50, cy - 2], fill=(20, 20, 20), width=3)
    led(d, W - 50, 360, (230, 30, 30))
    return im

# game windows (aspect-correct)
GB_WIN = (160, 24, 640, 456)     # 480x432 = 10:9
GBA_WIN = (64, 18, 736, 466)     # 672x448 = 3:2
TV_WIN = (100, 18, 700, 468)     # 600x450 = 4:3

defs = {
    'gb':  (handheld('gb', (196, 196, 190), (84, 88, 104), (96, -20, 704, 474), GB_WIN, (220, 25, 25), stripes=True), GB_WIN),
    'gbc': (handheld('gbc', (92, 64, 140), (26, 26, 30), (100, -20, 700, 470), GB_WIN, (220, 25, 25), round_corner=40), GB_WIN),
    'gg':  (handheld('gg', (34, 34, 36), (16, 16, 18), (96, -20, 704, 474), GB_WIN, (40, 200, 60), grille=True, round_corner=30), GB_WIN),
    'gba': (handheld('gba', (60, 56, 120), (20, 20, 26), (46, 4, 754, 478), GBA_WIN, (40, 200, 60), round_corner=20, led_r=4), GBA_WIN),
    'tv':  (tv('tv', TV_WIN), TV_WIN),
}
os.makedirs(out, exist_ok=True)
with open(os.path.join(out, 'bezels.txt'), 'w') as f:
    for n, (im, win) in defs.items():
        im.save(os.path.join(out, n + '.png'), optimize=True)
        f.write('%s %d %d %d %d\n' % ((n,) + win))
print('ok', list(defs))
