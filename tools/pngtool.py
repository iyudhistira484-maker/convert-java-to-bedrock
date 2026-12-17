"""
Tolerant PNG reader for "protected" Java resource packs.

ItemsAdder / some pack protectors flip the CRC32 of every chunk and the Adler-32
of the zlib stream, which makes Pillow reject perfectly valid images. The pixel
data itself is untouched, so we parse the chunks ourselves, inflate raw deflate
and un-filter the scanlines. Falls back to Pillow for ordinary PNGs.
"""
from __future__ import annotations

import struct
import zlib

from PIL import Image

_MAGIC = b"\x89PNG\r\n\x1a\n"


def _chunks(data):
    i = 8
    while i + 8 <= len(data):
        ln = struct.unpack(">I", data[i:i + 4])[0]
        typ = data[i + 4:i + 8]
        yield typ, data[i + 8:i + 8 + ln]
        i += 12 + ln
        if typ == b"IEND":
            break


def _unfilter(raw, width, height, channels, depth):
    bpp = max(1, channels * depth // 8)
    stride = (width * channels * depth + 7) // 8
    out = bytearray()
    prev = bytearray(stride)
    pos = 0
    for _y in range(height):
        if pos >= len(raw):
            break
        f = raw[pos]
        pos += 1
        line = bytearray(raw[pos:pos + stride])
        pos += stride
        if f == 1:
            for x in range(bpp, stride):
                line[x] = (line[x] + line[x - bpp]) & 0xFF
        elif f == 2:
            for x in range(stride):
                line[x] = (line[x] + prev[x]) & 0xFF
        elif f == 3:
            for x in range(stride):
                a = line[x - bpp] if x >= bpp else 0
                line[x] = (line[x] + ((a + prev[x]) >> 1)) & 0xFF
        elif f == 4:
            for x in range(stride):
                a = line[x - bpp] if x >= bpp else 0
                b = prev[x]
                c = prev[x - bpp] if x >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[x] = (line[x] + pr) & 0xFF
        out += line
        prev = line
    return bytes(out)


def _expand(pixels, width, height, channels, depth):
    """Expand sub-byte palette/greyscale and 16 bit samples to 8 bit."""
    import numpy as np
    if depth == 8:
        return pixels
    if depth == 16:
        arr = np.frombuffer(pixels, dtype=np.uint8)[0::2]
        return arr.tobytes()
    if depth < 8:
        per_byte = 8 // depth
        mask = (1 << depth) - 1
        out = bytearray()
        stride = (width * channels * depth + 7) // 8
        for y in range(height):
            row = pixels[y * stride:(y + 1) * stride]
            vals = []
            for b in row:
                for k in range(per_byte):
                    vals.append((b >> (8 - depth * (k + 1))) & mask)
            out += bytes(vals[:width * channels])
        return bytes(out)
    return pixels


def load_png(path):
    """Load a PNG (protected or not) as RGBA PIL image."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:8] != _MAGIC:
        return Image.open(path).convert("RGBA")
    try:
        im = Image.open(path)
        im.load()
        return im.convert("RGBA")
    except Exception:
        pass
    ihdr = None
    idat = bytearray()
    plte = None
    trns = None
    for typ, chunk in _chunks(data):
        if typ == b"IHDR":
            ihdr = struct.unpack(">IIBBBBB", chunk)
        elif typ == b"IDAT":
            idat += chunk
        elif typ == b"PLTE":
            plte = chunk
        elif typ == b"tRNS":
            trns = chunk
    if ihdr is None:
        raise ValueError(f"not a png: {path}")
    width, height, depth, ctype, _comp, _filt, _inter = ihdr
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}.get(ctype, 4)
    blob = bytes(idat)
    # zlib header + adler may be damaged -> inflate the raw deflate stream
    for start, end in ((2, -4), (2, None), (0, None)):
        try:
            raw = zlib.decompressobj(-15).decompress(blob[start:end if end is None else end])
            raw += zlib.decompressobj(-15).flush()
            break
        except Exception:
            raw = b""
    if not raw:
        raw = zlib.decompressobj().decompress(blob)
    pixels = _unfilter(raw, width, height, channels, depth)
    pixels = _expand(pixels, width, height, channels, depth)
    if ctype == 6:
        return Image.frombytes("RGBA", (width, height), pixels)
    if ctype == 2:
        return Image.frombytes("RGB", (width, height), pixels).convert("RGBA")
    if ctype == 0:
        return Image.frombytes("L", (width, height), pixels).convert("RGBA")
    if ctype == 4:
        return Image.frombytes("LA", (width, height), pixels).convert("RGBA")
    if ctype == 3:
        im = Image.frombytes("P", (width, height), pixels)
        if plte:
            im.putpalette(plte)
        if trns:
            im.info["transparency"] = trns
        return im.convert("RGBA")
    raise ValueError(f"unsupported png colour type {ctype}: {path}")
