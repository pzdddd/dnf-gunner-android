#!/bin/bash
# 步骤2：AI 放大 4 倍（Real-ESRGAN / Upscayl 的命令行版）
# 安装：https://github.com/xinntao/Real-ESRGAN/releases  解压得到 realesrgan-ncnn-vulkan
set -e
IN="${1:-./assets_export}"
OUT="${2:-./assets_4x}"
BIN="${REALESRGAN:-realesrgan-ncnn-vulkan}"
MODEL="${MODEL:-realesr-animevideov3}"   # 像素/动漫风格首选
mkdir -p "$OUT"
find "$IN" -type d | while read -r d; do
  rel="${d#$IN}"; rel="${rel#/}"
  mkdir -p "$OUT/$rel"
  "$BIN" -i "$d" -o "$OUT/$rel" -n "$MODEL" -s 4 -f png
done
echo "AI 放大完成 → $OUT"
