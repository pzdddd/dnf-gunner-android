package javax.microedition.lcdui;

/** MIDP Canvas 垫层：接收宿主按键分发，paint 由 serviceRepaints 驱动。 */
public abstract class Canvas extends Displayable {
    public static final int UP = 1;
    public static final int DOWN = 6;
    public static final int LEFT = 2;
    public static final int RIGHT = 5;
    public static final int FIRE = 8;
    public static final int GAME_A = 9;
    public static final int GAME_B = 10;
    public static final int GAME_C = 11;
    public static final int GAME_D = 12;

    protected Canvas() {
        width = com.yg.dnfgunner.GameView.VW;
        height = com.yg.dnfgunner.GameView.VH;
    }

    protected void showNotify() {
    }

    protected void hideNotify() {
    }

    // MIDP1: 适配非全屏设备；这里恒为全屏
    public void setFullScreenMode(boolean mode) {
        width = com.yg.dnfgunner.GameView.VW;
        height = com.yg.dnfgunner.GameView.VH;
    }

    public boolean hasPointerEvents() {
        return true;
    }

    public boolean hasRepeatEvents() {
        return false;
    }

    public boolean isDoubleBuffered() {
        return true;
    }

    public int getGameAction(int keyCode) {
        switch (keyCode) {
            case -1: case 50: return UP;
            case -2: case 56: return DOWN;
            case -3: case 52: return LEFT;
            case -4: case 54: return RIGHT;
            case -5: case 53: return FIRE;
            default: return 0;
        }
    }

    public int getKeyCode(int gameAction) {
        switch (gameAction) {
            case UP: return -1;
            case DOWN: return -2;
            case LEFT: return -3;
            case RIGHT: return -4;
            case FIRE: return -5;
            default: return 0;
        }
    }

    public String getKeyName(int keyCode) {
        switch (keyCode) {
            case -1: return "上";
            case -2: return "下";
            case -3: return "左";
            case -4: return "右";
            case -5: return "确认";
            case -6: return "左软键";
            case -7: return "右软键";
            default:
                if (keyCode >= 48 && keyCode <= 57) return String.valueOf((char) keyCode);
                return String.valueOf(keyCode);
        }
    }

    // ---- 宿主调用入口（GameView.dispatchKey） ----
    public void keyPressed(int keyCode) {
    }

    public void keyReleased(int keyCode) {
    }

    public void keyRepeated(int keyCode) {
        keyPressed(keyCode);
    }

    public void pointerPressed(int x, int y) {
    }

    public void pointerReleased(int x, int y) {
    }

    public void pointerDragged(int x, int y) {
    }

    public abstract void paint(Graphics g);

    public final void repaint() {
        // 真正的绘制在 serviceRepaints 中同步执行（游戏总是成对调用）
    }

    public final void repaint(int x, int y, int w, int h) {
    }

    public final void serviceRepaints() {
        com.yg.dnfgunner.GameView.paintGame();
    }

    // 宿主全量重绘（渲染线程补偿用，可选）
    public void paintAll() {
        com.yg.dnfgunner.GameView.paintGame();
    }
}
