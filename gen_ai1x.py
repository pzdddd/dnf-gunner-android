#!/usr/bin/env python3
"""AI 处理但保持原尺寸：AI 4x 超分 → LANCZOS 缩回原尺寸。
   优点：位图尺寸=逻辑尺寸，引擎完全不用改，零风险；效果=AI 重绘后的抗锯齿平滑。"""
import os, io, shutil
import numpy as np, cv2
from PIL import Image

SRC, DST = "extracted", "assets_ai1x"
MODEL, ALGO, S = "/tmp/ESPCN_x4.pb", "espcn", 4

_sr = cv2.dnn_superres.DnnSuperResImpl_create()
_sr.readModel(MODEL); _sr.setModel(ALGO, S)

def epx(img):
    if img.mode != "RGBA": img = img.convert("RGBA")
    w, h = img.size; px = img.load()
    out = Image.new("RGBA", (w*2, h*2)); o = out.load()
    for y in range(h):
        for x in range(w):
            P=px[x,y]; A=px[x,max(0,y-1)]; C=px[x,min(h-1,y+1)]
            B=px[min(w-1,x+1),y]; D=px[max(0,x-1),y]
            o[x*2,y*2]     = D if (D==B and B!=A and D!=C) else P
            o[x*2+1,y*2]   = B if (B==A and B!=C and A!=D) else P
            o[x*2,y*2+1]   = D if (D==A and D!=B and A!=C) else P
            o[x*2+1,y*2+1] = B if (B==C and B!=D and C!=A) else P
    return out

def process(im):
    w, h = im.size
    if w < 3 or h < 3 or w*h > 300*300:
        return im          # 太小/太大不动
    rgba = np.array(im.convert("RGBA"))
    bgr = rgba[:, :, :3][:, :, ::-1].copy()
    try:
        up = _sr.upsample(bgr)
        rgb = Image.fromarray(up[:, :, ::-1], "RGB")
    except Exception:
        return im
    # alpha 单独处理：EPX 放大 + 缩回时用 NEAREST 保留硬边，避免透明区被污染
    a0 = Image.fromarray(rgba[:, :, 3], "L").convert("RGBA")
    for _ in range(2): a0 = epx(a0)
    a_up = a0.convert("L").resize((up.shape[1], up.shape[0]), Image.NEAREST)
    a_final = a_up.resize((w, h), Image.NEAREST)      # 硬边，不产生半透明

    # RGB 用 LANCZOS 缩回（抗锯齿），但只在"原图不透明"的区域生效
    rgb_img = rgb.resize((w, h), Image.LANCZOS)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(rgb_img, (0, 0), a_final)               # 用 alpha 遮罩粘贴
    out.putalpha(a_final)
    return out

def to_png(d):
    if d[:4] == b'\x89PNG': return d
    if len(d) > 12 and d[12:16] == b'\x89PNG': return d[12:]
    return None

n_ai = n_keep = 0
for root, _, files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'): continue
        src = os.path.join(root, fn); rel = os.path.relpath(src, SRC)
        if rel.startswith('META-INF'): continue
        out = os.path.join(DST, rel); os.makedirs(os.path.dirname(out), exist_ok=True)
        low = fn.lower(); data = open(src,'rb').read()
        if low.endswith('.pngnx') or low.endswith('.png'):
            png = to_png(data)
            if not png: shutil.copy(src, out); n_keep += 1; continue
            try: im = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception: shutil.copy(src, out); n_keep += 1; continue
            res = process(im)
            buf = io.BytesIO(); res.save(buf,'PNG')
            open(out,'wb').write(buf.getvalue())
            if res is im: n_keep += 1
            else: n_ai += 1
        else:
            shutil.copy(src, out); n_keep += 1
print(f"AI 处理 {n_ai} 张，原样 {n_keep} 个")
tot = sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
