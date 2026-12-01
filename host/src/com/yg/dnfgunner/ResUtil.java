package com.yg.dnfgunner;

/** 补丁目标：游戏里所有 getClass() 返回这个由 GameLoader 加载的类，资源查找就走对 loader。 */
public final class ResUtil {
    public static Class<?> gameClass;

    public static Class<?> tweak(Object o) {
        return gameClass != null ? gameClass : ResUtil.class;
    }
}
