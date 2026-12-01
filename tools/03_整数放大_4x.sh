#!/bin/bash
# 备选方案：纯最近邻整数放大（零糊化，但不会增加细节）
# 适合 UI 面板、边框、数字这类几何图形
set -e
IN="${1:-./assets_export}"
OUT="${2:-./assets_point4x}"
cp -r "$IN" "$OUT"
find "$OUT" -name "*.png" -print0 | xargs -0 mogrify -filter point -resize 400%
echo "最近邻 4x 完成 → $OUT"
