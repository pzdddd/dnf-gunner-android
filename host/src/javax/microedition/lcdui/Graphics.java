package javax.microedition.lcdui;

import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

/** MIDP Graphics 垫层：包一个 android Canvas（零拷贝 drawRegion + 清理调试写盘）。 */
public class Graphics {
    public static final int SOLID = 0;
    public static final int DOTTED = 1;

    public static final int LEFT = 4;
    public static final int HCENTER = 1;
    public static final int RIGHT = 8;
    public static final int TOP = 16;
    public static final int BOTTOM = 32;
    public static final int VCENTER = 2;
    public static final int BASELINE = 64;

    // TRANS 常量
    public static final int TRANS_NONE = 0;
    public static final int TRANS_ROT90 = 1;
    public static final int TRANS_ROT180 = 2;
    public static final int TRANS_ROT270 = 3;
    public static final int TRANS_MIRROR = 4;
    public static final int TRANS_MIRROR_ROT90 = 5;
    public static final int TRANS_MIRROR_ROT180 = 6;
    public static final int TRANS_MIRROR_ROT270 = 7;

    static final int S = com.yg.dnfgunner.GameView.S;
    /** 像素风不过滤，保持锐利 */
    static final android.graphics.Paint FILTER = new android.graphics.Paint();
    static final android.graphics.Paint MONSTER_S21_PAINT = new android.graphics.Paint();
    static {
        FILTER.setFilterBitmap(false);
        FILTER.setAntiAlias(false);
        FILTER.setDither(false);
        MONSTER_S21_PAINT.setFilterBitmap(false);
        MONSTER_S21_PAINT.setAntiAlias(false);
        MONSTER_S21_PAINT.setDither(false);
        // 第21关专属暗黑血魔配色滤镜（红金暗影化，仅作用于第21关怪物，不影响主角/UI/原版19关）
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix(new float[]{
            1.35f, 0.25f, 0.10f, 0f, 18f,
            0.15f, 0.42f, 0.12f, 0f, -10f,
            0.12f, 0.10f, 0.65f, 0f, 8f,
            0f,    0f,    0f,    1f, 0f
        });
        MONSTER_S21_PAINT.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
    }
    final android.graphics.Canvas cv;
    final Paint paint = new Paint();
    final Rect tmpSrc = new Rect();
    final RectF tmpDst = new RectF();
    int color = 0;
    Font font = Font.getDefaultFont();
    int tx, ty;
    int cx, cy, cw, ch;

    public Graphics(android.graphics.Canvas c, int w, int h) {
        cv = c;
        cx = 0;
        cy = 0;
        cw = w;
        ch = h;
        paint.setStrokeWidth(1);
    }

    /** 回到画布初始状态并建立独立工作态：必须 save()，否则 clipRect 会改写基态导致裁剪永久收缩。 */
    private void resetState() {
        try {
            cv.restoreToCount(1);
        } catch (Throwable ignored) {
        }
        cv.save();
        if (S != 1) cv.scale(S, S);
        if (tx != 0 || ty != 0) cv.translate(tx, ty);
    }

    public void resetClip(int w, int h) {
        cx = 0;
        cy = 0;
        cw = w;
        ch = h;
        tx = 0;
        ty = 0;
        try {
            cv.restoreToCount(1);
        } catch (Throwable ignored) {
        }
        cv.save();
        if (S != 1) cv.scale(S, S);
        cv.clipRect(0, 0, w, h);
    }

    public void translate(int x, int y) {
        tx += x;
        ty += y;
        cv.translate(x, y);
    }

    public int getTranslateX() {
        return tx;
    }

    public int getTranslateY() {
        return ty;
    }

    public void setClip(int x, int y, int w, int h) {
        cx = x;
        cy = y;
        cw = w;
        ch = h;
        resetState();
        cv.clipRect(x, y, x + w, y + h);
    }

    public void clipRect(int x, int y, int w, int h) {
        cv.clipRect(x, y, x + w, y + h);
    }

    public int getClipX() {
        return cx;
    }

    public int getClipY() {
        return cy;
    }

    public int getClipWidth() {
        return cw;
    }

    public int getClipHeight() {
        return ch;
    }

    public void setColor(int rgb) {
        color = rgb;
        paint.setColor(0xFF000000 | (rgb & 0xFFFFFF));
    }

