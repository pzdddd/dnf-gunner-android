#!/bin/bash
# DNF枪手篇 J2ME→Android 移植构建（单 ClassLoader 方案）
set -e
PORT=/root/workspace/dnf_port
SDK=/opt/android-sdk
AJ=$SDK/platforms/android-36/android.jar
BT=$SDK/build-tools/36.0.0
OUT=$PORT/out
HOST=$PORT/host

rm -rf $OUT/build && mkdir -p $OUT/build/hostcls $OUT/build/merged

echo "== 1/5 补丁游戏类 =="
python3 $PORT/patch_getclass.py | tail -1
jar cf $OUT/build/game_src.jar -C $PORT/patched .

echo "== 2/5 编译宿主 =="
find $HOST/src -name "*.java" > $OUT/build/sources.txt
javac -source 8 -target 8 -nowarn -encoding UTF-8 -cp $AJ -d $OUT/build/hostcls @$OUT/build/sources.txt 2>&1 | grep -E "error:" | head -10 || true
jar cf $OUT/build/host_src.jar -C $OUT/build/hostcls .

echo "== 3/5 合并 dex（游戏+宿主同一个 dex，单 ClassLoader）=="
java -cp $BT/lib/d8.jar com.android.tools.r8.D8 --release --min-api 23 --lib $AJ \
  --output $OUT/build/merged $OUT/build/host_src.jar $OUT/build/game_src.jar 2>&1 | grep -E "^Error|error:" | head -5 || true
ls $OUT/build/merged/

echo "== 4/5 打包（资源放 APK 根目录，供 ClassLoader.getResourceAsStream 直接命中）=="
aapt2 compile --dir $HOST/res -o $OUT/res.zip
aapt2 link -o $OUT/unsigned.apk -I $SDK/platforms/android-34/android.jar \
  --manifest $HOST/AndroidManifest.xml $OUT/res.zip
cd $OUT/build/merged && zip -q $OUT/unsigned.apk classes*.dex
cd $PORT/assets_fs4 && find . -type f ! -name "*.class" ! -path "./META-INF/*" -printf "%P\n" \
  | xargs aapt add -f $OUT/unsigned.apk >/dev/null
# 21关血月深渊素材：assets/gameplay_d/ 路径
python3 - "$OUT/unsigned.apk" "$HOST/assets/gameplay_d" <<'PYEOF2'
import sys, os, zipfile
apk, gd = sys.argv[1], sys.argv[2]
if not os.path.isdir(gd):
    sys.exit(0)
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    for f in sorted(os.listdir(gd)):
        if not f.lower().endswith('.png'): continue
        arc = 'assets/gameplay_d/' + f
        if arc in z.namelist(): continue
        z.write(os.path.join(gd, f), arc)
PYEOF2
# 按钮图片：用 python 直接写入 zip，保证 assets/btn/ 路径正确
python3 - "$OUT/unsigned.apk" "$HOST/assets/btn" <<'PYEOF'
import sys, os, zipfile
apk, btndir = sys.argv[1], sys.argv[2]
if not os.path.isdir(btndir):
    sys.exit(0)
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    for f in sorted(os.listdir(btndir)):
        if not f.lower().endswith('.png'): continue
        arc = 'assets/btn/' + f
        if arc in z.namelist(): continue
        z.write(os.path.join(btndir, f), arc)
PYEOF

echo "== 5/5 签名 =="
KS=$OUT/debug.keystore
if [ ! -f $KS ]; then
  keytool -genkeypair -keystore $KS -alias androiddebugkey -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US" 2>/dev/null
fi
java -jar $BT/lib/apksigner.jar sign --ks $KS --ks-pass pass:android \
  --ks-key-alias androiddebugkey --out $OUT/dnf-signed.apk $OUT/unsigned.apk
java -jar $BT/lib/apksigner.jar verify $OUT/dnf-signed.apk && echo "签名校验通过"
ls -la $OUT/dnf-signed.apk