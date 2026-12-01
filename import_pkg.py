#!/usr/bin/env python3
"""导入资源包（title 按满画布 2712x1220 处理，逻辑 678x305）
用法: python3 import_pkg.py <解包后的资源包目录> <输出目录>
"""
import os, io, sys, shutil, struct, zlib
import numpy as np
from PIL import Image

SRC = sys.argv[1] if len(sys.argv) > 1 else "/tmp/pkg_f4"
DST = sys.argv[2] if len(sys.argv) > 2 else "assets_fs4"
ORIG = "extracted"
VW, VH = 678, 305


def chunk(tag, body):
    return struct.pack(">I", len(body)) + tag + body + \
           struct.pack(">I", zlib.crc32(tag + body) & 0xffffffff)


def to_indexed(im):
    alpha = np.array(im.getchannel("A"))
    rgb = im.convert("RGB")
    q = rgb.quantize(colors=255, method=Image.Quantize.MEDIANCUT,
                     dither=Image.Dither.NONE)
    q_np = np.array(q)
    pal = list(q.getpalette()[:768])
    while len(pal) < 768:
        pal.append(0)
    ti = 255
    q_np[alpha == 0] = ti
    pal[ti*3:ti*3+3] = [0, 0, 0]
    trns = bytearray([255] * (ti + 1))
    trns[ti] = 0
    qi = Image.fromarray(q_np.astype(np.uint8), "P")
    qi.putpalette(pal)
    buf = io.BytesIO()
    qi.save(buf, "PNG", transparency=bytes(trns))
    return buf.getvalue()


def embed(png, lw, lh, sc):
    i = png.find(b'IHDR')
    end = i - 4 + 8 + struct.unpack_from(">I", png, i-4)[0] + 4
    return png[:end] + chunk(b'tEXt', b"dnfscale\x00" + f"{lw}x{lh}x{sc}".encode()) + png[end:]


PKG = {}
for r, _, fs in os.walk(SRC):
    for f in fs:
        if f.endswith('.png'):
            PKG.setdefault(f, []).append(os.path.join(r, f))


def find_pkg(name):
    base = name.replace('.pngnx', '').replace('.png', '') + '.png'
    for p in PKG.get(base, []):
        d = open(p, 'rb').read()
        i = d.find(b'IHDR')
        w, h = struct.unpack_from(">II", d, i+4)
        if w > 4 and h > 4:
            return p, w, h
    return None, 0, 0


n_new = n_scene = n_orig = n_title = 0
for root, _, files in os.walk(ORIG):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'):
            continue
        src = os.path.join(root, fn)
        rel = os.path.relpath(src, ORIG)
        if rel.startswith('META-INF'):
            continue
        out = os.path.join(DST, rel)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        low = fn.lower()
        data = open(src, 'rb').read()

        if fn == 'title.png':
            tp, tw, th = find_pkg('title.png')
            if tp:
                im = Image.open(tp).convert("RGBA")
                if im.size != (VW*4, VH*4):
                    im = im.resize((VW*4, VH*4), Image.LANCZOS)
                open(out, 'wb').write(embed(to_indexed(im), VW, VH, 4))
                n_title += 1
                continue

        if low.endswith('.pngnx') or low.endswith('.png'):
            p2 = src.replace('\\', '/')
            # 修复：允许导入 4x 场景背景与地板贴图（含玩法D血月深渊新场景）
            hdr = data[:12] if data[12:16] == b'\x89PNG' else b''
            png = data[12:] if hdr else data
            try:
                im0 = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception:
                shutil.copy(src, out); n_orig += 1; continue
            lw, lh = im0.size
            pk, pw, ph = find_pkg(fn)
            if pk is None:
                shutil.copy(src, out); n_orig += 1; continue
            try:
                im4 = Image.open(pk).convert("RGBA")
            except Exception:
                shutil.copy(src, out); n_orig += 1; continue
            sc = round(pw / lw) if lw else 1
            if sc not in (1, 2, 3, 4, 8):
                sc = max(1, min(8, round(pw / lw)))
            if im4.size != (lw*sc, lh*sc):
                im4 = im4.resize((lw*sc, lh*sc), Image.LANCZOS)
            idx = embed(to_indexed(im4), lw, lh, sc)
            if hdr:
                nh = bytearray(hdr)
                struct.pack_into(">I", nh, 0, 12 + len(idx))
                payload = bytes(nh) + idx
            else:
                payload = idx
            open(out, 'wb').write(payload)
            n_new += 1
        else:
            shutil.copy(src, out)
            n_orig += 1

print(f"新素材 {n_new}  title {n_title}  场景原版 {n_scene}  其他 {n_orig}")
tot = sum(os.path.getsize(os.path.join(r, f))
          for r, _, fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
