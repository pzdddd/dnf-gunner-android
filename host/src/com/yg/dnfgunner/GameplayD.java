package com.yg.dnfgunner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.io.InputStream;
import java.lang.reflect.Field;

/**
 * 玩法D模块（100% 原生融入游戏选关代码）：
 * 1. 原生羊皮卷大地图第21关「血月深渊」：坐标 (100, 20)，选中按确认直达带 BOSS 房的血月深渊副本
 * 2. 完整保留原版 BOSS 战 -> 通关评分 -> 翻牌抽奖 -> 返回城镇流程
 * 3. 第21关专属血月背景、黑曜石地板、暗黑血魔新怪物配色、专属怪物名「深渊魔牛王/血月魔精」与右上角地图名「血月深渊」，
 *    返回城镇后全部自动还原，原版 1~19 关 100% 不受影响
 * 4. 主角最大等级突破至 Lv.120
 */
public final class GameplayD {
    public static final int MAX_LEVEL = 120;
    private static final int STAGE21_IDX = 20;
    private static final int TEMPLATE_BU = 2; // 借用带太牛王(G_towking)BOSS房与完整评分抽奖流程的 2x3 副本模板
    private static final byte STAGE21_X = 100;
    private static final byte STAGE21_Y = 20;

    private static volatile boolean stage21Armed = false;
    private static volatile boolean stage21Active = false;
    private static volatile boolean wasInDungeon = false;
    private static volatile boolean veExpanded = false;

    private static Bitmap bloodMoonBg;
    private static Bitmap bloodMoonFloor;
    private static boolean assetsLoaded = false;

    private static Field gArrayField;
    private static Field bUnlockField;
    private static Field cbField;
    private static Field bUField;
    private static Field afField;
    private static Field afMapNamesField;
    private static Field afMonNamesField;
    private static Class<?> cachedOwner;

    private static String origTemplateMapName = null;
    private static String[] origMonsterNames = null;

    private static int tickCounter = 0;
    private static volatile int cachedLevel = 1;
    private static int lastExp = -1;
    private static int lastLevelForExp = -1;

