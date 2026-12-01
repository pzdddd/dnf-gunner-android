package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;

public class Image {
    static final int S = com.yg.dnfgunner.GameView.S;
    final Bitmap bmp;
    int lw, lh;      // 逻辑尺寸（游戏看到的尺寸）
    int sc = 1;      // 位图/逻辑 比率（4x 素材=4，原尺寸=1）
    boolean isTitle = false;   // 标题图需要满铺绘制
    boolean isMonsterSprite = false; // .pkm 怪物精灵标记（用于第21关专属血魔着色，不影响主角与UI）

    Image(Bitmap b) {
        this.bmp = b;
        this.lw = b.getWidth();
        this.lh = b.getHeight();
        this.sc = 1;
    }

    Image(Bitmap b, int logicalW, int logicalH) {
        this.bmp = b;
        this.lw = Math.max(1, logicalW);
        this.lh = Math.max(1, logicalH);
        this.sc = Math.max(1, Math.round((float) b.getWidth() / this.lw));
    }

    public int scaleFactor() {
        if (lw > 0) {
            int real = Math.round((float) bmp.getWidth() / lw);
            if (real >= 1) return real;
        }
        return sc;
    }

    /** 从 PNG 的 tEXt(dnfscale=WxH) 读取原始逻辑尺寸 */
    /** EPX 2x：像素画专用边缘平滑（纯整数运算） */
    static Bitmap epx2x(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        int[] in = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        int ow = w * 2;
        int[] out = new int[ow * h * 2];
        for (int y = 0; y < h; y++) {
            int up = (y > 0 ? y - 1 : y);
            int dn = (y < h - 1 ? y + 1 : y);
            for (int x = 0; x < w; x++) {
                int lf = (x > 0 ? x - 1 : x);
                int rt = (x < w - 1 ? x + 1 : x);
                int P = in[y * w + x];
                int A = in[up * w + x];
                int C = in[dn * w + x];
                int B = in[y * w + rt];
                int D = in[y * w + lf];
                int e0 = (D == A && D != C && A != B) ? D : P;
                int e1 = (B == A && B != C && A != D) ? B : P;
                int e2 = (D == C && D != A && C != B) ? D : P;
                int e3 = (B == C && B != D && C != A) ? B : P;
                int o = (y * 2) * ow + x * 2;
                out[o] = e0;
                out[o + 1] = e1;
                out[o + ow] = e2;
                out[o + ow + 1] = e3;
            }
        }
        Bitmap b = Bitmap.createBitmap(ow, h * 2, Bitmap.Config.ARGB_8888);
        b.setPixels(out, 0, ow, 0, 0, ow, h * 2);
        return b;
    }

    /** 运行时把原尺寸小图提升到 S 倍（供 .pkm 子图等无标签素材使用；用邻近放大避免1像素列镜像翻转错位发糊） */
    static Bitmap refine(Bitmap b) {
        if (S <= 1) return b;
        int w = b.getWidth(), h = b.getHeight();
        if (w < 2 || h < 2) return b;
        if ((long) w * h > 260L * 260L) return b;
        return Bitmap.createScaledBitmap(b, w * S, h * S, false);
    }

