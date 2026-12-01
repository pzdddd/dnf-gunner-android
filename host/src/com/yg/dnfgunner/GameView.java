package com.yg.dnfgunner;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.io.InputStream;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import org.json.JSONArray;
import org.json.JSONObject;

/** 游戏宿主视图：可编辑布局的虚拟摇杆与按键。 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    public static final int VW = 678;
    public static final int VH = 305;
    /** 内部渲染倍数：1=原版素材 / 4=4x素材超采样 */
    public static final int S = 4;

    public static volatile boolean paused = false;

    static Bitmap fb;
    static Canvas fbCanvas;
    static javax.microedition.lcdui.Graphics gameG;
    static int gW, gH;
    static javax.microedition.lcdui.Canvas gameCanvas;
    public static GameView instance;
    public static ClassLoader gameLoader;

    Thread renderThread;
    volatile boolean running;
    int scrW, scrH;

    Bitmap disp;
    Canvas dispCanvas;
    RectF dstRect = new RectF();
    Paint blitPaint = new Paint();
    Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** 0=竖屏不转 1=顺90° 2=180° 3=顺270° */
    static int rotMode = 0;
    /** 0=保持比例(有黑边,不变形) 1=拉伸铺满(满屏,会变形) 2=裁切铺满(不变形,少视野) */
    static int fillMode = 1;
    static boolean hudOn = false;
    static volatile String lastKey = "—";
    static volatile int touchCount = 0;

    public static int paintCount, txtLog, clipLog, imgLog, createLog, sheetDump, frameSep;
    public static boolean menuReached = false;  // 关闭开发期高频日志
    public static StringBuilder seq = new StringBuilder();

    int frameNo, autoShotTick;

    // ---- 渲染后处理：EPX 2x 平滑放大（不动素材） ----
    public static boolean epxOn = false;
    static int[] epxBuf;
    static int[] epxIn;
    static Bitmap epxBmp;

    /** EPX/Scale2x：像素画边缘平滑，纯整数运算 */
    static Bitmap epx2x(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        int ow = w * 2, oh = h * 2;
        if (epxIn == null || epxIn.length != w * h) epxIn = new int[w * h];
        if (epxBuf == null || epxBuf.length != ow * oh) epxBuf = new int[ow * oh];
        src.getPixels(epxIn, 0, w, 0, 0, w, h);
        for (int y = 0; y < h; y++) {
            int up = (y > 0) ? y - 1 : y;
            int dn = (y < h - 1) ? y + 1 : y;
            int rowO = (y * 2) * ow;
            int rowC = y * w, rowU = up * w, rowD = dn * w;
            for (int x = 0; x < w; x++) {
                int lf = (x > 0) ? x - 1 : x;
                int rt = (x < w - 1) ? x + 1 : x;
                int P = epxIn[rowC + x];
                int A = epxIn[rowU + x];
                int C = epxIn[rowD + x];
                int B = epxIn[rowC + rt];
                int D = epxIn[rowC + lf];
                int o = rowO + x * 2;
                epxBuf[o]          = (D == A && D != C && A != B) ? D : P;
                epxBuf[o + 1]      = (B == A && B != C && A != D) ? B : P;
                epxBuf[o + ow]     = (D == C && D != A && C != B) ? D : P;
                epxBuf[o + ow + 1] = (B == C && B != D && C != A) ? B : P;
            }
        }
        if (epxBmp == null || epxBmp.getWidth() != ow || epxBmp.getHeight() != oh) {
            epxBmp = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        }
        epxBmp.setPixels(epxBuf, 0, ow, 0, 0, ow, oh);
        return epxBmp;
    }
    Controls controls;

    public GameView(Context c) {
        super(c);
        getHolder().addCallback(this);
        setFocusable(true);
        setFocusableInTouchMode(true);
        instance = this;
        controls = new Controls(c);
    }

    // ---------- 装载 ----------
    public static void loadAndStart(GameView v) throws Exception {
        Class<?> cls = Class.forName("DFGunner");
        ResUtil.gameClass = cls;
        gameLoader = cls.getClassLoader();
        Constructor<?> ctor = cls.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object midlet = ctor.newInstance();
        try {
            Method m = cls.getMethod("startApp");
            m.setAccessible(true);
            m.invoke(midlet);
        } catch (Exception ignored) {
        }
    }

    public static void onCanvasSet(javax.microedition.lcdui.Canvas c) {
        gameCanvas = c;
        ensureFb(c);
    }

    static synchronized void ensureFb(javax.microedition.lcdui.Canvas c) {
        int w = (c != null ? c.getWidth() : VW) * S;
        int h = (c != null ? c.getHeight() : VH) * S;
        if (fb == null || fb.getWidth() != w || fb.getHeight() != h) {
            Bitmap old = fb;
            fb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            fbCanvas = new Canvas(fb);
            gameG = null;
            if (old != null) fbCanvas.drawBitmap(old, 0, 0, null);
        }
    }

    // ---------- 反射探针 ----------
    static java.lang.reflect.Field findField(Class<?> c, String name, Class<?> type) {
        try {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getName().equals(name) && f.getType() == type) {
                    f.setAccessible(true);
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static String probe() {
        StringBuilder sb = new StringBuilder();
        try {
            ClassLoader cl = gameLoader;
            if (cl == null) return "no-loader";
            Class<?> fc = Class.forName("f", false, cl);
            sb.append("queue=").append(val(fc, "h", null));
        } catch (Throwable t) {
            sb.append("f-err");
        }
        try {
            Object cv = gameCanvas;
            if (cv == null) {
                sb.append(" canvas=null");
            } else {
                sb.append(" state=").append(val(cv.getClass(), "aJ", cv));
            }
        } catch (Throwable t) {
            sb.append(" ak-err");
        }
        return sb.toString();
    }

    static String val(Class<?> c, String name, Object inst) {
        java.lang.reflect.Field fl = findField(c, name, int.class);
        try {
            return fl == null ? "?" : String.valueOf(inst == null ? fl.getInt(null) : fl.getInt(inst));
        } catch (Throwable t) {
            return "?";
        }
    }

    static java.lang.reflect.Field cuField;
    static Class<?> cuOwner;
    /** 城镇里点过菜单按钮后，需要显示 * 和 # */
    static boolean townMenuOpened = false;

    /** 城镇时 ak.cu == 44，副本时 ak.cu == 36（或 18） */
    static boolean isInTown() {
        Object cv = gameCanvas;
        if (cv == null) return false;
        try {
            Class<?> cl = cv.getClass();
            if (cuOwner != cl) {
                cuOwner = cl;
                cuField = findField(cl, "cu", int.class);
            }
            return cuField != null && cuField.getInt(cv) == 44;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ---------- 标题界面判定 ----------
    static java.lang.reflect.Field titleField;
    static Class<?> titleOwner;

    /** ak.b（类型 u）非空 = 正在显示标题/加载图 */
    static boolean isOnTitleScreen() {
        Object cv = gameCanvas;
        if (cv == null) return false;
        try {
            Class<?> cl = cv.getClass();
            if (titleOwner != cl) {
                titleOwner = cl;
                titleField = null;
                for (java.lang.reflect.Field f : cl.getDeclaredFields()) {
                    String tn = f.getType().getName();
                    if ("b".equals(f.getName())
                            && ("u".equals(tn) || tn.endsWith(".u"))) {
                        f.setAccessible(true);
                        titleField = f;
                        break;
                    }
                }
            }
            return titleField != null && titleField.get(cv) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    static java.lang.reflect.Field stateField;
    static Class<?> stateOwner;

    /** 进菜单前的界面：标题图显示中，或游戏状态 0~2（开场/intro 序列） */
    static boolean isPreMenuScreen() {
        if (isOnTitleScreen()) return true;
        Object cv = gameCanvas;
        if (cv == null) return false;
        try {
            Class<?> cl = cv.getClass();
            if (stateOwner != cl) {
                stateOwner = cl;
                stateField = findField(cl, "aJ", int.class);
            }
            if (stateField == null) return false;
            int st = stateField.getInt(cv);
            return st >= 0 && st <= 2;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean isCombatOnlyBtn(Spec s) {
        if (s == null || s.id == null) return false;
        return "k1".equals(s.id) || "k3".equals(s.id) || "k7".equals(s.id)
                || "k9".equals(s.id) || "k0".equals(s.id)
                || "kstar".equals(s.id) || "khash".equals(s.id);
    }

    // ---------- 生命周期 ----------
    @Override
    public void surfaceCreated(SurfaceHolder h) {
        running = true;
        renderThread = new Thread(this, "j2me-render");
        renderThread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder h, int format, int w, int hh) {
        scrW = w;
        scrH = hh;
        disp = null;
        controls.layout(w, hh);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder h) {
        running = false;
    }

    void computeDst() {
        boolean side = (rotMode == 1 || rotMode == 3);
        float gw = side ? VH : VW;
        float gh = side ? VW : VH;
        if (fillMode == 1) {
            dstRect.set(0, 0, scrW, scrH);      // 拉伸铺满（变形）
            return;
        }
        // 0=保持比例取较小值（留黑边）  2=裁切铺满取较大值（超出被裁，不变形）
        float s = (fillMode == 2)
                ? Math.max(scrW / gw, scrH / gh)
                : Math.min(scrW / gw, scrH / gh);
        float dw = gw * s, dh = gh * s;
        float left = (scrW - dw) / 2f, top = (scrH - dh) / 2f;
        dstRect.set(left, top, left + dw, top + dh);
    }

    @Override
    public void run() {
        while (running) {
            if (paused) {
                try { Thread.sleep(40); } catch (InterruptedException e) { return; }
                continue;
            }
            SurfaceHolder h = getHolder();
            Canvas c = null;
            try {
                c = h.lockCanvas();
                if (c != null) {
                    c.drawColor(0xFF14161C);
                    computeDst();
                    synchronized (GameView.class) {
                        Bitmap b = fb;
                        if (b != null) {
                            if (epxOn) {
                                try { b = epx2x(b); } catch (Throwable ignored) {}
                            }
                            blit(c, b);
                        }
                    }
                    controls.draw(c);
                    GameplayD.drawOverlay(c, dstRect, scrW, scrH, controls.editing);
                    if (hudOn) drawHud(c);
                }
            } catch (Throwable t) {
                Dbg.crash("render loop", t);
            } finally {
                if (c != null) {
                    try { h.unlockCanvasAndPost(c); } catch (Throwable ignored) {}
                }
            }
            frameNo++;
            try { Thread.sleep(12); } catch (InterruptedException e) { return; }
        }
    }

    // 默认关闭额外放大叠加，直接使用游戏原生 4x 超采样 HUD：
    // 字体大小与村子NPC名一致、不裁剪「村子」标题、完整显示整个副本小地图与当前位置
    static boolean hudZoomOn = false;
    static final float HUD_ZOOM = 1.15f;
    Paint hudBoxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    void drawZoomedGameHud(Canvas c, Bitmap b) {
        if (!hudZoomOn || rotMode != 0 || b == null) return;
        int bw = b.getWidth(), bh = b.getHeight();
        if (bw < 200 * S || bh < 100 * S) return;
        float sx = dstRect.width() / (float) bw;
        float sy = dstRect.height() / (float) bh;

        // 1. 左上角人物血条/蓝条/经验栏（检测到红/蓝血条像素才放大，村子无血条不画框）
        boolean hasHpBar = false;
        int scanY0 = 9 * S, scanY1 = 23 * S;
        for (int yy = scanY0; yy <= scanY1 && !hasHpBar; yy += S) {
            for (int xx = 28 * S; xx <= 64 * S; xx += 4 * S) {
                int px = b.getPixel(xx, yy);
                int r = (px >> 16) & 255, g = (px >> 8) & 255, bl = px & 255;
                if ((r > 175 && g < 85 && bl < 85) || (bl > 175 && r < 85)) {
                    hasHpBar = true;
                    break;
                }
            }
        }
        if (hasHpBar) {
            int srcW = Math.min(bw, 82 * S);
            int srcH = Math.min(bh, 32 * S);
            Rect src = new Rect(0, 0, srcW, srcH);
            RectF dst = new RectF(dstRect.left, dstRect.top,
                    dstRect.left + srcW * sx * HUD_ZOOM,
                    dstRect.top + srcH * sy * HUD_ZOOM);
            c.drawBitmap(b, src, dst, blitPaint);
            hudBoxPaint.setStyle(Paint.Style.STROKE);
            hudBoxPaint.setStrokeWidth(2f);
            hudBoxPaint.setColor(0x99C8A45D);
            c.drawRect(dst, hudBoxPaint);
        }

        // 2. 右上角地图名与副本小地图（扩大取图范围，确保地图名和全部房间完整显示）
        int p1 = b.getPixel(bw - 6 * S, 12 * S);
        int p2 = b.getPixel(bw - 24 * S, 12 * S);
        boolean hasTitleBox = (((p1 >> 16) & 255) < 25 && ((p1 >> 8) & 255) < 25 && (p1 & 255) < 25)
                && (((p2 >> 16) & 255) < 25 && ((p2 >> 8) & 255) < 25 && (p2 & 255) < 25);
        if (hasTitleBox) {
            boolean inDungeon = !isInTown();
            int srcW = Math.min(bw, (inDungeon ? 96 : 72) * S);
            int srcH = Math.min(bh, (inDungeon ? 92 : 28) * S);
            Rect src = new Rect(bw - srcW, 0, bw, srcH);
            float dw = srcW * sx * HUD_ZOOM;
            float dh = srcH * sy * HUD_ZOOM;
            RectF dst = new RectF(dstRect.right - dw, dstRect.top, dstRect.right, dstRect.top + dh);
            c.drawBitmap(b, src, dst, blitPaint);
            hudBoxPaint.setStyle(Paint.Style.STROKE);
            hudBoxPaint.setStrokeWidth(2f);
            hudBoxPaint.setColor(0x99C8A45D);
            c.drawRect(dst, hudBoxPaint);
        }
    }

    void blit(Canvas c, Bitmap b) {
        int sw = b.getWidth(), sh = b.getHeight();
        if (rotMode == 0) {
            c.drawBitmap(b, null, dstRect, blitPaint);
            drawZoomedGameHud(c, b);
            return;
        }
        boolean swap = (rotMode == 1 || rotMode == 3);
        int ow = swap ? sh : sw;
        int oh = swap ? sw : sh;
        if (disp == null || disp.getWidth() != ow || disp.getHeight() != oh) {
            disp = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
            dispCanvas = new Canvas(disp);
        }
        dispCanvas.drawColor(Color.BLACK);
        android.graphics.Matrix m = new android.graphics.Matrix();
        if (rotMode == 1) {
            m.setRotate(90f);
            m.postTranslate(sh, 0f);
        } else if (rotMode == 2) {
            m.setRotate(180f);
            m.postTranslate(sw, sh);
        } else {
            m.setRotate(270f);
            m.postTranslate(0f, sw);
        }
        dispCanvas.drawBitmap(b, m, blitPaint);
        c.drawBitmap(disp, null, dstRect, blitPaint);
    }

    void drawHud(Canvas c) {
        hudPaint.setColor(0xCC00FF88);
        hudPaint.setTextSize(Math.max(18f, scrH * 0.020f));
        hudPaint.setFakeBoldText(true);
        c.drawText("屏" + scrW + "x" + scrH + " fb" + (fb == null ? "?" : fb.getWidth() + "x" + fb.getHeight())
                + " | " + probe() + " | 键" + lastKey, 10, hudPaint.getTextSize() + 8, hudPaint);
    }

    public static synchronized void paintGame() {
        javax.microedition.lcdui.Canvas c = gameCanvas;
        if (c != null && fb != null) {
            try {
                if (gameG == null || gW != fb.getWidth() || gH != fb.getHeight()) {
                    gameG = new javax.microedition.lcdui.Graphics(fbCanvas, VW, VH);
                    gW = fb.getWidth();
                    gH = fb.getHeight();
                }
                gameG.resetClip(VW, VH);
                c.paint(gameG);
                paintCount++;
                GameplayD.tick(c);
            } catch (Throwable t) {
                Dbg.crash("paint " + c.getClass().getName(), t);
            }
        }
    }

    // ---------- 输入 ----------
    public static void dispatchKey(int code, boolean down) {
        javax.microedition.lcdui.Canvas c = gameCanvas;
        if (c == null) return;
        lastKey = (down ? "↓" : "↑") + code;
        try {
            GameplayD.onBeforeKeyDispatch(code, down);
            if (down) c.keyPressed(code);
            else c.keyReleased(code);
        } catch (Throwable t) {
            Dbg.crash("dispatchKey " + code, t);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        controls.touch(ev);
        return true;
    }

    public static void saveShotTo(String name) {
        Bitmap b = fb;
        if (b == null) return;
        File dir = new File("/sdcard/Download/DSH-Go");
        if (!dir.exists()) dir.mkdirs();
        if (!dir.canWrite() && MainActivity.instance != null) {
            File ext = MainActivity.instance.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES);
            dir = (ext != null) ? ext : MainActivity.instance.getFilesDir();
            if (!dir.exists()) dir.mkdirs();
        }
        try {
            FileOutputStream o = new FileOutputStream(new File(dir, name));
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.close();
        } catch (Throwable t) {
            Dbg.crash("autoShot", t);
        }
    }

    // ---------- 可配置控件 ----------
    static final String PREF = "dnf_ctrl_cfg";
    static final String KEY = "specs_v4";

    static class Spec {
        String id = "";
        String label = "";
        int code;
        int kind;      // 0=按键 1=摇杆 2=转屏 3=HUD 4=截屏 5=设置
        int dir;       // 1上 2下 3左 4右（方向键用三角绘制）
        float vx, vy;
        float vr;
        boolean vis = true;
    }

    static Spec mk(String id, String label, int code, int kind, float vx, float vy, float vr) {
        Spec s = new Spec();
        s.id = id; s.label = label; s.code = code; s.kind = kind;
        s.vx = vx; s.vy = vy; s.vr = vr;
        return s;
    }

    static Spec mkd(String id, String label, int code, int dir, float vx, float vy, float vr) {
        Spec s = mk(id, label, code, 0, vx, vy, vr);
        s.dir = dir;
        s.vis = false;   // 默认收起，用「样式」切换
        return s;
    }

    static ArrayList<Spec> defaultSpecs() {
        ArrayList<Spec> l = new ArrayList<Spec>();
        l.add(mk("joy", "摇杆", 0, 1, .135f, .620f, .150f));
        l.add(mkd("d_up", "▲", -1, 1, .135f, .500f, .048f));
        l.add(mkd("d_down", "▼", -2, 2, .135f, .740f, .048f));
        l.add(mkd("d_left", "◀", -3, 3, .052f, .620f, .048f));
        l.add(mkd("d_right", "▶", -4, 4, .218f, .620f, .048f));
        l.add(mk("k1", "左跳", 49, 0, .755f, .260f, .045f));
        l.add(mk("k3", "右跳", 51, 0, .951f, .260f, .045f));
        l.add(mk("k5", "5", 53, 0, .853f, .350f, .048f));
        l.add(mk("k7", "7", 55, 0, .755f, .440f, .046f));
        l.add(mk("k9", "9", 57, 0, .951f, .440f, .046f));
        l.add(mk("kstar", "*", 42, 0, .755f, .610f, .046f));
        l.add(mk("k0", "切换", 48, 0, .853f, .610f, .045f));
        l.add(mk("khash", "#", 35, 0, .951f, .610f, .046f));
        l.add(mk("confirm", "确认", -5, 0, .945f, .780f, .070f));
        l.add(mk("menu", "菜单", -6, 0, .055f, .225f, .044f));
        l.add(mk("back", "返回", -7, 0, .820f, .120f, .044f));
        l.add(mk("gear", "设置", 0, 5, .055f, .920f, .042f));
        return l;
    }

    static ArrayList<Spec> loadSpecs(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            String s = sp.getString(KEY, null);
            if (s == null) return defaultSpecs();
            JSONArray arr = new JSONArray(s);
            ArrayList<Spec> l = new ArrayList<Spec>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Spec sp2 = new Spec();
                sp2.id = o.getString("id");
                sp2.label = o.getString("label");
                sp2.code = o.getInt("code");
                sp2.kind = o.getInt("kind");
                sp2.dir = o.optInt("dir", 0);
                sp2.vx = (float) o.getDouble("vx");
                sp2.vy = (float) o.getDouble("vy");
                sp2.vr = (float) o.getDouble("vr");
                sp2.vis = o.getBoolean("vis");
                l.add(sp2);
            }
            return l.size() == 0 ? defaultSpecs() : l;
        } catch (Throwable t) {
            return defaultSpecs();
        }
    }

    static void saveSpecs(Context c, ArrayList<Spec> l) {
        try {
            JSONArray arr = new JSONArray();
            for (Spec s : l) {
                JSONObject o = new JSONObject();
                o.put("id", s.id);
                o.put("label", s.label);
                o.put("code", s.code);
                o.put("kind", s.kind);
                o.put("dir", s.dir);
                o.put("vx", (double) s.vx);
                o.put("vy", (double) s.vy);
                o.put("vr", (double) s.vr);
                o.put("vis", s.vis);
                arr.put(o);
            }
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    class Controls {
        final Context ctx;
        ArrayList<Spec> specs;
        boolean editing = false;
        Spec sel;

        float joyCx, joyCy, joyR, knobDx, knobDy;
        int curDir = 0;
        float base;

        SparseArray<Integer> pidJoy = new SparseArray<Integer>();
        SparseArray<Spec> pidBtn = new SparseArray<Spec>();
        boolean editDragging;
        float grabDx, grabDy;
        // 设置按钮按住拖动支持
        int gearPid = -1;
        Spec gearSpec = null;
        float gearDownX, gearDownY, gearGrabDx, gearGrabDy;
        boolean gearMoved = false;

        final String[] TOOL = {"−", "+", "隐藏", "样式", "铺满", "重置", "完成"};
        final float[] TOOLX = {.072f, .196f, .320f, .444f, .568f, .692f, .840f};
        final String[] TOOL2 = {"转屏", "HUD", "截屏", "平滑"};
        final float[] TOOL2X = {.260f, .420f, .580f, .740f};

        Controls(Context c) {
            ctx = c;
            specs = loadSpecs(c);
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            rotMode = sp.getInt("rot_v3", 0);
            fillMode = sp.getInt("fill_v6", 1);
            hudOn = sp.getBoolean("hud_v2", false);
        }

        void layout(int w, int h) {
            base = Math.min(w, h);
            applyJoy();
        }

        Spec joy() {
            for (Spec s : specs) if (s.kind == 1) return s;
            return null;
        }

        void applyJoy() {
            Spec j = joy();
            if (j != null) {
                joyCx = j.vx * scrW;
                joyCy = j.vy * scrH;
                joyR = j.vr * base;
            }
        }

        float sx(Spec s) { return s.vx * scrW; }
        float sy(Spec s) { return s.vy * scrH; }
        float sr(Spec s) { return s.vr * base; }

        /** 轻微震动反馈 */
        void buzz() {
            try {
                android.os.Vibrator v = (android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(android.os.VibrationEffect.createOneShot(14, 70));
                } else {
                    v.vibrate(14);
                }
            } catch (Throwable ignored) {
            }
        }

        void touch(MotionEvent ev) {
            int act = ev.getActionMasked();
            int idx = ev.getActionIndex();
            int pid = ev.getPointerId(idx);
            // 菜单之前：不响应虚拟按键，点任意处 = 按 # 键跳过
            if (!editing && isPreMenuScreen()) {
                if (act == MotionEvent.ACTION_DOWN) {
                    dispatchKey(35, true);
                } else if (act == MotionEvent.ACTION_UP
                        || act == MotionEvent.ACTION_POINTER_UP) {
                    dispatchKey(35, false);
                }
                return;
            }
            switch (act) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    touchCount++;
                    if (editing) editDown(pid, ev.getX(idx), ev.getY(idx));
                    else playDown(pid, ev.getX(idx), ev.getY(idx));
                    break;
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < ev.getPointerCount(); i++) {
                        int p2 = ev.getPointerId(i);
                        if (editing) editMove(p2, ev.getX(i), ev.getY(i));
                        else playMove(p2, ev.getX(i), ev.getY(i));
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    if (editing) editUp(pid);
                    else playUp(pid);
                    break;
                case MotionEvent.ACTION_CANCEL:
                    for (int i = 0; i < ev.getPointerCount(); i++) {
                        if (editing) editUp(ev.getPointerId(i));
                        else playUp(ev.getPointerId(i));
                    }
                    break;
            }
        }

        // ---------- 编辑 ----------
        void editDown(int pid, float x, float y) {
            float tr = base * 0.050f;
            for (int i = 0; i < TOOL.length; i++) {
                if (dist(x, y, TOOLX[i] * scrW, 0.940f * scrH) <= tr * 1.3f) {
                    buzz();
                    toolAction(i);
                    return;
                }
            }
            for (int i = 0; i < TOOL2.length; i++) {
                if (dist(x, y, TOOL2X[i] * scrW, 0.835f * scrH) <= tr * 1.3f) {
                    buzz();
                    int[] kinds = {2, 3, 4, 7};
                    doFunc(kinds[i]);
                    return;
                }
            }
            Spec best = null;
            float bd = 1e9f;
            for (Spec s : specs) {
                if (s.kind >= 2 && s.kind != 5) continue;
                float d = dist(x, y, sx(s), sy(s));
                if (d <= Math.max(sr(s) * 1.4f, base * 0.03f) && d < bd) {
                    bd = d;
                    best = s;
                }
            }
            if (best != null) {
                sel = best;
                editDragging = true;
                grabDx = sx(best) - x;
                grabDy = sy(best) - y;
                buzz();
            }
        }

        void editMove(int pid, float x, float y) {
            if (!editDragging || sel == null) return;
            sel.vx = clampF((x + grabDx) / scrW, 0.02f, 0.98f);
            sel.vy = clampF((y + grabDy) / scrH, 0.02f, 0.98f);
            if (sel.kind == 1) applyJoy();
        }

        void editUp(int pid) {
            editDragging = false;
        }

        void toolAction(int i) {
            if (i == 0 || i == 1) {
                if (sel == null) return;
                sel.vr = clampF(sel.vr * (i == 0 ? 0.88f : 1.14f), 0.018f, 0.30f);
                if (sel.kind == 1) applyJoy();
            } else if (i == 2) {
                if (sel == null) return;
                sel.vis = !sel.vis;
            } else if (i == 3) {
                togglePadStyle();
            } else if (i == 4) {
                fillMode = (fillMode + 1) % 3;
                ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                        .putInt("fill_v6", fillMode).apply();
                lastKey = new String[]{"保持比例", "拉伸铺满", "裁切铺满"}[fillMode];
            } else if (i == 5) {
                specs = defaultSpecs();
                sel = null;
                saveSpecs(ctx, specs);
                applyJoy();
            } else if (i == 6) {
                editing = false;
                sel = null;
                saveSpecs(ctx, specs);
                applyJoy();
            }
        }

        /** 摇杆 ⇄ 四向按钮：两组互斥显示，方向键各自独立可编辑 */
        void togglePadStyle() {
            Spec j = joy();
            if (j == null) return;
            boolean useDpad = j.vis;      // 当前是摇杆 → 切到四向按钮
            j.vis = !useDpad;
            for (Spec s : specs) {
                if (s.dir >= 1 && s.dir <= 4) s.vis = useDpad;
            }
            lastKey = useDpad ? "四向按钮" : "摇杆";
            saveSpecs(ctx, specs);
        }

        // ---------- 游戏 ----------
        void playDown(int pid, float x, float y) {
            Spec j = joy();
            if (j != null && j.vis && dist(x, y, joyCx, joyCy) <= joyR * 1.30f) {
                pidJoy.put(pid, 0);
                knobDx = clampF(x - joyCx, joyR);
                knobDy = clampF(y - joyCy, joyR);
                updateDir();
                return;
            }
            Spec best = null;
            float bd = 1e9f;
            boolean town = isInTown();
            for (Spec s : specs) {
                if (!s.vis || s.kind == 1) continue;
                if (town && isCombatOnlyBtn(s)) {
                    // 与绘制保持一致：城镇菜单打开后 * 和 # 可点
                    boolean keep = townMenuOpened
                            && ("kstar".equals(s.id) || "khash".equals(s.id));
                    if (!keep) continue;
                }
                float d = dist(x, y, sx(s), sy(s));
                if (d <= sr(s) * 1.25f && d < bd) {
                    bd = d;
                    best = s;
                }
            }
            if (best == null) return;
            buzz();
            if (best.kind == 5) {
                gearPid = pid;
                gearSpec = best;
                gearDownX = x;
                gearDownY = y;
                gearGrabDx = sx(best) - x;
                gearGrabDy = sy(best) - y;
                gearMoved = false;
                return;
            }
            if (best.kind >= 2) {
                doFunc(best.kind);
                return;
            }
            pidBtn.put(pid, best);
            // 城镇里点菜单(-6)后需要显示 * 和 #
            if (best.code == -6 && isInTown()) townMenuOpened = true;
            dispatchKey(best.code, true);
        }

        void doFunc(int kind) {
            switch (kind) {
                case 2:
                    rotMode = (rotMode + 1) % 4;
                    ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                            .putInt("rot_v3", rotMode).apply();
                    lastKey = new String[]{"竖屏", "顺90度", "180度", "顺270度"}[rotMode];
                    break;
                case 3:
                    hudOn = !hudOn;
                    ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                            .putBoolean("hud_v2", hudOn).apply();
                    break;
                case 7:
                    epxOn = !epxOn;
                    lastKey = epxOn ? "平滑开" : "平滑关";
                    break;
                case 6:
                    fillMode = (fillMode + 1) % 3;
                    ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                            .putInt("fill_v6", fillMode).apply();
                    lastKey = new String[]{"保持比例", "拉伸铺满", "裁切铺满"}[fillMode];
                    break;
                case 4:
                    saveShotTo("shot_manual.png");
                    lastKey = "已截图";
                    break;
                case 5:
                    editing = true;
                    sel = null;
                    lastKey = "进入设置";
                    break;
            }
        }

        void playMove(int pid, float x, float y) {
            if (pid == gearPid && gearSpec != null) {
                if (!gearMoved && dist(x, y, gearDownX, gearDownY) > Math.max(16f, base * 0.018f)) {
                    gearMoved = true;
                }
                if (gearMoved) {
                    gearSpec.vx = clampF((x + gearGrabDx) / scrW, 0.03f, 0.97f);
                    gearSpec.vy = clampF((y + gearGrabDy) / scrH, 0.04f, 0.96f);
                }
                return;
            }
            if (pidJoy.get(pid) != null) {
                knobDx = clampF(x - joyCx, joyR);
                knobDy = clampF(y - joyCy, joyR);
                updateDir();
            }
        }

        void playUp(int pid) {
            if (pid == gearPid && gearSpec != null) {
                boolean wasDrag = gearMoved;
                gearPid = -1;
                gearSpec = null;
                gearMoved = false;
                if (wasDrag) {
                    saveSpecs(ctx, specs);
                    lastKey = "设置已移动";
                } else {
                    doFunc(5);
                }
                return;
            }
            if (pidJoy.get(pid) != null) {
                pidJoy.delete(pid);
                knobDx = knobDy = 0;
                setDir(0);
                return;
            }
            Spec s = pidBtn.get(pid);
            if (s != null) {
                pidBtn.delete(pid);
                dispatchKey(s.code, false);
            }
        }

        void updateDir() {
            float len = (float) Math.sqrt(knobDx * knobDx + knobDy * knobDy);
            if (len < joyR * 0.30f) { setDir(0); return; }
            int d;
            if (Math.abs(knobDx) > Math.abs(knobDy)) d = knobDx > 0 ? 4 : 3;
            else d = knobDy > 0 ? 2 : 1;
            setDir(d);
        }

        void setDir(int d) {
            if (curDir == d) return;
            if (curDir != 0) dispatchKey(dirCode(curDir), false);
            curDir = d;
            if (d != 0) {
                dispatchKey(dirCode(d), true);
                buzz();
            }
        }

        int dirCode(int d) {
            switch (d) {
                case 1: return -1;
                case 2: return -2;
                case 3: return -3;
                default: return -4;
            }
        }

        float clampF(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

        float clampF(float v, float r) { return Math.max(-r, Math.min(r, v)); }

        float dist(float x, float y, float cx, float cy) {
            return (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
        }

        // ---------- 绘制 ----------
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint iconPaint = new Paint();
        HashMap<String, Bitmap> btnIcons = new HashMap<String, Bitmap>();
        boolean iconsLoaded = false;

        void ensureIcons() {
            if (iconsLoaded) return;
            iconsLoaded = true;
            String[] ids = {"d_up", "d_down", "d_left", "d_right", "confirm", "menu", "back",
                    "k1", "k3", "k5", "k7", "k9", "kstar", "k0", "khash"};
            for (String id : ids) {
                try {
                    InputStream in = ctx.getAssets().open("btn/btn_" + id + ".png");
                    Bitmap bm = BitmapFactory.decodeStream(in);
                    in.close();
                    if (bm != null) btnIcons.put(id, bm);
                } catch (Throwable ignored) {
                }
            }
        }

        boolean isPressed(Spec s) {
            for (int i = 0; i < pidBtn.size(); i++) {
                if (pidBtn.valueAt(i) == s) return true;
            }
            return false;
        }

        void draw(Canvas c) {
            // 菜单之前的界面（标题/开场/intro）不显示任何虚拟按键
            if (!editing && isPreMenuScreen()) return;
            boolean town = !editing && isInTown();
            if (!town) townMenuOpened = false;   // 离开城镇自动复位
            for (Spec s : specs) {
                if (!s.vis && !editing) continue;
                if (town && isCombatOnlyBtn(s)) {
                    // 城镇里点过菜单后，* 和 # 要显示出来
                    boolean keep = townMenuOpened
                            && ("kstar".equals(s.id) || "khash".equals(s.id));
                    if (!keep) continue;
                }
                if (editing && s.kind >= 2 && s.kind != 5) continue;
                if (s.kind == 1) drawJoy(c, s);
                else drawSpec(c, s);
            }
            if (editing) drawEditUi(c);
        }

        void drawJoy(Canvas c, Spec s) {
            float r = sr(s), cx = sx(s), cy = sy(s);
            p.setStyle(Paint.Style.FILL);
            p.setColor(s.vis ? 0x2A000000 : 0x18000000);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, r * 0.028f));
            p.setColor(s.vis ? 0x70FFFFFF : 0x28FFFFFF);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(curDir != 0 ? 0x8866CCFF : 0x48FFFFFF);
            c.drawCircle(cx + knobDx, cy + knobDy, r * 0.42f, p);
            if (s == sel) ring(c, cx, cy, r + base * 0.012f);
        }

        void drawSpec(Canvas c, Spec s) {
            ensureIcons();
            float r = sr(s), x = sx(s), y = sy(s);
            boolean dim = !s.vis;
            Bitmap ico = btnIcons.get(s.id);
            if (ico != null) {
                boolean down = isPressed(s);
                float dr = down ? r * 0.92f : r;
                iconPaint.setAlpha(dim ? 85 : (down ? 255 : 230));
                c.drawBitmap(ico, null, new RectF(x - dr, y - dr, x + dr, y + dr), iconPaint);
                if (down) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(3f, r * 0.08f));
                    p.setColor(0xCCFFD24D);
                    c.drawCircle(x, y, dr, p);
                }
                // 底部复古暗金标签牌（左跳/右跳/1技能~4技能/切换）
                if (s.id.startsWith("k")) {
                    float bw2 = Math.max(r * 0.72f, 28f);
                    float bh2 = Math.max(r * 0.24f, 12f);
                    float by2 = y + r * 0.78f;
                    RectF tagR = new RectF(x - bw2, by2 - bh2, x + bw2, by2 + bh2);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(dim ? 0x551A1410 : 0xE61A1410);
                    c.drawRoundRect(tagR, bh2, bh2, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(Math.max(1.5f, bh2 * 0.14f));
                    p.setColor(dim ? 0x55C8A45D : 0xEED4AF5A);
                    c.drawRoundRect(tagR, bh2, bh2, p);
                    tp.setTextAlign(Paint.Align.CENTER);
                    tp.setTextSize(bh2 * 1.32f);
                    tp.setColor(dim ? 0x66FFFFFF : 0xFFF8E6B0);
                    tp.setFakeBoldText(true);
                    c.drawText(s.label, x, by2 + bh2 * 0.46f, tp);
                }
                if (s == sel) ring(c, x, y, r + base * 0.012f);
                return;
            }
            int col;
            if (s.kind == 5) col = 0x6644DDFF;
            else if (s.kind >= 2) col = 0x5533AADD;
            else if (s.dir > 0) col = 0x66000000;
            else if (s.code == -5) col = 0x66FF9F43;
            else col = 0x44000000;
            if (dim) col &= 0x30FFFFFF;
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, r * 0.07f));
            p.setColor(dim ? 0x38FFFFFF : 0x99FFFFFF);
            c.drawCircle(x, y, r, p);

            if (s.dir > 0) {
                drawTriangle(c, x, y, r * 0.52f, s.dir, !dim);
            } else {
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(s.label.length() > 1 ? r * 0.72f : r * 1.0f);
                tp.setColor(dim ? 0x60FFFFFF : 0xF0FFFFFF);
                tp.setFakeBoldText(true);
                c.drawText(s.label, x, y + r * 0.34f, tp);
            }
            if (s == sel) ring(c, x, y, r + base * 0.012f);
        }

        void drawTriangle(Canvas c, float ax, float ay, float sz, int d, boolean vis) {
            android.graphics.Path path = new android.graphics.Path();
            if (d == 1) {
                path.moveTo(ax, ay - sz);
                path.lineTo(ax - sz, ay + sz);
                path.lineTo(ax + sz, ay + sz);
            } else if (d == 2) {
                path.moveTo(ax, ay + sz);
                path.lineTo(ax - sz, ay - sz);
                path.lineTo(ax + sz, ay - sz);
            } else if (d == 3) {
                path.moveTo(ax - sz, ay);
                path.lineTo(ax + sz, ay - sz);
                path.lineTo(ax + sz, ay + sz);
            } else {
                path.moveTo(ax + sz, ay);
                path.lineTo(ax - sz, ay - sz);
                path.lineTo(ax - sz, ay + sz);
            }
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(vis ? 0xE0FFFFFF : 0x50FFFFFF);
            c.drawPath(path, p);
        }

        void ring(Canvas c, float x, float y, float r) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(3f, base * 0.008f));
            p.setColor(0xFFFFD24D);
            c.drawCircle(x, y, r, p);
        }

        void drawEditUi(Canvas c) {
            tp.setTextAlign(Paint.Align.LEFT);
            tp.setTextSize(Math.max(16f, base * 0.026f));
            tp.setColor(0xFFFFD24D);
            tp.setFakeBoldText(true);
            String hint = (sel == null) ? "设置：点选控件 → 拖动移动；底部调节"
                    : ("已选：" + sel.label + "（拖我移动）");
            c.drawText(hint, base * 0.03f, base * 0.045f, tp);
            if (sel != null) {
                tp.setColor(0xCCFFFFFF);
                tp.setTextSize(Math.max(14f, base * 0.022f));
                c.drawText(String.format("大小 %.2f  位置 %.2f,%.2f  显示 %s",
                        sel.vr, sel.vx, sel.vy, sel.vis ? "是" : "否"),
                        base * 0.03f, base * 0.085f, tp);
            }
            float tr = base * 0.050f;
            for (int i = 0; i < TOOL.length; i++) {
                float tx = TOOLX[i] * scrW, ty = 0.940f * scrH;
                p.setStyle(Paint.Style.FILL);
                p.setColor(i == 6 ? 0xCC3DDC84 : 0xCC333338);
                c.drawCircle(tx, ty, tr, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, tr * 0.08f));
                p.setColor(0xCCFFFFFF);
                c.drawCircle(tx, ty, tr, p);
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(tr * (TOOL[i].length() > 1 ? 0.66f : 1.1f));
                tp.setColor(0xFFFFFFFF);
                tp.setFakeBoldText(true);
                c.drawText(TOOL[i], tx, ty + tr * 0.36f, tp);
            }
            for (int i = 0; i < TOOL2.length; i++) {
                float tx = TOOL2X[i] * scrW, ty = 0.835f * scrH;
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xCC2A3A4A);
                c.drawCircle(tx, ty, tr * 0.92f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, tr * 0.08f));
                p.setColor(0xCCD4AF5A);
                c.drawCircle(tx, ty, tr * 0.92f, p);
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setTextSize(tr * 0.62f);
                tp.setColor(0xFFF8E6B0);
                tp.setFakeBoldText(true);
                c.drawText(TOOL2[i], tx, ty + tr * 0.28f, tp);
            }
        }
    }
}