    private static final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
        pFill.setStyle(Paint.Style.FILL);
        pStroke.setStyle(Paint.Style.STROKE);
        pText.setFakeBoldText(true);
        pText.setTextAlign(Paint.Align.CENTER);
    }

    private static void ensureAssets(Context ctx) {
        if (assetsLoaded || ctx == null) return;
        assetsLoaded = true;
        bloodMoonBg = loadAssetBmp(ctx, "gameplay_d/blood_moon_bg.png");
        bloodMoonFloor = loadAssetBmp(ctx, "gameplay_d/blood_moon_floor.png");
    }

    private static Bitmap loadAssetBmp(Context ctx, String path) {
        try {
            InputStream in = ctx.getAssets().open(path);
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            return b;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureFields(Object gameCanvas) {
        if (gameCanvas == null) return;
        Class<?> cl = gameCanvas.getClass();
        if (cachedOwner == cl) return;
        cachedOwner = cl;
        gArrayField = null;
        bUnlockField = null;
        cbField = null;
        bUField = null;
        afField = null;
        afMapNamesField = null;
        afMonNamesField = null;
        for (Field f : cl.getDeclaredFields()) {
            String n = f.getName();
            Class<?> t = f.getType();
            if ("g".equals(n) && t == int[].class) {
                f.setAccessible(true); gArrayField = f;
            } else if ("b".equals(n) && t == int[].class) {
                f.setAccessible(true); bUnlockField = f;
            } else if ("cb".equals(n) && t == int.class) {
                f.setAccessible(true); cbField = f;
            } else if ("bU".equals(n) && t == int.class) {
                f.setAccessible(true); bUField = f;
            } else if ("a".equals(n) && ("af".equals(t.getName()) || t.getName().endsWith(".af"))) {
                f.setAccessible(true); afField = f;
                for (Field sf : t.getDeclaredFields()) {
                    if ("i".equals(sf.getName()) && sf.getType() == String[].class) {
                        sf.setAccessible(true); afMapNamesField = sf;
                    } else if ("g".equals(sf.getName()) && sf.getType() == String[].class) {
                        sf.setAccessible(true); afMonNamesField = sf;
                    }
                }
            }
        }
    }

    /** 进入/退出第21关时，动态切换与还原原生点阵字体使用的副本名与怪物名 */
    private static void applyStage21Names(Object gameCanvas, boolean enable) {
        try {
            if (afField == null || gameCanvas == null) return;
            Object af = afField.get(gameCanvas);
            if (af == null) return;

            if (afMapNamesField != null) {
                String[] maps = (String[]) afMapNamesField.get(af);
                if (maps != null && maps.length > TEMPLATE_BU) {
                    if (enable) {
                        if (origTemplateMapName == null) origTemplateMapName = maps[TEMPLATE_BU];
                        maps[TEMPLATE_BU] = "血月深渊";
                    } else if (origTemplateMapName != null) {
                        maps[TEMPLATE_BU] = origTemplateMapName;
                        origTemplateMapName = null;
                    }
                }
            }

            if (afMonNamesField != null) {
                String[] mons = (String[]) afMonNamesField.get(af);
                if (mons != null && mons.length >= 10) {
                    if (enable) {
                        if (origMonsterNames == null) origMonsterNames = mons.clone();
                        mons[0] = "血月魔精";
                        mons[1] = "血月魔头";
                        mons[2] = "狱火血妖";
                        mons[3] = "霜渊血妖";
                        mons[4] = "暗影魔钩";
                        mons[5] = "深渊魔牛";
                        mons[6] = "深渊魔牛王";
                        mons[7] = "血月魔狼";
                        mons[8] = "深渊狂狼";
                    } else if (origMonsterNames != null) {
                        System.arraycopy(origMonsterNames, 0, mons, 0, Math.min(origMonsterNames.length, mons.length));
                        origMonsterNames = null;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureStage21Tables(Object gameCanvas) {
        try {
            if (!veExpanded && GameView.gameLoader != null) {
                Class<?> vCls = Class.forName("v", true, GameView.gameLoader);
                for (Field f : vCls.getDeclaredFields()) {
                    if ("e".equals(f.getName()) && f.getType() == byte[][].class) {
                        f.setAccessible(true);
                        byte[][] oldE = (byte[][]) f.get(null);
                        if (oldE != null && oldE.length == 20) {
                            byte[][] newE = new byte[21][];
                            System.arraycopy(oldE, 0, newE, 0, 20);
                            newE[STAGE21_IDX] = new byte[]{STAGE21_X, STAGE21_Y};
                            f.set(null, newE);
                        }
                        veExpanded = true;
                        break;
                    }
                }
            }
            if (bUnlockField != null && gameCanvas != null) {
                int[] oldB = (int[]) bUnlockField.get(gameCanvas);
                if (oldB != null && oldB.length == 20) {
                    int[] newB = new int[21];
                    System.arraycopy(oldB, 0, newB, 0, 20);
                    newB[STAGE21_IDX] = 1;
                    bUnlockField.set(gameCanvas, newB);
                } else if (oldB != null && oldB.length >= 21 && oldB[STAGE21_IDX] == 0) {
                    oldB[STAGE21_IDX] = 1;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean isStage21Active() {
        return stage21Active;
    }

    public static void onBeforeKeyDispatch(int code, boolean down) {
        if (!down) return;
        if (code != -5 && code != 53) return;
        Object cv = GameView.gameCanvas;
        if (cv == null) return;
        try {
            ensureFields(cv);
            if (cbField != null && cbField.getInt(cv) == STAGE21_IDX) {
                stage21Armed = true;
                int curBU = (bUField != null) ? bUField.getInt(cv) : 0;
                // 切入带太牛王(G_towking)BOSS房与完整评分抽奖流程的副本模板
                cbField.setInt(cv, curBU == TEMPLATE_BU ? 5 : TEMPLATE_BU);
            }
        } catch (Throwable ignored) {
        }
    }

    public static Bitmap getStage21OverrideBitmap(int logicalW, int logicalH) {
        if (!stage21Active) return null;
        if (MainActivity.instance != null) ensureAssets(MainActivity.instance);
        if ((logicalW == 89 && logicalH == 189) || (logicalW == 51 && logicalH == 189)) {
            return bloodMoonBg;
        }
        if ((logicalW == 68 && logicalH == 77)
                || (logicalW == 63 && logicalH == 66)
                || (logicalW == 64 && logicalH == 69)) {
            return bloodMoonFloor;
        }
        return null;
    }

    public static String mapTitleOverride(String sub, int x, int y) {
        if (!stage21Active || sub == null) return sub;
        if (x >= 560 && y <= 24 && sub.length() >= 2 && sub.length() <= 8) {
            char c0 = sub.charAt(0);
            if (c0 > 127 || sub.startsWith("amon")) {
                return "血月深渊";
            }
        }
        return sub;
    }

    public static int expForLevel(int lv) {
        if (lv <= 1) return 40;
        long d = lv - 1;
        long v = d * d * 40L;
        if (lv > 60) {
            v = 60L * 60L * 40L + (long) (lv - 60) * 18000L;
        }
        return (int) Math.min(v, Integer.MAX_VALUE - 10000);
    }

    public static void tick(Object gameCanvas) {
        if (gameCanvas == null) return;
        ensureFields(gameCanvas);
        ensureStage21Tables(gameCanvas);

        boolean preMenu = GameView.isPreMenuScreen();
        boolean town = GameView.isInTown();
        boolean inDungeon = !preMenu && !town;

        if (inDungeon && !wasInDungeon) {
            stage21Active = stage21Armed;
            stage21Armed = false;
            if (stage21Active) {
                applyStage21Names(gameCanvas, true);
            }
        } else if (!inDungeon && wasInDungeon) {
            if (stage21Active) {
                applyStage21Names(gameCanvas, false);
            }
            stage21Active = false;
            stage21Armed = false;
        }
        wasInDungeon = inDungeon;

        if ((++tickCounter & 15) != 0) return;
        try {
            if (gArrayField == null) return;
            int[] g = (int[]) gArrayField.get(gameCanvas);
            if (g == null || g.length <= 18) return;

            int lv = g[6];
            if (lv <= 0) return;
            cachedLevel = lv;

            if (stage21Active) {
                if (lastLevelForExp == lv && lastExp >= 0 && g[7] > lastExp) {
                    int delta = g[7] - lastExp;
                    if (delta > 0 && delta < 500000) {
                        g[7] += delta;
                    }
                }
            }
            lastExp = g[7];
            lastLevelForExp = lv;

            if (lv >= 50 && lv < MAX_LEVEL) {
                int need = expForLevel(lv + 1);
                if (g[16] <= 0 || g[16] > need) {
                    g[16] = need;
                }
                while (g[6] < MAX_LEVEL && g[7] >= g[16] && g[16] > 0) {
                    g[7] -= g[16];
                    g[6] += 1;
                    g[1] += 35;
                    g[0] = g[1];
                    g[3] += 20;
                    g[2] = g[3];
                    g[13] += 3;
                    g[18] += 2;
                    g[16] = expForLevel(g[6] + 1);
                    cachedLevel = g[6];
                    lastExp = g[7];
                    lastLevelForExp = g[6];
                }
            } else if (lv >= MAX_LEVEL) {
                g[6] = MAX_LEVEL;
                if (g[7] > g[16]) g[7] = g[16];
                cachedLevel = MAX_LEVEL;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void drawOverlay(Canvas c, RectF dstRect, int scrW, int scrH, boolean isEditing) {
        if (dstRect == null || dstRect.width() <= 0 || isEditing) return;
        int lv = cachedLevel;
        if (lv > 50 && !GameView.isPreMenuScreen() && !GameView.isInTown()) {
            float bh = Math.max(26f, scrH * 0.045f);
            float bw = bh * 3.1f;
            float bx = dstRect.left + dstRect.width() * 0.14f;
            float by = dstRect.top + bh * 0.25f;
            RectF r = new RectF(bx, by, bx + bw, by + bh);
            pFill.setColor(0xDD1A1410);
            c.drawRoundRect(r, bh * 0.32f, bh * 0.32f, pFill);
            pStroke.setColor(0xFFD4AF5A);
            pStroke.setStrokeWidth(Math.max(2f, bh * 0.08f));
            c.drawRoundRect(r, bh * 0.32f, bh * 0.32f, pStroke);
            pText.setColor(0xFFFFE082);
            pText.setTextSize(bh * 0.58f);
            c.drawText("突破 LV." + lv, r.centerX(), r.centerY() + bh * 0.21f, pText);
        }
    }
}
