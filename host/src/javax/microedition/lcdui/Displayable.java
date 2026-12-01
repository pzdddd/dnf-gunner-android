package javax.microedition.lcdui;

public abstract class Displayable {
    int width = com.yg.dnfgunner.GameView.VW;
    int height = com.yg.dnfgunner.GameView.VH;

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isShown() {
        return javax.microedition.lcdui.Display.instance.current == this;
    }

    public void addCommand(Command cmd) {
    }

    public void removeCommand(Command cmd) {
    }

    public void setCommandListener(CommandListener l) {
    }
}
