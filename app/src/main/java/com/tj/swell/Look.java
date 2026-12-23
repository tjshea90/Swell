package com.tj.swell;

import android.graphics.Color;

/** The colours: a dark hi-fi panel, and light that goes from ice (quiet) over ivory (normal) to ember (boost). */
final class Look {
    static final int PANEL = 0xFF101214;
    static final int INK = 0xFFF2EFE8;

    private static final float[] AT = {0f, .30f, .42f, .60f, .70f, .85f, 1f};
    private static final int[] LIGHT = {
        0xFF7CCBF2, 0xFFD3ECF2, 0xFFF4EAD2, 0xFFFFD27A, 0xFFFFA53C, 0xFFFF6A2B, 0xFFFF3B1F
    };

    private Look() {}

    /** The light at a knob position (0 to 1). */
    static int color(float position) {
        for (int i = 1; i < AT.length; i++) {
            if (position <= AT[i]) return mix(LIGHT[i - 1], LIGHT[i], (position - AT[i - 1]) / (AT[i] - AT[i - 1]));
        }
        return LIGHT[LIGHT.length - 1];
    }

    static int ink(float alpha) {
        return fade(INK, alpha);
    }

    static int fade(int color, float alpha) {
        return Color.argb(Math.round(255 * alpha), Color.red(color), Color.green(color), Color.blue(color));
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}
