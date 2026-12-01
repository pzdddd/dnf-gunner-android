#!/usr/bin/env python3
"""游戏 class 补丁：所有 getClass() invokevirtual → invokestatic ResUtil.tweak，
让 getResourceAsStream 全部经过 GameLoader（修复 "".getClass() 指到 bootstrap 的死穴）。"""
import struct, os, shutil

SRC = "/root/workspace/dnf_port/extracted"
DST = "/root/workspace/dnf_port/patched"

def parse_cp(b, p):
    count, p = struct.unpack_from(">H", b, p)[0], p + 2
    entries = []   # (tag, raw)  raw = tag 之后的原始字节
    i = 1
    while i < count:
        tag = b[p]; p += 1
        if tag == 1:
            n = struct.unpack_from(">H", b, p)[0]; p += 2
            raw = b[p-3:p+n]; p += n  # p 此时指向数据区，tag 在 p-3
        elif tag in (3, 4):
            raw = b[p-1:p+4]; p += 4
        elif tag in (5, 6):
            raw = b[p-1:p+8]; p += 8
            entries.append((tag, raw))
            entries.append((tag, None))  # 第二槽位占位，保持列表下标==槽位号
            i += 2; continue
        elif tag in (7, 8, 16):
            raw = b[p-1:p+2]; p += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            raw = b[p-1:p+4]; p += 4
        elif tag == 15:
            raw = b[p-1:p+3]; p += 3
        else:
            raise Exception(f"tag {tag} @ {p}")
        entries.append((tag, raw)); i += 1
    return entries, p

def cp_string(entry):
    tag, raw = entry
    return raw[3:].decode('utf-8', errors='replace') if tag == 1 else None

def cp_ref(entry):
    return struct.unpack(">HH", entry[1][1:5])

def patch_class(path):
    b = open(path, 'rb').read()
    p = 8  # skip magic+ver
    entries, p = parse_cp(b, p)
    count = len(entries) + 1
    rest = b[p:]  # access_flags 之后全部

    # 解析 CP 引用关系：Methodref -> (class_idx, nt_idx); Class -> utf8_idx
    def utf8_of_class(ci):
        tag, raw = entries[ci - 1]
        if tag != 7: return None
        ui = struct.unpack(">H", raw[1:3])[0]
        return cp_string(entries[ui - 1])

    targets = []
    for idx, (tag, raw) in enumerate(entries, 1):
        if tag == 10:  # Methodref
            ci, nt = cp_ref((tag, raw))
            cname = utf8_of_class(ci)
            ntag, nraw = entries[nt - 1]
            if ntag != 12:
                raise Exception(f"{path}: Methodref #{idx} 的 nt#{nt} 不是 NameAndType (tag={ntag}) —— CP 错位")
            ni, di = struct.unpack(">HH", nraw[1:5])
            nname = cp_string(entries[ni - 1]); ndesc = cp_string(entries[di - 1])
            if cname == "java/lang/Object" and nname == "getClass" and ndesc == "()Ljava/lang/Class;":
                targets.append(idx)
    if not targets:
        return 0   # 原地补丁：已由 copytree 就位，无需写入

    # 追加新 CP 条目
    def add(tag, payload):
        nonlocal count
        entries.append((tag, bytes([tag]) + payload))
        idx = count; count += 1
        return idx
    u_cls = add(1, struct.pack(">H", len("com/yg/dnfgunner/ResUtil")) + b"com/yg/dnfgunner/ResUtil")
    c_cls = add(7, struct.pack(">H", u_cls))
    u_nm  = add(1, struct.pack(">H", 5) + b"tweak")
    u_ds  = add(1, struct.pack(">H", len("(Ljava/lang/Object;)Ljava/lang/Class;")) + b"(Ljava/lang/Object;)Ljava/lang/Class;")
    nt_e  = add(12, struct.pack(">HH", u_nm, u_ds))
    mref  = add(10, struct.pack(">HH", c_cls, nt_e))

    # 改写目标 Methodref 的 class/nt 索引
    for t in targets:
        tag, raw = entries[t - 1]
        entries[t - 1] = (tag, bytes([tag]) + struct.pack(">HH", c_cls, nt_e))

    # 方法 Code 里的 B6 t → B8 mref
    def flip_codes(seg):
        n = 0
        # 找所有 Code 属性内的 code:粗扫即可——直接对整个 rest 段做定向替换（B6+idx 唯一性足够）
        for t in targets:
            patt = bytes([0xB6, (t >> 8) & 0xFF, t & 0xFF])
            rep  = bytes([0xB8, (mref >> 8) & 0xFF, mref & 0xFF])
            n += seg.count(patt)
            seg = seg.replace(patt, rep)
        return seg, n

    rest, flips = flip_codes(bytearray(rest))

    # 重组
    out = bytearray(b[:8])
    out += struct.pack(">H", count)
    for tag, raw in entries:
        if raw is None:
            continue
        out += raw
    out += rest
    open(path, 'wb').write(bytes(out))
    return flips

if __name__ == "__main__":
    shutil.rmtree(DST, ignore_errors=True)
    shutil.copytree(SRC, DST)          # 整树拷贝（含 cn/ 子目录与资源）
    total = 0
    for root, _, files in os.walk(DST):
        for f in sorted(files):
            if not f.endswith(".class"): continue
            n = patch_class(os.path.join(root, f))
            if n:
                print(f"{f}: {n} 处 getClass 已重定向")
                total += n
    print("合计", total)
