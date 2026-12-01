#!/usr/bin/env python3
"""校验放大后的每张图是否精确等于原始的 N 倍，并检查透明通道。"""
import os, struct, sys

ORIG = sys.argv[1] if len(sys.argv) > 1 else "./assets_export"
NEW  = sys.argv[2] if len(sys.argv) > 2 else "./assets_4x"
N    = int(sys.argv[3]) if len(sys.argv) > 3 else 4

def dim(p):
    d = open(p, 'rb').read()
    i = d.find(b'IHDR')
    if i < 0: return None
    w, h, bd, ct = struct.unpack_from(">IIBB", d, i + 4)
    return w, h, ct

bad, miss, ok = [], [], 0
for root, _, files in os.walk(ORIG):
    for fn in files:
        if not fn.lower().endswith('.png'): continue
        a = os.path.join(root, fn)
        rel = os.path.relpath(a, ORIG)
        b = os.path.join(NEW, rel)
        if not os.path.exists(b):
            miss.append(rel); continue
        da, db = dim(a), dim(b)
        if not da or not db:
            bad.append((rel, "无法解析")); continue
        if da[0] == 1 and da[1] == 1:
            ok += 1; continue
        if db[0] != da[0] * N or db[1] != da[1] * N:
            bad.append((rel, f"{da[0]}x{da[1]} → {db[0]}x{db[1]}（应为 {da[0]*N}x{da[1]*N}）"))
        elif db[2] not in (6, 4):
            bad.append((rel, f"色彩类型 {db[2]}（应为 6=RGBA）"))
        else:
            ok += 1

print(f"通过 {ok} 张，尺寸/色型异常 {len(bad)} 张，缺失 {len(miss)} 张")
for r, why in bad[:20]: print("  异常:", r, why)
for r in miss[:20]: print("  缺失:", r)
