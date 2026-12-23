package com.tj.swell;

import android.content.Context;

/** What the app says about a level, the same on the screen, in the notification and to a screen reader. */
final class Words {
    private Words() {}

    static String level(Context c, Volume v) {
        return c.getString(R.string.level, v.scale().label(v.level()));
    }

    static String meaning(Context c, Volume v) {
        if (v.isOn() && !v.effectWorks()) return c.getString(R.string.no_effect);
        Scale s = v.scale();
        float level = v.level();
        int id;
        if (level <= 0) id = R.string.muted;
        else if (!v.isOn()) id = R.string.off;
        else if (s.isQuiet(level)) id = R.string.quiet;
        else if (level <= s.lowest() + 0.01f) id = R.string.lowest;
        else if (level < 99.99f) id = R.string.normal;
        else if (!Scale.isBoost(level)) id = R.string.maximum;
        else id = R.string.boost;
        return c.getString(id);
    }

    static String output(Context c, Volume v) {
        switch (v.output()) {
            case WIRED:
                return c.getString(R.string.wired);
            case BLUETOOTH:
                return c.getString(R.string.bluetooth);
            default:
                return c.getString(R.string.speaker);
        }
    }
}
