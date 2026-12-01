# 素材画质提升工具链

## 推荐路线（这条最省力）

1. `01_预处理_索引色转RGBA.sh  ./assets_export`
2. `02_AI放大_4x.sh ./assets_export ./assets_4x`
3. `04_校验放大倍数.py ./assets_export ./assets_4x 4`
4. 用 Aseprite 打开 `assets_4x` 里**主角 201 帧 + 怪物 396 帧**逐张修边（AI 会把 1px 描边糊掉）
5. 打包回传，我在引擎侧接入

## 工具清单

| 用途 | 工具 | 说明 |
|---|---|---|
| AI 放大 | **Upscayl**（GUI，免费）/ `realesrgan-ncnn-vulkan`（CLI） | 模型选 `realesr-animevideov3` 或 `realesrgan-x4plus-anime` |
| AI 放大（更保守） | **waifu2x**（waifu2x.udp.jp 网页版） | 对纯像素线条更稳，可只开 4x 不降噪 |
| 像素画精修 | **Aseprite**（付费，最佳）/ **Pixelorama**（免费） | 索引色、洋葱皮、帧对齐都支持 |
| 大图重画 | **Krita** | 免费，适合 241×292 这类背景大图 |
| 批量处理/校验 | **ImageMagick**（`mogrify`/`identify`/`montage`） | 脚本已用 |
| 对比检查 | ImageMagick `montage` 或 Aseprite 图层叠加 | 防止错位 1px |

## 硬性要求（不满足会导致错位/穿模）

- 尺寸必须**精确等于原始 ×4**，不允许 3.99x、不允许留白
- 保留 **Alpha 透明通道**（color-type 6）
- **文件名与帧顺序完全不变**（引擎按序号取帧）
- 不要改变图形在画布中的**锚点位置**（例如原图 6×9，放大后 24×36，内容必须占满对应比例）
- 1×1 占位图可忽略

## 分工建议

- AI 批量跑 4×：约 20 分钟
- 人工修：主角 201 帧优先，怪物 396 帧里只修出现频率高的 6~8 种
- 纯 UI 面板/数字：用 `03_整数放大_4x.sh` 直接最近邻，反而更干净
