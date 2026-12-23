package com.tj.swell;

/**
 * The one scale behind the knob, without any Android in it.
 *
 * <p>A level is a percentage: 100 is the tablet's own maximum, 250 is two and a half times that amplitude, and the
 * tablet's lowest step is 100 / number of steps (6.7 on a tablet with 15). The knob has three parts:
 * <ul>
 * <li>quiet: below the lowest step, down to {@link #QUIET_DB} under it</li>
 * <li>normal: Android's own steps, with the gaps between them filled in</li>
 * <li>boost: above the maximum</li>
 * </ul>
 * Every level becomes a {@link Plan}: Android's step at or just above the level, plus the gain in dB that the effect
 * adds. Below 100 the gain is never positive, so losing the effect can only ever bring back one of Android's own steps.
 */
final class Scale {
    /** Loudest level: 2.5 times the amplitude of Android's maximum, +7.96 dB. */
    static final float MAX = 250f;
    /** Quietest level the knob reaches. It is not mute. */
    static final float MIN = 0.1f;
    /** How far the bottom of the knob lies under Android's lowest step. */
    static final float QUIET_DB = -40f;

    /** Where the knob's three parts meet, as a share of its whole turn. */
    static final float QUIET_END = 0.30f;
    static final float NORMAL_END = 0.66f;

    /** Android's step and the gain on top of it. */
    static final class Plan {
        final int step;
        final float gainDb;

        Plan(int step, float gainDb) {
            this.step = step;
            this.gainDb = gainDb;
        }

        /** The effect has something to do. */
        boolean needsEffect() {
            return Math.abs(gainDb) >= 0.05f;
        }

        boolean boosts() {
            return gainDb >= 0.05f;
        }
    }

    final int steps;
    private final float[] db;

    /** @param stepDb the loudness of each of Android's steps in dB, from 0 (silence, ignored) to the last one. */
    Scale(float[] stepDb) {
        steps = stepDb.length - 1;
        db = usable(stepDb) ? stepDb.clone() : typical(steps);
    }

    private static boolean usable(float[] d) {
        if (d.length < 2) return false;
        for (int i = 1; i < d.length; i++) {
            if (Float.isNaN(d[i]) || Float.isInfinite(d[i])) return false;
            if (i > 1 && d[i] <= d[i - 1]) return false;
        }
        return true;
    }

    /** Android's stock curve for media on a speaker, for a tablet that does not tell its own. */
    static float[] typical(int steps) {
        float[] at = {1f, 20f, 60f, 100f};
        float[] to = {-58f, -40f, -17f, 0f};
        float[] d = new float[steps + 1];
        d[0] = Float.NEGATIVE_INFINITY;
        for (int i = 1; i <= steps; i++) {
            float x = Math.max(1f, 100f * i / steps);
            int k = 1;
            while (k < at.length - 1 && x > at[k]) k++;
            d[i] = to[k - 1] + (to[k] - to[k - 1]) * (x - at[k - 1]) / (at[k] - at[k - 1]);
        }
        return d;
    }

    /** Android's lowest step that is not silence, as a level. */
    float lowest() {
        return 100f / steps;
    }

    float levelOfStep(int step) {
        return 100f * step / steps;
    }

    static float clamp(float level) {
        return Math.max(MIN, Math.min(MAX, level));
    }

    boolean isQuiet(float level) {
        return level < lowest() - 0.01f;
    }

    static boolean isBoost(float level) {
        return level > 100.01f;
    }

    Plan plan(float level) {
        level = clamp(level);
        if (level >= 100f) return new Plan(steps, (float) (20 * Math.log10(level / 100)));
        float low = lowest();
        if (level < low) return new Plan(1, QUIET_DB * (1 - level / low));
        float at = level * steps / 100f;
        int up = (int) Math.ceil(at - 0.005f);
        float part = at - (up - 1);
        if (up <= 1 || part > 0.995f) return new Plan(Math.max(1, up), 0f);
        return new Plan(up, (db[up - 1] - db[up]) * (1 - part));
    }

    /** Knob position (0 to 1) of a level. */
    float position(float level) {
        level = clamp(level);
        float low = lowest();
        if (level <= low) return QUIET_END * (level - MIN) / (low - MIN);
        if (level <= 100f) return QUIET_END + (NORMAL_END - QUIET_END) * (level - low) / (100f - low);
        return NORMAL_END + (1 - NORMAL_END) * (level - 100f) / (MAX - 100f);
    }

    /** Level at a knob position (0 to 1). */
    float level(float position) {
        position = Math.max(0f, Math.min(1f, position));
        float low = lowest();
        if (position <= QUIET_END) return MIN + (low - MIN) * position / QUIET_END;
        if (position <= NORMAL_END) return low + (100f - low) * (position - QUIET_END) / (NORMAL_END - QUIET_END);
        return 100f + (MAX - 100f) * (position - NORMAL_END) / (1 - NORMAL_END);
    }

    /** The next level up or down by {@code count} of the smallest steps shown: 0.1 while quiet, 1 above that. */
    float nudge(float level, int count) {
        float low = lowest();
        int dir = count < 0 ? -1 : 1;
        for (int i = Math.abs(count); i > 0; i--) {
            boolean fine = dir < 0 ? level <= low + 0.01f : level < low - 0.01f;
            float unit = fine ? 0.1f : 1f;
            float next = dir > 0 ? (float) Math.floor(level / unit + 1.01) * unit : (float) Math.ceil(level / unit - 1.01) * unit;
            // Never step over the two places that matter: Android's lowest step and its maximum.
            if (level < low - 0.01f && next > low || level > low + 0.01f && next < low) next = low;
            if (level < 99.99f && next > 100f || level > 100.01f && next < 100f) next = 100f;
            level = clamp(next);
        }
        return level;
    }

    /** The number on the display: one decimal while quiet, none above. */
    String label(float level) {
        if (level <= 0) return "0";
        if (isQuiet(level)) return String.format(java.util.Locale.US, "%.1f", Math.max(0.1f, level));
        return String.valueOf(Math.round(level));
    }
}
