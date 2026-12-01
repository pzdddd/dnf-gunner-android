package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;

public class Display {
    static Display instance = new Display();

    Displayable current;

    public static Display getDisplay(MIDlet m) {
        return instance;
    }

    public Displayable getCurrent() {
        return current;
    }

    public void setCurrent(Displayable next) {
        Displayable prev = current;
        current = next;
        if (prev instanceof Canvas && prev != next) {
            try { ((Canvas) prev).hideNotify(); } catch (Throwable ignored) {}
        }
        if (next != null) {
            if (next instanceof Canvas) {
                com.yg.dnfgunner.GameView.onCanvasSet((Canvas) next);
                try { ((Canvas) next).showNotify(); } catch (Throwable ignored) {}
            }
        }
    }


    public void vibrate(int duration) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) com.yg.dnfgunner.MainActivity.instance
                    .getSystemService(android.content.Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(Math.max(0, duration));
        } catch (Throwable ignored) {
        }
    }

    public boolean isColor() {
        return true;
    }

    public int numColors() {
        return 1 << 24;
    }

    public int numAlphaLevels() {
        return 256;
    }
}