    static int[] readScaleTag(byte[] d, int off, int len) {
        try {
            int end = off + len;
            int p = off + 8;
            while (p + 8 <= end) {
                int cl = ((d[p] & 255) << 24) | ((d[p+1] & 255) << 16) | ((d[p+2] & 255) << 8) | (d[p+3] & 255);
                String tag = new String(d, p + 4, 4, "ISO-8859-1");
                if ("tEXt".equals(tag)) {
                    int ds = p + 8;
                    int nul = -1;
                    for (int i = ds; i < ds + cl && i < end; i++) {
                        if (d[i] == 0) { nul = i; break; }
                    }
                    if (nul > 0) {
                        String key = new String(d, ds, nul - ds, "ISO-8859-1");
                        if ("dnfscale".equals(key)) {
                            String v = new String(d, nul + 1, ds + cl - nul - 1, "ISO-8859-1").trim();
                            String[] parts = v.split("x");
                            if (parts.length >= 2) {
                                int lw = Integer.parseInt(parts[0].trim());
                                int lh = Integer.parseInt(parts[1].trim());
                                int sc = (parts.length >= 3) ? Integer.parseInt(parts[2].trim()) : 0;
                                return new int[]{lw, lh, sc};
                            }
                        }
                    }
                }
                if ("IDAT".equals(tag)) break;
                p += 12 + cl;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    Bitmap bitmap() {
        return bmp;
    }

    public int getWidth() {
        return lw;
    }

    public int getHeight() {
        return lh;
    }

    public static Image createImage(byte[] data, int offset, int length) {
        Bitmap b = null;
        boolean logIt = com.yg.dnfgunner.GameView.menuReached && com.yg.dnfgunner.GameView.createLog < 80;
        try {
            b = BitmapFactory.decodeByteArray(data, offset, length);
        } catch (Throwable t) {
            System.out.println("IMG skia throw: " + t);
        }
        if (b == null) {
            try {
                b = decodePngLenient(data, offset, length);
                if (b != null) System.out.println("IMG lenient OK " + length + "B " + b.getWidth() + "x" + b.getHeight());
            } catch (Throwable t) {
                System.out.println("IMG lenient ex: " + t);
                com.yg.dnfgunner.Dbg.log("IMG lenient ex " + t);
            }
        }
        if (b == null) {
            System.out.println("IMG decode FAIL len=" + length);
            com.yg.dnfgunner.Dbg.log("IMG decode FAIL len=" + length);
            b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            b.eraseColor(0xFFFF00FF);
        }
        int[] scTag = readScaleTag(data, offset, length);
        if (scTag != null) return new Image(b, scTag[0], scTag[1]);
        try {
            int lw0 = b.getWidth(), lh0 = b.getHeight();
            Bitmap up = refine(b);
            if (up != b) {
                Image res = new Image(up, lw0, lh0);
                // 排除极小UI符号、33x32大地图图标及宽屏背景块，精准命中 .pkm 怪物/BOSS 精灵帧
                if (lw0 >= 14 && lh0 >= 16 && lw0 <= 120 && lh0 <= 120
                        && !(lw0 == 33 && lh0 == 32) && !(lw0 == 89 && lh0 == 189)
                        && !(lw0 == 68 && lh0 == 77) && !(lw0 == 63 && lh0 == 66) && !(lw0 == 64 && lh0 == 69)) {
                    res.isMonsterSprite = true;
                }
                return res;
            }
        } catch (Throwable ignored) {
        }
        return new Image(b);
    }

    // ---------- 宽容 PNG 解码器（支持 0/2/3/4/6 色型、1/2/4/8 位深、tRNS，忽略 CRC） ----------
    private static int u32(byte[] d, int p) {
        return ((d[p] & 255) << 24) | ((d[p + 1] & 255) << 16) | ((d[p + 2] & 255) << 8) | (d[p + 3] & 255);
    }

    private static Bitmap decodePngLenient(byte[] d, int off, int len) throws Exception {
        if (len < 8 || (d[off] & 255) != 0x89) return null;
        int p = off + 8;
        int w = 0, h = 0, depth = 0, ctype = 0, interlace = 0;
        int[] palette = null;
        int[] trns = null;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        boolean seenIEND = false;
        while (p + 8 <= off + len) {
            int ln = u32(d, p);
            String typ = new String(d, p + 4, 4, "ISO-8859-1");
            int ds = p + 8;
            if ("IHDR".equals(typ) && ln >= 13) {
                w = u32(d, ds);
                h = u32(d, ds + 4);
                depth = d[ds + 8] & 255;
                ctype = d[ds + 9] & 255;
                interlace = d[ds + 12] & 255;
            } else if ("PLTE".equals(typ)) {
                int n = ln / 3;
                palette = new int[n];
                for (int i = 0; i < n; i++) {
                    palette[i] = 0xFF000000 | ((d[ds + i * 3] & 255) << 16)
                            | ((d[ds + i * 3 + 1] & 255) << 8) | (d[ds + i * 3 + 2] & 255);
                }
            } else if ("tRNS".equals(typ)) {
                if (ctype == 3) {
                    trns = new int[ln];
                    for (int i = 0; i < ln; i++) trns[i] = d[ds + i] & 255;
                } else if (ctype == 0 && ln >= 2) {
                    trns = new int[]{-1, (d[ds] & 255) * 17};
                } else if (ctype == 2 && ln >= 6) {
                    trns = new int[]{-2, (d[ds] & 255) * 17, (d[ds + 2] & 255) * 17, (d[ds + 4] & 255) * 17};
                }
            } else if ("IDAT".equals(typ)) {
                idat.write(d, ds, ln);
            } else if ("IEND".equals(typ)) {
                seenIEND = true;
                break;
            }
            p += 12 + ln;
        }
        if (w <= 0 || h <= 0 || w > 4096 || h > 4096) throw new Exception("bad size " + w + "x" + h);
        if (interlace != 0) throw new Exception("interlace unsupported");
        if (!seenIEND) System.out.println("IMG no IEND, try continue");

        java.util.zip.Inflater inf = new java.util.zip.Inflater();
        byte[] z = idat.toByteArray();
        inf.setInput(z, 0, z.length);
        int bits = (ctype == 3) ? depth : ((depth == 16) ? 8 : depth);
        int ch = (ctype == 0) ? 1 : (ctype == 2) ? 3 : (ctype == 3) ? 1 : (ctype == 4) ? 2 : 4;
        int bpl = (w * bits * ch + 7) / 8; // 每行数据字节数
        int stride = bpl + 1;
        byte[] raw = new byte[stride * h];
        int got = 0;
        try {
            while (got < raw.length) {
                int n = inf.inflate(raw, got, raw.length - got);
                if (n == 0) {
                    if (inf.finished() || inf.needsDictionary() || inf.needsInput()) break;
                }
                got += n;
            }
        } catch (Throwable t) {
            System.out.println("IMG inflate partial: " + t + " got=" + got);
        }
        inf.end();
        if (got < raw.length) {
            System.out.println("IMG short raw " + got + "/" + raw.length + " (补齐)");
        }

        int unit = Math.max(1, (bits * ch) / 8); // 滤波单位字节
        int[] px = new int[w * h];
        byte[] prev = new byte[bpl];
        byte[] cur = new byte[bpl];
        for (int y = 0; y < h; y++) {
            int rowStart = y * stride;
            if (rowStart + 1 + bpl > got) {
                // 缺行：填透明
                for (int x = 0; x < w; x++) px[y * w + x] = 0;
                continue;
            }
            int ft = raw[rowStart] & 255;
            System.arraycopy(raw, rowStart + 1, cur, 0, bpl);
            if (ft == 1) { // Sub
                for (int i = unit; i < bpl; i++) cur[i] = (byte) ((cur[i] & 255) + (cur[i - unit] & 255));
            } else if (ft == 2) { // Up
                for (int i = 0; i < bpl; i++) cur[i] = (byte) ((cur[i] & 255) + (prev[i] & 255));
            } else if (ft == 3) { // Average
                for (int i = 0; i < bpl; i++) {
                    int a = i >= unit ? (cur[i - unit] & 255) : 0;
                    int b = prev[i] & 255;
                    cur[i] = (byte) ((cur[i] & 255) + ((a + b) >> 1));
                }
            } else if (ft == 4) { // Paeth
                for (int i = 0; i < bpl; i++) {
                    int a = i >= unit ? (cur[i - unit] & 255) : 0;
                    int b = prev[i] & 255;
                    int c = i >= unit ? (prev[i - unit] & 255) : 0;
                    int pp = a + b - c;
                    int pa = Math.abs(pp - a), pb = Math.abs(pp - b), pc = Math.abs(pp - c);
                    int pr = (pa <= pb && pa <= pc) ? a : (pb <= pc) ? b : c;
                    cur[i] = (byte) ((cur[i] & 255) + pr);
                }
            }
            System.arraycopy(cur, 0, prev, 0, bpl);
            // 展开像素
            for (int x = 0; x < w; x++) {
                int argb;
                if (ctype == 3) {
                    int idx = sampleBits(cur, x, depth);
                    if (idx >= (palette != null ? palette.length : 0)) idx = 0;
                    argb = palette != null ? palette[idx] : 0xFFFF00FF;
                    if (trns != null && idx < trns.length) {
                        argb = (trns[idx] << 24) | (argb & 0xFFFFFF);
                    }
                } else if (ctype == 0) {
                    int v = sampleBits(cur, x, depth) * 17;
                    argb = 0xFF000000 | (v << 16) | (v << 8) | v;
                    if (trns != null && trns[0] == -1) {
                        int t = sampleBits(cur, x, depth) * 17;
                        if (t == trns[1]) argb = 0;
                    }
                } else if (ctype == 2) {
                    int i = x * 3;
                    argb = 0xFF000000 | ((cur[i] & 255) << 16) | ((cur[i + 1] & 255) << 8) | (cur[i + 2] & 255);
                    if (trns != null && trns[0] == -2) {
                        int r = cur[i] & 255, g = cur[i + 1] & 255, b2 = cur[i + 2] & 255;
                        if (r == trns[1] && g == trns[2] && b2 == trns[3]) argb = 0;
                    }
                } else if (ctype == 4) {
                    int i = x * 2;
                    int v = cur[i] & 255;
                    argb = ((cur[i + 1] & 255) << 24) | (v << 16) | (v << 8) | v;
                } else {
                    int i = x * 4;
                    argb = ((cur[i + 3] & 255) << 24) | ((cur[i] & 255) << 16) | ((cur[i + 1] & 255) << 8) | (cur[i + 2] & 255);
                }
                px[y * w + x] = argb;
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int sampleBits(byte[] row, int x, int depth) {
        switch (depth) {
            case 8: return row[x] & 255;
            case 4: {
                int b = row[x >> 1] & 255;
                return (x & 1) == 0 ? (b >> 4) & 15 : b & 15;
            }
            case 2: {
                int b = row[x >> 2] & 255;
                int sh = 6 - (x & 3) * 2;
                return (b >> sh) & 3;
            }
            case 1: {
                int b = row[x >> 3] & 255;
                return (b >> (7 - (x & 7))) & 1;
            }
            case 16: return row[x * 2] & 255;
            default: return 0;
        }
    }

    public static Image createImage(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        byte[] d = bos.toByteArray();
        return createImage(d, 0, d.length);
    }

    public static Image createImage(String name) throws IOException {
        ClassLoader cl = javax.microedition.midlet.MIDlet.class.getClassLoader();
        InputStream in = cl.getResourceAsStream(name);
        if (in == null) {
            try {
                in = com.yg.dnfgunner.MainActivity.instance.getAssets().open(
                        name.startsWith("/") ? name.substring(1) : name);
            } catch (Throwable ignored) {
            }
        }
        if (in == null) throw new IOException("resource not found: " + name);
        Image img = createImage(in);
        String lower = name.toLowerCase();
        if (lower.contains("title")) img.isTitle = true;
        return img;
    }

    public static Image createImage(int w, int h) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        return new Image(b, w, h);
    }

    public static Image createImage(Image src) {
        return new Image(src.bmp.copy(src.bmp.getConfig(), true), src.lw, src.lh);
    }

    public Graphics getGraphics() {
        return new Graphics(new android.graphics.Canvas(bmp), bmp.getWidth(), bmp.getHeight());
    }

    public void getRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height) {
        bmp.getPixels(rgbData, offset, scanlength, x, y, width, height);
    }

    public static Image createRGBImage(int[] rgb, int width, int height, boolean processAlpha) {
        Bitmap b = Bitmap.createBitmap(rgb, width, height, Bitmap.Config.ARGB_8888);
        return new Image(b);
    }

    public Image scale(int w, int h) {
        Bitmap b = Bitmap.createScaledBitmap(bmp, Math.max(1, w * S), Math.max(1, h * S), true);
        return new Image(b, w, h);
    }
}
