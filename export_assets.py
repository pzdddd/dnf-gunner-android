#!/usr/bin/env python3
"""把游戏资源导出成可编辑的标准 PNG / 分类目录 / 资源包。

- *.pngnx : 12 字节自定义头 + 标准 PNG 数据
- *.pkm   : "_PKM" 容器，内含 N 张共用调色板的 PNG 子图
- *.png   : 原样
"""
import os, struct, sys, zipfile, shutil, zlib

SRC = "/root/workspace/dnf_port/extracted"
DST = "/root/workspace/dnf_port/assets_export"
PNG_SIG = b'\x89PNG\r\n\x1a\n'


def pngnx_to_png(data):
    """pngnx: 前 12 字节头，其后是完整 PNG"""
    if data[:4] == b'\x89PNG':
        return data
    if len(data) > 12 and data[12:16] == b'\x89PNG':
        return data[12:]
    return None


def _read_chunk(d, p):
    if p + 8 > len(d):
        return None
    ln = struct.unpack_from(">I", d, p)[0]
    tag = d[p + 4:p + 8]
    end = p + 8 + ln + 4
    if end > len(d):
        return None
    return tag, ln, p, end


def pkm_to_pngs(data):
    """拆出容器内所有子图（按 PNG 签名定位，重算 CRC 重建标准 PNG）"""
    SIG = PNG_SIG
    sigs = []
    p = 0
    while True:
        i = data.find(SIG, p)
        if i < 0:
            break
        sigs.append(i)
        p = i + 1
    if not sigs:
        return []

    def mk(tag, body):
        return struct.pack(">I", len(body)) + tag + body + \
               struct.pack(">I", zlib.crc32(tag + body) & 0xffffffff)

    plte = trns = b''
    q = data.find(b'PLTE')
    if 0 < q < sigs[0]:
        ln = struct.unpack_from(">I", data, q - 4)[0]
        plte = mk(b'PLTE', data[q + 4:q + 4 + ln])
    q = data.find(b'tRNS')
    if 0 < q < sigs[0]:
        ln = struct.unpack_from(">I", data, q - 4)[0]
        trns = mk(b'tRNS', data[q + 4:q + 4 + ln])

    out = []
    for k, s in enumerate(sigs):
        nxt = sigs[k + 1] if k + 1 < len(sigs) else len(data)
        ih = data.find(b'IHDR', s, nxt)
        idt = data.find(b'IDAT', s, nxt)
        ie = data.find(b'IEND', s, nxt)
        if min(ih, idt, ie) < 0:
            continue
        ihl = struct.unpack_from(">I", data, ih - 4)[0]
        ihd = data[ih + 4:ih + 4 + ihl]
        idl = struct.unpack_from(">I", data, idt - 4)[0]
        idd = data[idt + 4:idt + 4 + idl]
        out.append(SIG + mk(b'IHDR', ihd) + plte + trns + mk(b'IDAT', idd) + mk(b'IEND', b''))
    return out


def png_size(b):
    try:
        i = b.find(b'IHDR')
        return struct.unpack_from(">II", b, i + 4)
    except Exception:
        return (0, 0)


def classify(rel):
    r = rel.replace('\\', '/')
    low = r.lower()
    if '/gunner/' in low:
        return '01_主角枪手'
    if '/object/' in low:
        return '02_怪物与物件'
    if any(x in low for x in ['/g_devo/', '/g_doll/', '/g_ex/', '/g_fox/', '/g_ghos/',
                              '/g_gobl/', '/g_gol/', '/g_kera/', '/g_mirk/', '/g_seri/',
                              '/g_spid/', '/g_towk/', '/g_zigh/', '/g_zomb/', '/deadmo/']):
        return '03_怪物图集'
    if '/npc/' in low:
        return '04_NPC'
    if '/effect/' in low:
        return '05_特效'
    if '/ui' in low or 'menubg' in low or 'num_img' in low or 'mgnum' in low:
        return '06_界面UI'
    if 'item' in low or 'equip' in low or 'skill' in low:
        return '07_物品技能图标'
    if '/door/' in low or '/new_in/' in low:
        return '08_场景元素'
    if low.startswith('res/snd/'):
        return '09_音效'
    if low.startswith('res/font/'):
        return '10_字体数据'
    if low.startswith('res/scenario/') or low.startswith('res/sdata/'):
        return '11_剧情数据'
    if low.endswith(('.png', '.pngnx')):
        return '12_其他图像'
    return '13_其他'


