"""Replaces /initlogo.rle.bak (Willgoo splash) inside the kernel's built-in initramfs.
Input: original boot partition dump (u-boot uImage, LZMA). Output: out/boot_new.uimg.
The new RLE is padded with zero-length runs to the original size, so the cpio
archive and the kernel layout stay byte-identical except for the image data."""
import lzma, struct, sys, zlib, os

src, rle_path, dst = sys.argv[1], sys.argv[2], sys.argv[3]
d = open(src, 'rb').read()
hdr = bytearray(d[:64])
magic, hcrc, ts, size, load, ep, dcrc = struct.unpack('>7I', hdr[:28])
assert magic == 0x27051956, 'no uImage'
os_, arch, typ, comp = hdr[28:32]
assert comp == 3, 'not LZMA'
data = d[64:64 + size]
assert zlib.crc32(data) & 0xffffffff == dcrc, 'data crc mismatch in source'
props = data[:13]
lc_lp_pb, dict_size = data[0], struct.unpack('<I', data[1:5])[0]
usize = struct.unpack('<q', data[5:13])[0]
kernel = bytearray(lzma.LZMADecompressor(format=lzma.FORMAT_ALONE).decompress(data))
print('kernel', len(kernel), 'dict', dict_size, 'usize field', usize, 'props', lc_lp_pb)

name = b'initlogo.rle.bak\0'
i = kernel.find(name)
assert i > 110 and kernel[i - 110:i - 104] == b'070701', 'cpio entry not found'
h = kernel[i - 110:i]
filesize = int(h[54:62], 16); namesize = int(h[94:102], 16)
assert namesize == len(name)
start = (i - 110 + 110 + namesize + 3) & ~3          # data is 4-byte aligned in newc
print('entry at', i - 110, 'filesize', filesize, 'data at', start)
assert kernel.find(name, i + 1) < 0, 'name found twice'

new = open(rle_path, 'rb').read()
assert len(new) % 4 == 0 and len(new) <= filesize, 'new RLE too big: %d > %d' % (len(new), filesize)
new += b'\0' * (filesize - len(new))                  # (count=0, colour=0) runs draw nothing
old = bytes(kernel[start:start + filesize])
kernel[start:start + filesize] = new

lc = lc_lp_pb % 9; rest = lc_lp_pb // 9; lp = rest % 5; pb = rest // 5
filt = [{'id': lzma.FILTER_LZMA1, 'dict_size': dict_size, 'lc': lc, 'lp': lp, 'pb': pb}]
comp_data = bytearray(lzma.compress(bytes(kernel), format=lzma.FORMAT_ALONE, filters=filt))
if usize != -1:   # keep the original "uncompressed size" field style
    comp_data[5:13] = struct.pack('<q', len(kernel))
comp_data = bytes(comp_data)
assert lzma.LZMADecompressor(format=lzma.FORMAT_ALONE).decompress(comp_data) == bytes(kernel)

struct.pack_into('>I', hdr, 12, len(comp_data))
struct.pack_into('>I', hdr, 24, zlib.crc32(comp_data) & 0xffffffff)
struct.pack_into('>I', hdr, 4, 0)
struct.pack_into('>I', hdr, 4, zlib.crc32(bytes(hdr)) & 0xffffffff)
open(dst, 'wb').write(bytes(hdr) + comp_data)
open(dst + '.old_initlogo.rle', 'wb').write(old)
print('written', dst, 64 + len(comp_data), 'bytes (old image', 64 + size, ')')
