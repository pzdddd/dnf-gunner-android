package com.yg.dnfgunner;

import dalvik.system.DexClassLoader;
import java.io.File;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** 游戏类加载器：类来自转换后的 dex，资源来自原 JAR（/res/...、*.png 等）。 */
public class GameLoader extends DexClassLoader {
    ZipFile zip;

    public GameLoader(String dexPath, String odexPath, File gameJar, ClassLoader parent) throws Exception {
        super(dexPath, odexPath, null, parent);
        this.zip = new ZipFile(gameJar);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        String n = name.startsWith("/") ? name.substring(1) : name;
        try {
            ZipEntry e = zip.getEntry(n);
            if (e == null) e = zip.getEntry("res/" + n);
            if (e != null) {
                InputStream in = zip.getInputStream(e);
                System.out.println("RES OK " + name + " (" + e.getSize() + "B)");
                return in;
            }
            System.out.println("RES MISS " + name);
            com.yg.dnfgunner.Dbg.log("RES MISS " + name);
        } catch (Throwable t) {
            System.out.println("RES ERR " + name + " : " + t);
        }
        return super.getResourceAsStream(name);
    }
}