def main():
    shutil.rmtree(DST, ignore_errors=True)
    os.makedirs(DST, exist_ok=True)
    stat = {}
    total = 0
    for root, _, files in os.walk(SRC):
        for fn in files:
            if fn.startswith('.') or fn.endswith('.class'):
                continue
            src = os.path.join(root, fn)
            rel = os.path.relpath(src, SRC)
            if rel.startswith('META-INF'):
                continue
            cat = classify(rel)
            low = fn.lower()
            data = open(src, 'rb').read()
            base = os.path.splitext(fn)[0]
            sub = os.path.relpath(os.path.dirname(src), SRC)
            outp = os.path.join(DST, cat, sub)
            os.makedirs(outp, exist_ok=True)

            if low.endswith('.pngnx'):
                png = pngnx_to_png(data)
                if png:
                    open(os.path.join(outp, base + '.png'), 'wb').write(png)
                    stat[cat] = stat.get(cat, 0) + 1
                    total += 1
                else:
                    open(os.path.join(outp, fn), 'wb').write(data)
            elif low.endswith('.pkm'):
                imgs = pkm_to_pngs(data)
                if imgs:
                    for k, im in enumerate(imgs):
                        w, h = png_size(im)
                        name = base if len(imgs) == 1 else f"{base}_{k:03d}_{w}x{h}"
                        open(os.path.join(outp, name + '.png'), 'wb').write(im)
                        stat[cat] = stat.get(cat, 0) + 1
                        total += 1
                else:
                    open(os.path.join(outp, fn), 'wb').write(data)
            else:
                open(os.path.join(outp, fn), 'wb').write(data)

    # 说明文件
    readme = """# 地下城与勇士·枪手篇 资源包

原始分辨率：**240 × 320**（J2ME 竖屏）。所有图像已转成标准 **PNG**，可直接用 Photoshop / Aseprite / Krita 编辑。

## 目录

| 目录 | 内容 |
|---|---|
| 01_主角枪手 | 主角 gunner 的全部动作帧（201 张，4~8 位调色板小图） |
| 02_怪物与物件 | object 系列（道具、机关、弹道等） |
| 03_怪物图集 | G_* 系列怪物（每只一个多图容器，已拆成单帧） |
| 04_NPC | NPC 立绘 |
| 05_特效 | 打击/技能特效 |
| 06_界面UI | 菜单背景、数字、面板 |
| 07_物品技能图标 | 道具、装备、技能图标 |
| 08_场景元素 | 门、场景装饰 |
| 09_音效 | 原始 MIDI（0.mid / 1.mid / 2.mid） |
| 10_字体数据 | gunner.FON / ascii.FON / txtIdx.txt（点阵字库） |
| 11_剧情数据 | scenario / sdata 文本与数值表 |
| 12_其他图像 | logo、标题图等 |

## 原格式说明

- `.pngnx` = 12 字节自定义头 + 标准 PNG
- `.pkm` = `_PKM` 容器：10 字节头 + 共享 PLTE/tRNS + N 个 PNG 子图（IHDR+IDAT+IEND）

## 重绘注意

1. **保持画布尺寸不变**，否则坐标与碰撞会对不上（引擎按原图尺寸计算）。
2. 主角帧命名 `gunner[000]`~`gunner[200]` 对应不同动作与朝向，**顺序不能改**。
3. 多帧图集拆分出的文件名带 `_序号_宽x高`，重绘后请按原尺寸导出为 PNG。
4. 想提高画质建议 **2× / 4× 整数倍重绘**（如 480×640），我可以在引擎侧加自动缩放。
5. 透明度必须保留（PNG Alpha），否则会盖住背景。
"""
    open(os.path.join(DST, 'README.md'), 'w', encoding='utf-8').write(readme)

    zp = "/sdcard/Download/DSH-Go/DNF资源包.zip"
    with zipfile.ZipFile(zp, 'w', zipfile.ZIP_DEFLATED) as z:
        for root, _, files in os.walk(DST):
            for fn in files:
                full = os.path.join(root, fn)
                z.write(full, os.path.relpath(full, DST))
    print("导出统计：")
    for k in sorted(stat):
        print(f"  {k}: {stat[k]} 张")
    print("图像总数:", total)
    print("压缩包:", zp, os.path.getsize(zp) // 1024, "KB")


if __name__ == '__main__':
    main()
