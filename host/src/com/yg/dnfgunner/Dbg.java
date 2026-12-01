package com.yg.dnfgunner;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;

/** 日志/崩溃栈：优先写 /sdcard/Download/DSH-Go/，失败再退回应用私有目录。 */
public final class Dbg {
    static File file;
    static File fallbackDir;
    static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss.SSS");
    static String lastCrash = "";

    static final String[] CANDIDATES = {
            "/sdcard/Download/DSH-Go",
            "/storage/emulated/0/Download/DSH-Go",
    };

    public static synchronized void init(Context c) {
        fallbackDir = c.getFilesDir();
        for (String cand : CANDIDATES) {
            try {
                File dir = new File(cand);
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, "dnf_debug.log");
                FileOutputStream o = new FileOutputStream(f, true);
                o.write(("[" + new Date() + "] probe\n").getBytes("UTF-8"));
                o.close();
                file = f;
                break;
            } catch (Throwable ignored) {
            }
        }
        if (file == null) {
            try {
                File ext = c.getExternalFilesDir(null);
                File dir = (ext != null) ? ext : fallbackDir;
                dir.mkdirs();
                file = new File(dir, "dnf_debug.log");
            } catch (Throwable t) {
                file = new File(fallbackDir, "dnf_debug.log");
            }
        }
        log("=== app start " + new Date() + " log=" + file.getAbsolutePath() + " ===");
        lastCrash = readCrashFile();
    }

    static File crashFile() {
        File dir = (file != null) ? file.getParentFile() : fallbackDir;
        return new File(dir, "dnf_crash.txt");
    }

    static String readCrashFile() {
        try {
            File f = crashFile();
            if (!f.exists()) return "";
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = in.read(b);
            in.close();
            return new String(b, 0, Math.max(0, n), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String lastCrash() {
        return lastCrash;
    }

    public static void clearCrash() {
        lastCrash = "";
        try {
            crashFile().delete();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void log(String s) {
        if (file == null || s == null) return;
        try {
            if (file.length() > 512 * 1024) {
                File old = new File(file.getParentFile(), "dnf_debug.old.log");
                old.delete();
                file.renameTo(old);
            }
            FileOutputStream o = new FileOutputStream(file, true);
            o.write((TS.format(new Date()) + " " + s + "\n").getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    public static void crash(String tag, Throwable t) {
        StringWriter sw = new StringWriter();
        sw.write("!!! CRASH in " + tag + " !!!\n");
        if (t != null) t.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        lastCrash = s;
        log(s);
        try {
            FileOutputStream o = new FileOutputStream(crashFile(), false);
            o.write(s.getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }
}