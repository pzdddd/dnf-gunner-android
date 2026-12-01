#!/usr/bin/env python3
"""导入混合规格资源包：每张图独立记录倍率（1x 或 4x），引擎按图缩放。"""
import os, io, shutil, struct, zlib, glob
import numpy as np
from PIL import Image

PKG, DST, SRC = "/tmp/pkg_newhero", "assets_newhero", "extracted"

def build_index(root):
    idx = {}
    for r,_,fs in os.walk(root):
        for f in fs:
            if f.endswith(('.png','.pngnx')):
                idx.setdefault(f, []).append(os.path.join(r,f))
    return idx
IDX = build_index(PKG)

def find_pkg(name):
    base = os.path.basename(name)
    for ext in ('.pngnx','.png'):
        if base.endswith(ext): base = base[:-len(ext)]; break
    for p in IDX.get(base+'.png', []):
        try:
            d = open(p,'rb').read(); i = d.find(b'IHDR')
            w,h = struct.unpack_from(">II", d, i+4)
            if w > 4 and h > 4: return p, w, h
        except: pass
    return None, 0, 0

def chunk(tag, body):
    return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body)&0xffffffff)

def to_indexed(im):
    alpha = np.array(im.getchannel("A")); rgb = im.convert("RGB")
    q = rgb.quantize(colors=255, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    q_np = np.array(q); pal = list(q.getpalette()[:768])
    while len(pal) < 768: pal.append(0)
    ti = 255; q_np[alpha == 0] = ti; pal[ti*3:ti*3+3] = [0,0,0]
    trns = bytearray([255]*(ti+1)); trns[ti] = 0
    qi = Image.fromarray(q_np.astype(np.uint8),"P"); qi.putpalette(pal)
    buf = io.BytesIO(); qi.save(buf,"PNG",transparency=bytes(trns))
    return buf.getvalue()

def embed(png, lw, lh, sc):
    """嵌入逻辑尺寸 + 倍率"""
    i = png.find(b'IHDR')
    end = i-4+8+struct.unpack_from(">I",png,i-4)[0]+4
    body = b"dnfscale\x00" + f"{lw}x{lh}x{sc}".encode()
    return png[:end]+chunk(b'tEXt', body)+png[end:]

n1 = n4 = n_orig = 0
for root,_,files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'): continue
        src=os.path.join(root,fn); rel=os.path.relpath(src,SRC)
        if rel.startswith('META-INF'): continue
        out=os.path.join(DST,rel); os.makedirs(os.path.dirname(out),exist_ok=True)
        low=fn.lower(); data=open(src,'rb').read()
        if low.endswith('.pngnx') or low.endswith('.png'):
            hdr = data[:12] if data[12:16]==b'\x89PNG' else b''
            png = data[12:] if hdr else data
            try: im0 = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception: shutil.copy(src,out); n_orig+=1; continue
            lw, lh = im0.size
            pk, pw, ph = find_pkg(fn)
            if pk is None:
                shutil.copy(src,out); n_orig+=1; continue
            try: im4 = Image.open(pk).convert("RGBA")
            except Exception: shutil.copy(src,out); n_orig+=1; continue
            # 计算实际倍率
            sc = round(pw / lw)
            if sc not in (1,2,3,4,8):
                sc = max(1, min(8, round(pw/lw)))
            if im4.size != (lw*sc, lh*sc):
                im4 = im4.resize((lw*sc, lh*sc), Image.LANCZOS)
            idx = embed(to_indexed(im4), lw, lh, sc)
            if hdr:
                nh = bytearray(hdr); struct.pack_into(">I", nh, 0, 12+len(idx))
                payload = bytes(nh)+idx
            else: payload = idx
            open(out,'wb').write(payload)
            if sc == 1: n1 += 1
            elif sc >= 2: n4 += 1
        else:
            shutil.copy(src,out); n_orig+=1

print(f"1x 素材: {n1}   4x 素材: {n4}   原样: {n_orig}")
tot=sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
