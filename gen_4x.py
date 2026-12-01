#!/usr/bin/env python3
"""生成 4x 素材：EPX(像素画) or NEAREST(UI)，并在 PNG 内嵌 tEXt 记录原始逻辑尺寸。"""
import os, shutil, struct, zlib
from PIL import Image

SRC = "extracted"
DST = "assets_4x"
S = 4
EPX_DIRS = ("res/img/gunner", "res/img/object", "res/img/npc", "res/img/effect",
            "res/img/new_in", "res/img/door", "res/img/deadmo")
EPX_PREFIX = ("res/img/G_",)

def epx(img):
    w, h = img.size
    px = img.load()
    out = Image.new("RGBA", (w*2, h*2)); o = out.load()
    for y in range(h):
        for x in range(w):
            P = px[x, y]; A = px[x, max(0, y-1)]; C = px[x, min(h-1, y+1)]
            B = px[min(w-1, x+1), y]; D = px[max(0, x-1), y]
            o[x*2,   y*2]   = D if (D == B and B != A and D != C) else P
            o[x*2+1, y*2]   = B if (B == A and B != C and A != D) else P
            o[x*2,   y*2+1] = D if (D == A and D != B and A != C) else P
            o[x*2+1, y*2+1] = B if (B == C and B != D and C != A) else P
    return out

def is_epx(rel):
    if any(rel.startswith(d + "/") for d in EPX_DIRS):
        return True
    return any(rel.startswith(p) for p in EPX_PREFIX)

def chunk(tag, body):
    return struct.pack(">I", len(body)) + tag + body + \
           struct.pack(">I", zlib.crc32(tag + body) & 0xffffffff)

def embed_scale(png_bytes, w, h):
    """在 IHDR 之后插入 tEXt: dnfscale=WxH"""
    i = png_bytes.find(b'IHDR')
    end = i - 4 + 8 + struct.unpack_from(">I", png_bytes, i-4)[0] + 4
    body = b"dnfscale\x00" + f"{w}x{h}".encode()
    return png_bytes[:end] + chunk(b'tEXt', body) + png_bytes[end:]

def to_png(data):
    if data[:4] == b'\x89PNG':
        return data
    if len(data) > 12 and data[12:16] == b'\x89PNG':
        return data[12:]
    return None

stat = {"epx": 0, "near": 0, "copy": 0, "skip": 0}
for root, _, files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'):
            continue
        src = os.path.join(root, fn)
        rel = os.path.relpath(src, SRC)
        if rel.startswith('META-INF'):
            continue
        out_path = os.path.join(DST, rel)
        os.makedirs(os.path.dirname(out_path), exist_ok=True)
        low = fn.lower()
        data = open(src, 'rb').read()

        if low.endswith('.pngnx') or low.endswith('.png'):
            png = to_png(data)
            if png is None:
                shutil.copy(src, out_path); stat["copy"] += 1; continue
            try:
                im = Image.open(__import__('io').BytesIO(png)).convert("RGBA")
            except Exception:
                shutil.copy(src, out_path); stat["copy"] += 1; continue
            w, h = im.size
            if w <= 1 and h <= 1:
                big = im.resize((max(1, w*S), max(1, h*S)), Image.NEAREST)
                stat["near"] += 1
            elif is_epx(rel):
                big = epx(epx(im)); stat["epx"] += 1
            else:
                big = im.resize((w*S, h*S), Image.NEAREST); stat["near"] += 1
            buf = __import__('io').BytesIO()
            big.save(buf, 'PNG')
            out_bytes = buf.getvalue()
            if big.size == (w*S, h*S) and (w, h) != big.size:
                out_bytes = embed_scale(out_bytes, w, h)
            open(out_path, 'wb').write(out_bytes)
        else:
            shutil.copy(src, out_path); stat["copy"] += 1

print("EPX 4x:", stat["epx"], " 最近邻 4x:", stat["near"], " 原样拷贝:", stat["copy"])
tot = sum(os.path.getsize(os.path.join(r, f)) for r, _, fs in os.walk(DST) for f in fs)
print("输出体积: %.1f MB" % (tot/1048576))
