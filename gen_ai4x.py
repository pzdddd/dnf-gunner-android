#!/usr/bin/env python3
"""AI 超分 4x 素材生成：ESPCN 模型，RGB 走 AI，alpha 走 EPX，PNG 内嵌 dnfscale 逻辑尺寸。"""
import os, io, shutil, struct, zlib
import numpy as np, cv2
from PIL import Image

SRC, DST, S = "extracted", "assets_ai4x", 4
MODEL, ALGO = "/tmp/ESPCN_x4.pb", "espcn"

_sr = cv2.dnn_superres.DnnSuperResImpl_create()
_sr.readModel(MODEL); _sr.setModel(ALGO, S)

def epx(img):
    if img.mode != "RGBA": img = img.convert("RGBA")
    w, h = img.size; px = img.load()
    out = Image.new("RGBA", (w*2, h*2)); o = out.load()
    for y in range(h):
        for x in range(w):
            P = px[x,y]; A = px[x,max(0,y-1)]; C = px[x,min(h-1,y+1)]
            B = px[min(w-1,x+1),y]; D = px[max(0,x-1),y]
            o[x*2,y*2]     = D if (D==B and B!=A and D!=C) else P
            o[x*2+1,y*2]   = B if (B==A and B!=C and A!=D) else P
            o[x*2,y*2+1]   = D if (D==A and D!=B and A!=C) else P
            o[x*2+1,y*2+1] = B if (B==C and B!=D and C!=A) else P
    return out

def upscale(im):
    rgba = np.array(im.convert("RGBA"))
    h, w = rgba.shape[:2]
    if w < 3 or h < 3 or w*h > 300*300:
        return im.resize((w*S, h*S), Image.NEAREST)
    bgr = rgba[:, :, :3][:, :, ::-1].copy()
    try:
        out = _sr.upsample(bgr)
        rgb = out[:, :, ::-1]
    except Exception:
        return im.resize((w*S, h*S), Image.LANCZOS)
    a = Image.fromarray(rgba[:, :, 3], "L").convert("RGBA")
    for _ in range(2): a = epx(a)
    a_up = np.array(a.convert("L").resize((out.shape[1], out.shape[0]), Image.NEAREST))
    return Image.fromarray(np.dstack([rgb, a_up]), "RGBA")

def chunk(tag, body):
    return struct.pack(">I", len(body)) + tag + body + struct.pack(">I", zlib.crc32(tag+body) & 0xffffffff)

def embed(png, w, h):
    i = png.find(b'IHDR')
    end = i - 4 + 8 + struct.unpack_from(">I", png, i-4)[0] + 4
    return png[:end] + chunk(b'tEXt', b"dnfscale\x00" + f"{w}x{h}".encode()) + png[end:]

def to_png(d):
    if d[:4] == b'\x89PNG': return d
    if len(d) > 12 and d[12:16] == b'\x89PNG': return d[12:]
    return None

stat = {"ai": 0, "near": 0, "copy": 0}
for root, _, files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'): continue
        src = os.path.join(root, fn)
        rel = os.path.relpath(src, SRC)
        if rel.startswith('META-INF'): continue
        out = os.path.join(DST, rel)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        low = fn.lower(); data = open(src, 'rb').read()
        if low.endswith('.pngnx') or low.endswith('.png'):
            png = to_png(data)
            if not png: shutil.copy(src, out); stat["copy"] += 1; continue
            try:
                im = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception:
                shutil.copy(src, out); stat["copy"] += 1; continue
            w, h = im.size
            big = upscale(im)
            buf = io.BytesIO(); big.save(buf, 'PNG'); b = buf.getvalue()
            if big.size == (w*S, h*S) and (w, h) != big.size:
                b = embed(b, w, h)
            open(out, 'wb').write(b)
            stat["ai" if (w >= 3 and h >= 3 and w*h <= 300*300) else "near"] += 1
        else:
            shutil.copy(src, out); stat["copy"] += 1

print(f"AI 4x: {stat['ai']}  最近邻: {stat['near']}  原样: {stat['copy']}")
tot = sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
