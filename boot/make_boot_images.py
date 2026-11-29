"""Builds all boot images from muthur.py:
  out/logo.bmp            bootloader logo (logo + aml_logo partitions), 800x480 24-bit
  out/bootanimation.zip   Android boot animation, frames pre-rotated for ro.sf.hwrotation=270
  out/initlogo.rle        init splash (565 RLE), replaces the Willgoo logo in the kernel ramdisk
"""
import os, zipfile
from PIL import Image
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import muthur

base = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(base, 'out')
os.makedirs(out, exist_ok=True)

logo = muthur.draw(True)
logo.save(os.path.join(out, 'logo.bmp'), 'BMP')
logo.save(os.path.join(out, 'logo_preview.png'))

with open(os.path.join(out, 'initlogo.rle'), 'wb') as f:
    f.write(muthur.rle565(muthur.draw(False)))

# boot animation: part0 types the status line once, part1 blinks the cursor until boot is done
frames = os.path.join(out, 'anim')
for p in ('part0', 'part1'):
    os.makedirs(os.path.join(frames, p), exist_ok=True)
    for n in os.listdir(os.path.join(frames, p)): os.remove(os.path.join(frames, p, n))
msg = 'INTERFACE 2037 - SYSTEM STARTET'
def save(img, part, i):
    # SurfaceFlinger shows the animation in the panel's native (portrait) orientation
    img.rotate(-90, expand=True).save(os.path.join(frames, part, '%03d.png' % i), optimize=True)
steps = list(range(0, len(msg) + 1, 3))
if steps[-1] != len(msg): steps.append(len(msg))
for i, n in enumerate(steps):
    save(muthur.draw(True, msg[:n], True), 'part0', i)
save(muthur.draw(True, msg, True), 'part1', 0)
save(muthur.draw(True, msg, False), 'part1', 1)
with open(os.path.join(frames, 'desc.txt'), 'w') as f:
    f.write('480 800 6\np 1 0 part0\np 0 4 part1\n')
zp = os.path.join(out, 'bootanimation.zip')
with zipfile.ZipFile(zp, 'w', zipfile.ZIP_STORED) as z:   # must be stored, not deflated
    z.write(os.path.join(frames, 'desc.txt'), 'desc.txt')
    for p in ('part0', 'part1'):
        for n in sorted(os.listdir(os.path.join(frames, p))):
            z.write(os.path.join(frames, p, n), p + '/' + n)
print('logo.bmp', os.path.getsize(os.path.join(out, 'logo.bmp')),
      'initlogo.rle', os.path.getsize(os.path.join(out, 'initlogo.rle')),
      'bootanimation.zip', os.path.getsize(zp))
