#!/usr/bin/env python3
"""混合策略：按资源类别选择算法
   - 有机形状（人物/怪物/NPC/树/特效）→ AI 4x 超分
   - 文字/数字/UI/图标（细笔画）      → 最近邻 4x（零失真，保持像素硬边）
"""
import os, io, shutil, struct, zlib
import numpy as np, cv2
from PIL import Image

SRC, DST, S = "extracted", "assets_hybrid", 4
MODEL, ALGO = "/tmp/ESPCN_x4.pb", "espcn"
_sr = cv2.dnn_superres.DnnSuperResImpl_create()
_sr.readModel(MODEL); _sr.setModel(ALGO, S)

# 需要"保持像素硬边"的类别：文字、数字、UI、图标、小图形
NEAREST_DIRS = (
    "res/png/", "res/img/ui/", "res/img/ui_1/", "res/img/ui_2/",
    "res/img/ui_3/", "res/img/ui_5/", "res/img/effect/",
)
# 文件名含这些关键词的也走最近邻
NEAREST_KEYS = ("num_", "mgnum", "img_item", "img_equip", "img_skill",
                "menubg", "font", "char", "text")

def use_nearest(rel):
    r = rel.replace('\\','/').lower()
    if any(r.startswith(d) for d in NEAREST_DIRS): return True
    fn = r.split('/')[-1]
    return any(k in fn for k in NEAREST_KEYS)

def epx(img):
    if img.mode != "RGBA": img = img.convert("RGBA")
    w,h = img.size; px = img.load()
    out = Image.new("RGBA", (w*2,h*2)); o = out.load()
    for y in range(h):
        for x in range(w):
            P=px[x,y]; A=px[x,max(0,y-1)]; C=px[x,min(h-1,y+1)]
            B=px[min(w-1,x+1),y]; D=px[max(0,x-1),y]
            o[x*2,y*2]     = D if (D==B and B!=A and D!=C) else P
            o[x*2+1,y*2]   = B if (B==A and B!=C and A!=D) else P
            o[x*2,y*2+1]   = D if (D==A and D!=B and A!=C) else P
            o[x*2+1,y*2+1] = B if (B==C and B!=D and C!=A) else P
    return out

def ai4x(im):
    w,h = im.size
    if w<3 or h<3 or w*h>300*300: return None
    rgba = np.array(im.convert("RGBA"))
    bgr = rgba[:,:,:3][:,:,::-1].copy()
    try:
        up = _sr.upsample(bgr)
        rgb = Image.fromarray(up[:,:,::-1], "RGB")
    except Exception:
        return None
    a0 = Image.fromarray(rgba[:,:,3],"L").convert("RGBA")
    for _ in range(2): a0 = epx(a0)
    a_up = a0.convert("L").resize((up.shape[1],up.shape[0]), Image.NEAREST)
    out = Image.new("RGBA",(up.shape[1],up.shape[0]),(0,0,0,0))
    out.paste(rgb,(0,0),a_up); out.putalpha(a_up)
    return out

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

def chunk(tag, body):
    return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body)&0xffffffff)

def embed(png, lw, lh):
    i = png.find(b'IHDR')
    end = i-4+8+struct.unpack_from(">I",png,i-4)[0]+4
    return png[:end]+chunk(b'tEXt', b"dnfscale\x00"+f"{lw}x{lh}".encode())+png[end:]

n_ai = n_near = n_copy = 0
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
            try: im = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception: shutil.copy(src,out); n_copy+=1; continue
            lw,lh = im.size
            big = None
            if use_nearest(rel):
                big = im.resize((lw*S, lh*S), Image.NEAREST)   # 零失真
                n_near += 1
            else:
                big = ai4x(im)
                if big is not None: n_ai += 1
            if big is None:
                shutil.copy(src,out); n_copy+=1; continue
            idx = embed(to_indexed(big), lw, lh)
            if hdr:
                nh = bytearray(hdr); struct.pack_into(">I", nh, 0, 12+len(idx))
                payload = bytes(nh)+idx
            else:
                payload = idx
            open(out,'wb').write(payload)
        else:
            shutil.copy(src,out); n_copy+=1

print(f"AI 超分: {n_ai}   最近邻(文字/UI): {n_near}   原样: {n_copy}")
tot=sum(os.path.getsize(os.path.join(r,f)) for r,_,fs in os.walk(DST) for f in fs)
print(f"输出 {tot/1048576:.1f} MB")
