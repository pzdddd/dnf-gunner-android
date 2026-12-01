package javax.microedition.media;

public interface Controllable {
    String[] getControlTypes();

    Control getControl(String controlType);

    Control[] getControls();
}
