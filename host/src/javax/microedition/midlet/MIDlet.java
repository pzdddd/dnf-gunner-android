package javax.microedition.midlet;

/** MIDlet 基类垫层。 */
public abstract class MIDlet {
    protected MIDlet() {
    }

    protected abstract void startApp() throws MIDletStateChangeException;

    protected abstract void pauseApp();

    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    static long lastExit;

    public final void notifyDestroyed() {
        com.yg.dnfgunner.Dbg.log("!!! notifyDestroyed() game exit -> 自动重启 !!!");
        final android.app.Activity act = com.yg.dnfgunner.MainActivity.instance;
        if (act == null) return;
        long now = System.currentTimeMillis();
        if (now - lastExit < 4000) return;   // 防重启风暴
        lastExit = now;
        act.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    android.content.Intent it = new android.content.Intent(act, com.yg.dnfgunner.MainActivity.class);
                    it.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(it);
                    act.finish();
                } catch (Throwable t) {
                    com.yg.dnfgunner.Dbg.crash("restart", t);
                }
            }
        });
    }

    public final void notifyPaused() {
    }

    public final void resumeRequest() {
    }

    public final String getAppProperty(String key) {
        if (key == null) return null;
        if ("MIDlet-Name".equals(key)) return "地下城与勇士";
        if ("MIDlet-Version".equals(key)) return "1.0";
        if ("MIDlet-Vendor".equals(key)) return "Unknown";
        if ("MicroEdition-Profile".equals(key)) return "MIDP-1.0";
        if ("MicroEdition-Configuration".equals(key)) return "CLDC-1.0";
        return null;
    }

    public final boolean platformRequest(String URL) {
        return false;
    }

    public final int checkPermission(String permission) {
        return 0;
    }
}
