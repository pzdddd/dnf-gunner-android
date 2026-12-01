#!/bin/bash
# 步骤1：把调色板 PNG（color-type 3）转成 RGBA（color-type 6）
# AI 放大工具通常不认索引色，透明会被吃掉，必须先转
set -e
DIR="${1:-./assets_export}"
find "$DIR" -name "*.png" -print0 | while IFS= read -r -d '' f; do
  # 跳过纯 1x1 占位图
  size=$(identify -format "%wx%h" "$f")
  [ "$size" = "1x1" ] && continue
  mogrify -define png:color-type=6 "$f"
done
echo "预处理完成：索引色 → RGBA"
