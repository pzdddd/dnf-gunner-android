package javax.microedition.lcdui;

import android.graphics.Paint;
import android.graphics.Typeface;

public final class Font {
    public static final int FACE_SYSTEM = 0;
    public static final int FACE_MONOSPACE = 32;
    public static final int FACE_PROPORTIONAL = 64;

    public static final int STYLE_PLAIN = 0;
    public static final int STYLE_BOLD = 1;
    public static final int STYLE_ITALIC = 2;
    public static final int STYLE_UNDERLINED = 4;

    public static final int SIZE_SMALL = 8;
    public static final int SIZE_MEDIUM = 0;
    public static final int SIZE_LARGE = 16;

    static Font def;

    final int face, style, size;
    final Paint paint;

    Font(int face, int style, int size) {
        this.face = face;
        this.style = style;
        this.size = size;
        this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.paint.setTypeface(face == FACE_MONOSPACE ? Typeface.MONOSPACE : Typeface.DEFAULT);
        boolean bold = (style & STYLE_BOLD) != 0;
        boolean italic = (style & STYLE_ITALIC) != 0;
        if (bold && italic) paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC));
        else if (bold) paint.setTypeface(Typeface.DEFAULT_BOLD);
        this.paint.setUnderlineText((style & STYLE_UNDERLINED) != 0);
        // 虚拟屏 240x320 下的像素字号
        int px;
        switch (size) {
            case SIZE_SMALL: px = 12; break;
            case SIZE_LARGE: px = 18; break;
            default: px = 14; break;
        }
        paint.setTextSize(px);
    }

    public static Font getDefaultFont() {
        if (def == null) def = new Font(FACE_SYSTEM, STYLE_PLAIN, SIZE_MEDIUM);
        return def;
    }

    public static Font getFont(int face, int style, int size) {
        return new Font(face, style, size);
    }

    public static Font getFont(int fontSpecifier) {
        return getDefaultFont();
    }

    Paint paint() {
        return paint;
    }

    public int getSize() {
        return size;
    }

    public int getFace() {
        return face;
    }

    public int getStyle() {
        return style;
    }

    public boolean isBold() {
        return (style & STYLE_BOLD) != 0;
    }

    public boolean isItalic() {
        return (style & STYLE_ITALIC) != 0;
    }

    public boolean isUnderlined() {
        return (style & STYLE_UNDERLINED) != 0;
    }

    public boolean isPlain() {
        return style == STYLE_PLAIN;
    }

    public int getHeight() {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return (int) Math.ceil(fm.bottom - fm.top);
    }

    public int getBaselinePosition() {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return (int) Math.ceil(-fm.ascent);
    }

    public int stringWidth(String str) {
        if (str == null) return 0;
        float[] w = new float[1];
        w[0] = paint.measureText(str);
        return (int) Math.ceil(w[0]);
    }

    public int charWidth(char ch) {
        char[] c = new char[]{ch};
        return (int) Math.ceil(paint.measureText(c, 0, 1));
    }

    public int charsWidth(char[] ch, int offset, int length) {
        return (int) Math.ceil(paint.measureText(ch, offset, offset + length));
    }

    public int substringWidth(String str, int offset, int len) {
        return (int) Math.ceil(paint.measureText(str, offset, offset + len));
    }
}
