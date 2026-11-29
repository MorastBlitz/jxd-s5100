"""MU/TH/UR-style splash, drawn from scratch (no copied artwork).
draw(textured) -> 800x480 RGB image. textured=False gives a crisp version
with few colour runs, small enough for the 565-RLE init logo."""
import math, os, random
from PIL import Image, ImageDraw, ImageFont

W, H = 800, 480
G = (0x33, 0xff, 0x55)
DARK = (0x0a, 0x30, 0x12)
base = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(base, '..', 'launcher', 'assets', 'fonts', 'DejaVuSansMono-Bold.ttf')

def wide_text(txt, size, stretch, color):
    f = ImageFont.truetype(FONT, size)
    w = int(f.getlength(txt)) + 4
    im = Image.new('L', (w, size + 10), 0)
    ImageDraw.Draw(im).text((2, 0), txt, font=f, fill=255)
    im = im.resize((int(w * stretch), size + 10), Image.NEAREST)
    return im.point(lambda v: 255 if v > 110 else 0)

def emblem(d, cx, top, crisp):
    BLACK = (0, 0, 0)
    # top bar, two halves with a small notch in the middle
    bw, bh = 345, 26
    d.rounded_rectangle([cx - bw, top, cx - 5, top + bh], radius=12, fill=G)
    d.rounded_rectangle([cx + 5, top, cx + bw, top + bh], radius=12, fill=G)
    cy = top + bh + 6          # wings hang below the bar
    # 4 feather bands: thick at the tips, thin towards the centre bottom
    rx, ry = 340, 150
    for band in range(4):
        thick_x, thick_y = 30, 20
        d.pieslice([cx - rx, cy - ry, cx + rx, cy + ry], 0, 180, fill=G)
        rx -= thick_x; ry -= thick_y
        d.pieslice([cx - rx, cy - ry, cx + rx, cy + ry], 0, 180, fill=BLACK)
        rx -= 8; ry -= 7
    # feather cuts (radial), denser on the outer part
    for i in range(1, 30):
        a = math.pi * i / 30
        x1, y1 = cx + 100 * math.cos(a), cy + 40 * math.sin(a)
        x2, y2 = cx + 350 * math.cos(a), cy + 160 * math.sin(a)
        d.line([x1, y1, x2, y2], fill=BLACK, width=5)
    # centre: clear area, dome below the bar, sun disc inside the dome
    d.pieslice([cx - 125, cy - 95, cx + 125, cy + 95], 0, 180, fill=BLACK)
    d.rectangle([cx - 125, cy - 6, cx + 125, cy + 1], fill=BLACK)
    d.pieslice([cx - 112, cy - 84, cx + 112, cy + 84], 0, 180, fill=G)
    d.ellipse([cx - 34, cy - 4, cx + 34, cy + 64], fill=BLACK)
    d.ellipse([cx - 27, cy + 3, cx + 27, cy + 57], fill=G)

def background(d, seed=7):
    rnd = random.Random(seed)
    # faint data columns like a terminal behind the logo
    f = ImageFont.truetype(FONT, 14)
    for row in range(0, H, 22):
        x = rnd.randint(-40, 0)
        while x < W:
            n = rnd.randint(2, 7)
            s = ''.join(rnd.choice('0123456789ABCDEF  ') for _ in range(n))
            d.text((x, row), s, font=f, fill=DARK)
            x += int(f.getlength(s)) + rnd.randint(30, 140)
    # circuit traces in the middle
    for k in range(40):
        x = 400 + rnd.randint(-160, 160)
        y = 240 + rnd.randint(-150, 150)
        l = rnd.randint(20, 90)
        if rnd.random() < .5: d.line([x, y, x + l, y], fill=DARK, width=2)
        else: d.line([x, y, x, y + l], fill=DARK, width=2)

def draw(textured=True, status=None, cursor=False):
    from PIL import ImageFilter
    img = Image.new('RGB', (W, H), (0, 0, 0))
    if textured:   # blurred terminal behind the logo
        bg = Image.new('RGB', (W, H), (0, 0, 0))
        background(ImageDraw.Draw(bg))
        img = bg.filter(ImageFilter.GaussianBlur(2.2))
    d = ImageDraw.Draw(img)
    t = wide_text('MU/TH/UR 6000', 50, 1.45, G)
    tx = (W - t.width) // 2
    if textured:  # black plate behind the text so it stays readable
        d.rectangle([tx - 14, 118, tx + t.width + 14, 118 + t.height + 6], fill=(0, 0, 0))
    img.paste(G, (tx, 124), t)
    emblem(d, W // 2, 196, not textured)
    if status:
        f = ImageFont.truetype(FONT, 22)
        s = status
        sw = f.getlength(s + '  ')
        x = (W - sw) / 2
        if textured: d.rectangle([x - 10, 392, x + sw + 10, 426], fill=(0, 0, 0))
        d.text((x, 396), s + (' █' if cursor else ''), font=f, fill=G)
    return img

def rle565(img):
    """Android initlogo format: (count, rgb565) little-endian pairs, row-major."""
    import struct
    px = list(img.convert('RGB').getdata())
    out = bytearray(); last = None; n = 0
    for r, g, b in px:
        c = (r >> 3) << 11 | (g >> 2) << 5 | (b >> 3)
        if c == last and n < 65535: n += 1
        else:
            if last is not None: out += struct.pack('<HH', n, last)
            last, n = c, 1
    out += struct.pack('<HH', n, last)
    return bytes(out)

if __name__ == '__main__':
    out = os.path.join(base, 'out'); os.makedirs(out, exist_ok=True)
    draw(True).save(os.path.join(out, 'muthur_textured.png'))
    c = draw(False)
    c.save(os.path.join(out, 'muthur_crisp.png'))
    print('crisp rle bytes', len(rle565(c)))
