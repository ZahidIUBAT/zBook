package com.zahidiubat.zbook.ui;

/**
 * The two colour schemes, in one place.
 *
 * <p>There is no dark/light switch because the app is dark by design; the choice
 * is between a near-black and <b>true</b> black. On an OLED panel a pixel that
 * is exactly #000000 is switched off, which is why people ask for this and why
 * "very dark grey" is not the same feature.
 *
 * <p>Colours are read once per screen into {@link Ui} rather than looked up at
 * every draw; a theme change therefore rebuilds the screen, which also keeps the
 * WebView's background in step.
 */
public final class Palette {

    private static final int BG_DARK = 0xFF0B0F14;
    private static final int SURFACE_DARK = 0xFF141A21;
    private static final int STROKE_DARK = 0xFF253040;

    private static final int BG_BLACK = 0xFF000000;
    /** Still off on OLED, but one step above pure black so dividers stay usable. */
    private static final int SURFACE_BLACK = 0xFF0A0A0A;
    private static final int STROKE_BLACK = 0xFF1E1E1E;

    private Palette() {
    }

    public static int background(boolean amoled) {
        return amoled ? BG_BLACK : BG_DARK;
    }

    public static int surface(boolean amoled) {
        return amoled ? SURFACE_BLACK : SURFACE_DARK;
    }

    public static int stroke(boolean amoled) {
        return amoled ? STROKE_BLACK : STROKE_DARK;
    }

}
