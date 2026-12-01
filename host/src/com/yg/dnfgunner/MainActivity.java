package com.yg.dnfgunner;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.graphics.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.PrintWriter;

public class MainActivity extends Activity {
    public static MainActivity instance;
    GameView view;
    final Handler uiHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        instance = this;
        try {
            if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            }
        } catch (Throwable ignored) {
        }
        Dbg.init(this);
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread th, Throwable ex) {
                Dbg.crash("thread " + th.getName(), ex);
                try { Thread.sleep(400); } catch (Throwable ignored) {}
                showCrashScreen();
                try { Thread.sleep(1200); } catch (Throwable ignored) {}
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
        Dbg.log("MainActivity.onCreate");
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (getIntent() != null && getIntent().getBooleanExtra("crash", false)) {
            showCrashScreen();
            return;
        }
        view = new GameView(this);
        setContentView(view);
        hideUi();
        // 后台线程装载游戏（复制 assets、d8 加载、实例化 MIDlet）
        new Thread(new Runnable() {
            public void run() {
                try {
                    GameView.loadAndStart(view);
                } catch (final Throwable t) {
                    StringWriter sw = new StringWriter();
                    t.printStackTrace(new PrintWriter(sw));
                    final String msg = "游戏启动失败:\n" + sw;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            TextView tv = new TextView(MainActivity.this);
                            tv.setText(msg);
                            tv.setTextColor(Color.RED);
                            tv.setTextSize(10);
                            setContentView(tv);
                        }
                    });
                }
            }
        }, "game-loader").start();
    }

    void showCrashScreen() {
        final String txt = Dbg.lastCrash();
        try {
            runOnUiThread(new Runnable() {
                public void run() {
                    android.widget.ScrollView sv = new android.widget.ScrollView(MainActivity.this);
                    TextView tv = new TextView(MainActivity.this);
                    tv.setText(txt.length() == 0 ? "上次运行崩溃，但未捕获到堆栈。日志：" + Dbg.file : txt);
                    tv.setTextColor(Color.RED);
                    tv.setTextSize(9);
                    tv.setBackgroundColor(Color.BLACK);
                    tv.setPadding(8, 8, 8, 8);
                    sv.addView(tv);
                    sv.setBackgroundColor(Color.BLACK);
                    setContentView(sv);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    static void copyAsset(String name, File out) throws Exception {
        InputStream in = instance.getAssets().open(name);
        OutputStream os = new FileOutputStream(out);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        os.close();
        in.close();
    }

    void hideUi() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        GameView.paused = true;
        // 修复：切后台或锁屏时同步暂停所有正在播放的 BGM/音效
        javax.microedition.media.Manager.pauseAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        GameView.paused = false;
        // 回到前台后恢复之前被暂停的音频
        javax.microedition.media.Manager.resumeAll();
        hideUi();
    }

    @Override
    public void onBackPressed() {
        // 修复：返回键映射为左软键后补发 keyReleased(-6)，防止按键一直卡在按住状态
        GameView.dispatchKey(-6, true);
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                GameView.dispatchKey(-6, false);
            }
        }, 80);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        javax.microedition.media.Manager.stopAll();
        instance = null;
    }
}
