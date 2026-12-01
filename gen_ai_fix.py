#!/usr/bin/env python3
"""AI 超分后完全还原原文件格式：
   - 保留 pngnx 的 12 字节头（更新总大小字段）
   - PNG 转回索引色(color-type 3) + PLTE + tRNS，与原版结构一致
"""
import os, io, shutil, struct
import numpy as np, cv2
from PIL import Image

SRC, DST = "extracted", "assets_aifix"
MODEL, ALGO, S = "/tmp/ESPCN_x4.pb", "espcn", 4

_sr = cv2.dnn_superres.DnnSuperResImpl_create()
_sr.readModel(MODEL); _sr.setModel(ALGO, S)


def epx(img):
    if img.mode != "RGBA":
        img = img.convert("RGBA")
    w, h = img.size
    px = img.load()
    out = Image.new("RGBA", (w * 2, h * 2))
    o = out.load()
    for y in range(h):
        for x in range(w):
            P = px[x, y]
            A = px[x, max(0, y - 1)]
            C = px[x, min(h - 1, y + 1)]
            B = px[min(w - 1, x + 1), y]
            D = px[max(0, x - 1), y]
            o[x*2,     y*2]     = D if (D == B and B != A and D != C) else P
            o[x*2 + 1, y*2]     = B if (B == A and B != C and A != D) else P
            o[x*2,     y*2 + 1] = D if (D == A and D != B and A != C) else P
            o[x*2 + 1, y*2 + 1] = B if (B == C and B != D and C != A) else P
    return out


def ai_process(im):
    w, h = im.size
    if w < 3 or h < 3 or w * h > 300 * 300:
        return im
    rgba = np.array(im.convert("RGBA"))
    bgr = rgba[:, :, :3][:, :, ::-1].copy()
    try:
        up = _sr.upsample(bgr)
        rgb = Image.fromarray(up[:, :, ::-1], "RGB")
    except Exception:
        return im
    a0 = Image.fromarray(rgba[:, :, 3], "L").convert("RGBA")
    for _ in range(2):
        a0 = epx(a0)
    a_up = a0.convert("L").resize((up.shape[1], up.shape[0]), Image.NEAREST)
    a_fin = a_up.resize((w, h), Image.NEAREST)
    rgb_fin = rgb.resize((w, h), Image.LANCZOS)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(rgb_fin, (0, 0), a_fin)
    out.putalpha(a_fin)
    return out


def to_indexed(im):
    """RGBA -> 索引色 PNG（带 tRNS 透明），结构接近原版"""
    alpha = np.array(im.getchannel("A"))
    rgb = im.convert("RGB")
    q = rgb.quantize(colors=255, method=Image.Quantize.MEDIANCUT,
                     dither=Image.Dither.NONE)
    q_np = np.array(q)
    pal_list = list(q.getpalette()[:768])
    while len(pal_list) < 768:
        pal_list.append(0)
    # 用最后一个索引 255 作为全透明色
    trans_idx = 255
    q_np[alpha == 0] = trans_idx
    pal_list[trans_idx*3:trans_idx*3+3] = [0, 0, 0]
    trns = bytearray([255] * (trans_idx + 1))
    trns[trans_idx] = 0
    qi = Image.fromarray(q_np.astype(np.uint8), "P")
    qi.putpalette(pal_list)
    buf = io.BytesIO()
    qi.save(buf, "PNG", transparency=bytes(trns))
    return buf.getvalue()


n_ai = n_copy = 0
for root, _, files in os.walk(SRC):
    for fn in files:
        if fn.startswith('.') or fn.endswith('.class'):
            continue
        src = os.path.join(root, fn)
        rel = os.path.relpath(src, SRC)
        if rel.startswith('META-INF'):
            continue
        out = os.path.join(DST, rel)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        low = fn.lower()
        data = open(src, 'rb').read()

        if low.endswith('.pngnx'):
            hdr = data[:12] if data[12:16] == b'\x89PNG' else b''
            png = data[12:] if hdr else data
            try:
                im = Image.open(io.BytesIO(png)).convert("RGBA")
            except Exception:
                shutil.copy(src, out); n_copy += 1; continue
            res = ai_process(im)
            if res is im:
                shutil.copy(src, out); n_copy += 1; continue
            try:
                idx_png = to_indexed(res)
            except Exception:
                shutil.copy(src, out); n_copy += 1; continue
            if hdr:
                newhdr = bytearray(hdr)
                struct.pack_into(">I", newhdr, 0, 12 + len(idx_png))
                payload = bytes(newhdr) + idx_png
            else:
                payload = idx_png
            open(out, 'wb').write(payload)
            n_ai += 1
        elif low.endswith('.png'):
            try:
                im = Image.open(io.BytesIO(data)).convert("RGBA")
                res = ai_process(im)
                if res is im:
                    shutil.copy(src, out); n_copy += 1
                else:
                    buf = io.BytesIO(); res.save(buf, "PNG")
                    open(out, 'wb').write(buf.getvalue()); n_ai += 1
            except Exception:
                shutil.copy(src, out); n_copy += 1
        else:
            shutil.copy(src, out); n_copy += 1

print(f"AI 处理 {n_ai}，原样 {n_copy}")
