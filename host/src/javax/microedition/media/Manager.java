package javax.microedition.media;

import java.io.InputStream;
import java.util.ArrayList;

public final class Manager {
    /** 记录所有存活的 Player：游戏的 ah 类会覆盖静态字段导致旧实例失联，这里统一管理 */
    private static final ArrayList<Player> LIVE = new ArrayList<Player>();

    static void register(Player p) {
        synchronized (LIVE) { LIVE.add(p); }
    }

    static void unregister(Player p) {
        synchronized (LIVE) { LIVE.remove(p); }
    }

    /** 停止并释放除 keep 之外的所有播放器 */
    public static void stopOthers(Player keep) {
        ArrayList<Player> copy;
        synchronized (LIVE) { copy = new ArrayList<Player>(LIVE); }
        for (Player p : copy) {
            if (p == keep) continue;
            try { p.stop(); } catch (Throwable ignored) {}
            try { p.close(); } catch (Throwable ignored) {}
        }
    }

    public static void stopAll() {
        stopOthers(null);
    }

    /** 切到后台时暂停所有正在播放的音频 */
    public static void pauseAll() {
        ArrayList<Player> copy;
        synchronized (LIVE) { copy = new ArrayList<Player>(LIVE); }
        for (Player p : copy) {
            if (p instanceof PlayerImpl) {
                ((PlayerImpl) p).pauseForLifecycle();
            }
        }
    }

    /** 切回前台时恢复被生命周期暂停的音频 */
    public static void resumeAll() {
        ArrayList<Player> copy;
        synchronized (LIVE) { copy = new ArrayList<Player>(LIVE); }
        for (Player p : copy) {
            if (p instanceof PlayerImpl) {
                ((PlayerImpl) p).resumeForLifecycle();
            }
        }
    }

    public static final String TONE_DEVICE_LOCATOR = "device://tone";
    public static final String MIDI_DEVICE_LOCATOR = "device://midi";

    public static Player createPlayer(InputStream stream, String type) throws java.io.IOException, MediaException {
        try {
            PlayerImpl np = new PlayerImpl(stream, type);
            stopOthers(np);        // 新音乐开始前，停掉所有旧音乐
            register(np);
            return np;
        } catch (MediaException e) {
            throw e;
        } catch (Exception e) {
            throw new java.io.IOException(e.toString());
        }
    }

    public static Player createPlayer(String locator) throws java.io.IOException, MediaException {
        throw new MediaException("locator not supported: " + locator);
    }

    public static String[] getSupportedProtocols(String contentTypes) {
        return new String[]{"http"};
    }

    public static String[] getSupportedContentTypes(String protocols) {
        return new String[]{"audio/midi", "audio/x-wav"};
    }

    public static void playTone(int note, int duration, int volume) throws MediaException {
    }
}
