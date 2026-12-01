#!/usr/bin/env python3
"""智能导入：角色帧用新素材，场景物件用原版（避免背景被画成主角）"""
import os, io, shutil, struct, zlib
import numpy as np
from PIL import Image

PKG, DST, SRC = "/tmp/pkg_final", "assets_final", "extracted"

def build_index(root):
    idx = {}
    for r,_,fs in os.walk(root):
        for f in fs:
            if f.endswith(('.png','.pngnx')):
                idx.setdefault(f, []).append(os.path.join(r,f))
    return idx
IDX = build_index(PKG)

def load(p):
    d = open(p,'rb').read()
    if d[:4] != b'\x89PNG': d = d[12:]
    return Image.open(io.BytesIO(d)).convert("RGBA")

def is_scene(pngnx_path):
    """仅 object_gunner 目录内的填充图才算场景物件（title/intro 等整图不在此列）"""
    p = pngnx_path.replace('\\','/')
    if 'object_gunner' not in p:
        return False
    try:
        im = load(pngnx_path)
    except Exception:
        return False
    if im.width * im.height <= 100: return False
    a = np.array(im)
    opaque = (a[:,:,3] > 128)
    ratio = opaque.sum() / (im.width * im.height)
    return ratio >= 0.9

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
    i = png.find(b'IHDR')
    end = i-4+8+struct.unpack_from(">I",png,i-4)[0]+4
    body = b"dnfscale\x00" + f"{lw}x{lh}x{sc}".encode()
    return png[:end]+chunk(b'tEXt', body)+png[end:]

n_new = n_scene = n_orig = 0
scene_files = []
for root,_,files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'): continue
        src=os.path.join(root,fn); rel=os.path.relpath(src,SRC)
        if rel.startswith('META-INF'): continue
        out=os.path.join(DST,rel); os.makedirs(os.path.dirname(out),exist_ok=True)
        low=fn.lower(); data=open(src,'rb').read()

        if low.endswith('.pngnx') or low.endswith('.png'):
            # 场景物件 → 用原版
            if is_scene(src):
                shutil.copy(src, out)
                n_scene += 1
                scene_files.append(fn)
                continue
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
            sc = round(pw / lw)
            if sc not in (1,2,3,4,8): sc = max(1, min(8, round(pw/lw)))
            if im4.size != (lw*sc, lh*sc):
                im4 = im4.resize((lw*sc, lh*sc), Image.LANCZOS)
            idx = embed(to_indexed(im4), lw, lh, sc)
            if hdr:
                nh = bytearray(hdr); struct.pack_into(">I", nh, 0, 12+len(idx))
                payload = bytes(nh)+idx
            else: payload = idx
            open(out,'wb').write(payload)
            n_new += 1
        else:
            shutil.copy(src,out); n_orig+=1

print(f"新素材: {n_new}   场景物件(用原版): {n_scene}   其他原样: {n_orig}")
print(f"还原的场景物件: {scene_files[:10]}...")
tot=sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