    public void setColor(int r, int g, int b) {
        setColor(((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF));
    }

    public int getColor() {
        return color & 0xFFFFFF;
    }

    public int getRedComponent() {
        return (color >> 16) & 0xFF;
    }

    public int getGreenComponent() {
        return (color >> 8) & 0xFF;
    }

    public int getBlueComponent() {
        return color & 0xFF;
    }

    public void setGrayScale(int v) {
        setColor(v, v, v);
    }

    public void setStrokeStyle(int style) {
    }

    public int getStrokeStyle() {
        return SOLID;
    }

    public void setFont(Font f) {
        font = (f != null) ? f : Font.getDefaultFont();
    }

    public Font getFont() {
        return font;
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        paint.setStyle(Paint.Style.STROKE);
        cv.drawLine(x1, y1, x2, y2, paint);
    }

    public void fillRect(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        cv.drawRect(x, y, x + w, y + h, paint);
    }

    public void drawRect(int x, int y, int w, int h) {
        paint.setStyle(Paint.Style.STROKE);
        cv.drawRect(x + 0.5f, y + 0.5f, x + w - 0.5f, y + h - 0.5f, paint);
    }

    public void drawRoundRect(int x, int y, int w, int h, int arcW, int arcH) {
        paint.setStyle(Paint.Style.STROKE);
        tmpDst.set(x, y, x + w, y + h);
        cv.drawRoundRect(tmpDst, arcW / 2f, arcH / 2f, paint);
    }

    public void fillRoundRect(int x, int y, int w, int h, int arcW, int arcH) {
        paint.setStyle(Paint.Style.FILL);
        tmpDst.set(x, y, x + w, y + h);
        cv.drawRoundRect(tmpDst, arcW / 2f, arcH / 2f, paint);
    }

    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        paint.setStyle(Paint.Style.STROKE);
        tmpDst.set(x, y, x + w, y + h);
        cv.drawArc(tmpDst, -startAngle, -arcAngle, false, paint);
    }

    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        paint.setStyle(Paint.Style.FILL);
        tmpDst.set(x, y, x + w, y + h);
        cv.drawArc(tmpDst, -startAngle, -arcAngle, true, paint);
    }

    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        path.lineTo(x3, y3);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        cv.drawPath(path, paint);
    }

    // ---------- 文字 ----------
    public void drawString(String str, int x, int y, int anchors) {
        if (str == null) return;
        drawSubstring(str, 0, str.length(), x, y, anchors);
    }

    public void drawSubstring(String str, int offset, int len, int x, int y, int anchors) {
        if (str == null || len <= 0) return;
        String sub;
        try {
            sub = str.substring(offset, Math.min(offset + len, str.length()));
        } catch (Throwable t) {
            return;
        }
        if (sub.length() == 0) return;
        sub = com.yg.dnfgunner.GameplayD.mapTitleOverride(sub, x, y);
        android.graphics.Paint fp = font.paint();
        fp.setColor(paint.getColor());

        float dx = x;
        if ((anchors & RIGHT) != 0) dx = x - fp.measureText(sub);
        else if ((anchors & HCENTER) != 0) dx = x - fp.measureText(sub) / 2f;

        android.graphics.Paint.FontMetrics fm = fp.getFontMetrics();
        float dy;
        if ((anchors & BASELINE) != 0) dy = y;
        else if ((anchors & BOTTOM) != 0) dy = y - fm.descent;
        else if ((anchors & VCENTER) != 0) dy = y - (fm.ascent + fm.descent) / 2f;
        else dy = y - fm.ascent;

        cv.drawText(sub, dx, dy, fp);
    }

    public void drawChar(char ch, int x, int y, int anchors) {
        drawString(String.valueOf(ch), x, y, anchors);
    }

    public void drawChars(char[] data, int offset, int length, int x, int y, int anchors) {
        if (data == null) return;
        drawSubstring(new String(data), offset, length, x, y, anchors);
    }

    // ---------- 图片 ----------
    public void drawImage(Image img, int x, int y, int anchors) {
        if (img == null || img.getWidth() <= 0) return;
        int w = img.getWidth(), h = img.getHeight();
        int bw = img.bitmap().getWidth(), bh = img.bitmap().getHeight();
        int VWx = com.yg.dnfgunner.GameView.VW, VHy = com.yg.dnfgunner.GameView.VH;
        float bAspect = (float) bw / bh, cAspect = (float) VWx / VHy;
        boolean fullByBitmap = (bw >= VWx && bh >= VHy && Math.abs(bAspect - cAspect) < 0.25f);
        if (img.isTitle || fullByBitmap || (w >= VWx - 2 && h >= VHy - 2)) {
            tmpDst.set(0, 0, VWx, VHy);
            cv.drawBitmap(img.bitmap(), null, tmpDst, FILTER);
            return;
        }
        boolean big = (w >= 200 && h >= 200 && (float) w / h > 1.4f);
        if ((anchors & RIGHT) != 0) x -= w;
        else if (!big && (anchors & HCENTER) != 0) x -= w / 2;
        if ((anchors & BOTTOM) != 0) y -= h;
        else if (!big && (anchors & VCENTER) != 0) y -= h / 2;
        tmpDst.set(x, y, x + w, y + h);
        android.graphics.Bitmap s21 = com.yg.dnfgunner.GameplayD.getStage21OverrideBitmap(w, h);
        android.graphics.Paint dp = (s21 == null && img.isMonsterSprite && com.yg.dnfgunner.GameplayD.isStage21Active())
                ? MONSTER_S21_PAINT : FILTER;
        cv.drawBitmap(s21 != null ? s21 : img.bitmap(), null, tmpDst, dp);
    }

    /** 修复：使用 Rect 零拷贝裁剪绘制，彻底消除每帧 Bitmap.createBitmap 的内存泄漏与 GC 卡顿 */
    public void drawRegion(Image img, int sx, int sy, int sw, int sh, int transform, int x, int y, int anchors) {
        if (img == null || sw <= 0 || sh <= 0) return;
        android.graphics.Bitmap src = img.bitmap();
        int scf = Math.max(1, img.scaleFactor());

        int bsx = sx * scf;
        int bsy = sy * scf;
        int bsw = sw * scf;
        int bsh = sh * scf;
        if (bsx < 0) { bsw += bsx; bsx = 0; }
        if (bsy < 0) { bsh += bsy; bsy = 0; }
        if (bsx >= src.getWidth() || bsy >= src.getHeight()) return;
        if (bsx + bsw > src.getWidth()) bsw = src.getWidth() - bsx;
        if (bsy + bsh > src.getHeight()) bsh = src.getHeight() - bsy;
        if (bsw <= 0 || bsh <= 0) return;

        tmpSrc.set(bsx, bsy, bsx + bsw, bsy + bsh);

        boolean rot = (transform == TRANS_ROT90 || transform == TRANS_ROT270
                || transform == TRANS_MIRROR_ROT90 || transform == TRANS_MIRROR_ROT270);
        int dw = rot ? sh : sw;
        int dh = rot ? sw : sh;

        if ((anchors & RIGHT) != 0) x -= dw;
        else if ((anchors & HCENTER) != 0) x -= dw / 2;
        if ((anchors & BOTTOM) != 0) y -= dh;
        else if ((anchors & VCENTER) != 0) y -= dh / 2;

        boolean mirror = (transform == TRANS_MIRROR || transform == TRANS_MIRROR_ROT90
                || transform == TRANS_MIRROR_ROT180 || transform == TRANS_MIRROR_ROT270);
        int deg = 0;
        if (transform == TRANS_ROT90 || transform == TRANS_MIRROR_ROT90) deg = 90;
        else if (transform == TRANS_ROT180 || transform == TRANS_MIRROR_ROT180) deg = 180;
        else if (transform == TRANS_ROT270 || transform == TRANS_MIRROR_ROT270) deg = 270;

        if (deg == 0 && !mirror) {
            tmpDst.set(x, y, x + dw, y + dh);
            android.graphics.Paint dp = (img.isMonsterSprite && com.yg.dnfgunner.GameplayD.isStage21Active()) ? MONSTER_S21_PAINT : FILTER;
            cv.drawBitmap(src, tmpSrc, tmpDst, dp);
            return;
        }
        cv.save();
        // 围绕目标矩形中心执行旋转与镜像，避免创建任何临时位图
        cv.translate(x + dw * 0.5f, y + dh * 0.5f);
        if (deg != 0) cv.rotate(deg);
        if (mirror) cv.scale(-1f, 1f);
        tmpDst.set(-sw * 0.5f, -sh * 0.5f, sw * 0.5f, sh * 0.5f);
        android.graphics.Paint dp = (img.isMonsterSprite && com.yg.dnfgunner.GameplayD.isStage21Active()) ? MONSTER_S21_PAINT : FILTER;
        cv.drawBitmap(src, tmpSrc, tmpDst, dp);
        cv.restore();
    }

    /** 修复：正确处理 offset、scanlength、processAlpha 并在绘制后立即释放临时位图 */
    public void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha) {
        if (rgbData == null || width <= 0 || height <= 0) return;
        int[] buf = new int[width * height];
        for (int row = 0; row < height; row++) {
            int srcOff = offset + row * scanlength;
            int dstOff = row * width;
            if (srcOff < 0 || srcOff + width > rgbData.length) continue;
            if (processAlpha) {
                System.arraycopy(rgbData, srcOff, buf, dstOff, width);
            } else {
                for (int col = 0; col < width; col++) {
                    buf[dstOff + col] = 0xFF000000 | (rgbData[srcOff + col] & 0x00FFFFFF);
                }
            }
        }
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(buf, width, height, android.graphics.Bitmap.Config.ARGB_8888);
        cv.drawBitmap(b, x, y, FILTER);
        b.recycle();
    }

    public int getDisplayColor(int c) {
        return 0xFF000000 | c;
    }
}
