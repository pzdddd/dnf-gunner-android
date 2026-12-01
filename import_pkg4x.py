#!/usr/bin/env python3
"""导入用户制作的 4x 资源包：转回 pngnx 格式（12字节头 + 索引色 PNG + tEXt 逻辑尺寸）"""
import os, io, shutil, struct, zlib, glob
import numpy as np
from PIL import Image

PKG = "/tmp/pkg_lossless"
DST = "assets_lossless"
SRC = "extracted"

# 建立 原文件 -> 4x文件 的映射（按文件名+相对路径匹配）
_INDEX = None

def build_index():
    """按文件名建立索引，避免 glob 把 [] 当通配符"""
    global _INDEX
    if _INDEX is not None: return _INDEX
    _INDEX = {}
    for p in glob.glob(f"{PKG}/**/*.png", recursive=True):
        _INDEX.setdefault(os.path.basename(p), []).append(p)
    return _INDEX

def find_4x(name):
    base = os.path.basename(name)
    for ext in ('.pngnx', '.png'):
        if base.endswith(ext):
            base = base[:-len(ext)]
            break
    key = base + '.png'
    cands = build_index().get(key, [])
    best = None
    for h in cands:
        try:
            d = open(h,'rb').read(); i = d.find(b'IHDR')
            w,hh = struct.unpack_from(">II", d, i+4)
            if w > 4 and hh > 4:
                best = h; break
        except: pass
    return best

def chunk(tag, body):
    return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body)&0xffffffff)

def to_indexed(im):
    alpha = np.array(im.getchannel("A"))
    rgb = im.convert("RGB")
    q = rgb.quantize(colors=255, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    q_np = np.array(q); pal = list(q.getpalette()[:768])
    while len(pal) < 768: pal.append(0)
    ti = 255
    q_np[alpha == 0] = ti
    pal[ti*3:ti*3+3] = [0,0,0]
    trns = bytearray([255]*(ti+1)); trns[ti] = 0
    qi = Image.fromarray(q_np.astype(np.uint8),"P"); qi.putpalette(pal)
    buf = io.BytesIO(); qi.save(buf,"PNG",transparency=bytes(trns))
    return buf.getvalue()

def embed(png, lw, lh):
    i = png.find(b'IHDR')
    end = i-4+8+struct.unpack_from(">I",png,i-4)[0]+4
    return png[:end]+chunk(b'tEXt', b"dnfscale\x00"+f"{lw}x{lh}".encode())+png[end:]

n_use = n_orig = 0
missing = []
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
            try:
                im0 = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception:
                shutil.copy(src,out); n_orig+=1; continue
            lw, lh = im0.size
            f4 = find_4x(fn)
            if f4 is None:
                shutil.copy(src,out); n_orig+=1; missing.append(fn); continue
            try:
                im4 = Image.open(f4).convert("RGBA")
            except Exception:
                shutil.copy(src,out); n_orig+=1; continue
            # 尺寸校验：必须是 4x
            if im4.width != lw*4 or im4.height != lh*4:
                im4 = im4.resize((lw*4, lh*4), Image.LANCZOS)
            idx = embed(to_indexed(im4), lw, lh)
            if hdr:
                nh = bytearray(hdr); struct.pack_into(">I", nh, 0, 12+len(idx))
                payload = bytes(nh)+idx
            else:
                payload = idx
            open(out,'wb').write(payload); n_use+=1
        else:
            shutil.copy(src,out); n_orig+=1

print(f"使用 4x 资源: {n_use}   沿用原版: {n_orig}")
if missing: print(f"未匹配: {len(missing)} 个，如 {missing[:5]}")
tot=sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
