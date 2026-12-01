# 地下城与勇士·枪手篇 — Android 移植版

J2ME/Symbian 原版《地下城与勇士-枪手篇》到 Android 的完整移植工程，包含 J2ME 运行时垫层、4× 素材超采样渲染、虚拟按键系统，以及自制的第 21 关「血月深渊」原生副本。

## 特性

- **678×305 虚拟分辨率**：1280×720 以上屏幕做到 1:1 像素映射，画面不缩放不失真
- **4× 素材超采样**：位图按 4 倍绘制后由引擎统一缩小，边缘锐利
- **虚拟摇杆 + 图片按键**：15 个像素风按钮，支持拖动、缩放、震动反馈，布局可存档
- **智能按键显隐**：菜单前（标题/开场）隐藏全部按键点屏继续，城镇隐藏战斗键，开菜单后显示 `*` `#`
- **地图加宽 720px**：`ak.bS()` 尺寸表补丁 + 地图数据重建，适配宽屏视口
- **HUD 原生方案**：直接用游戏 4× 超采样 HUD，零额外性能开销
- **第 21 关「血月深渊」**：原生融入选关系统，专属背景/地板/怪物配色/BOSS 房

## 目录结构

```
host/src/            Android 宿主层与 J2ME 垫层
  com/yg/dnfgunner/  GameView（渲染/按键）、MainActivity、GameplayD（第21关）
  javax/microedition/  LCDUI、Media、RMS、IO 垫层实现
host/assets/btn/     15 个按键图片
host/assets/gameplay_d/  血月深渊素材
extracted/           游戏原始类与资源（需自备原版 jar 解包）
assets_fs4/          当前使用的 4× 素材（pngnx 格式）
tools/               素材放大工具链
build_apk.sh         一键构建
import_pkg.py        素材包导入（pngnx 转换 + dnfcale 标签）
patch_getclass.py    getClass 字节码补丁（资源加载重定向）
```

## 构建

需要 JDK 17、Android SDK（platform android-36、build-tools 36.0.0）。

```bash
# 1. 准备游戏原始类与资源到 extracted/
#    从原版 jar 解包，class 放 extracted/ 根，资源放 extracted/res/

# 2. 导入素材包（可选，已有 assets_fs4 可跳过）
python3 import_pkg.py <解包的4x素材目录> assets_fs4

# 3. 构建
./build_apk.sh
# 产物：out/dnf-signed.apk
```

## 技术要点

### 单 ClassLoader 架构

游戏类与宿主层合并进同一个 `classes.dex`。双 ClassLoader 会导致跨加载器解析 `PlayerListener` 失败，这个坑踩过。

### pngnx 格式

游戏自定义的图片格式：12 字节头 + 标准 PNG。素材必须保持**索引色 + PLTE/tRNS**，转成 RGBA 后游戏会直接跳过不渲染。

### getClass() 补丁

原版用 `"".getClass().getResourceAsStream()` 读资源，拿到的是 `String` 的 bootstrap loader，永远找不到 jar 内资源。`patch_getclass.py` 把 23 处调用重定向到 `ResUtil.tweak`。

### 地图尺寸

`ak.k(int,int)` 是一张硬编码的段尺寸表（20 个段的宽×高）。地图数据 `dgn_map.tto` 按段顺序拼接，改宽度必须同时改尺寸表和重建数据。

## 致谢

原版游戏版权归 NEXON / 腾讯所有。本项目仅作技术研究与个人怀旧使用，不分发原版游戏资源。
