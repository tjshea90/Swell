package com.tj.swell;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;

/**
 * The gain that Android itself applies to everything it plays (audio session 0, the output mix).
 *
 * <p>First choice is DynamicsProcessing: it takes any gain, up or down, changes it without clicks and brings its own limiter.
 * LoudnessEnhancer is for a tablet without it. When another app switches on an equalizer of its own, Android 10 can put
 * an effect on the output mix to sleep without telling its owner; {@link #asleep} finds out and {@link #replace} puts a
 * new one in its place. Why it works like this, and where in Android's source: docs/SOUND.md.
 */
abstract class GainEffect {
    private static final String TAG = "Swell";
    /** Everything Android mixes for an output. */
    private static final int OUTPUT_MIX = 0;
    /** Ahead of the 0 that other sound apps use, so two apps do not fight over the same effect. */
    private static final int PRIORITY = 1000;

    /** The limiter that keeps a boosted sound clean: chosen by measuring, see docs/SOUND.md. */
    private static final float LIMIT_DB = -5f, ATTACK_MS = 1f, RELEASE_MS = 60f, RATIO = 10f;
    /**
     * Sound is worked on in pieces of this length. The effect holds four of them, and an output that hands over more at once
     * than that breaks up: with 20 ms even the large buffers that some tablets use for music fit.
     */
    private static final float PIECE_MS = 20f;

    abstract AudioEffect effect();

    abstract void setGain(float db);

    abstract float gain();

    /** Android has switched the effect off although it should be on. */
    boolean asleep() {
        return false;
    }

    /** To be told, on the main thread, whenever Android has switched the effect on or off. */
    void listen(Runnable changed) {
    }

    /** Null when this tablet has neither effect. */
    static GainEffect open() {
        try {
            return new Dynamics();
        } catch (RuntimeException e) {
            Log.w(TAG, "no DynamicsProcessing on the output mix", e);
        }
        try {
            return new Loudness();
        } catch (RuntimeException e) {
            Log.w(TAG, "no LoudnessEnhancer on the output mix", e);
        }
        return null;
    }

    /**
     * A new effect in the place of one that Android has put to sleep, or lost. Android notes which effect it has put to
     * sleep and leaves a second one alone, as long as the first was switched off before it went and the place on the
     * output mix was never empty in between. An idle effect of another kind keeps the place.
     */
    static GainEffect replace(GainEffect old) {
        if (old == null) return open();
        AudioEffect place = null;
        try {
            place = new LoudnessEnhancer(OUTPUT_MIX);
        } catch (RuntimeException e) {
            Log.w(TAG, "nothing to keep the place with", e);
        }
        old.close();
        GainEffect fresh = open();
        if (place != null) place.release();
        return fresh;
    }

    /** Sets the gain and says whether Android has taken it. */
    final boolean set(float db) {
        try {
            AudioEffect e = effect();
            setGain(db);
            if (!e.getEnabled()) {
                if (Math.abs(db) < 0.05f) return e.hasControl();   // nothing to do: it goes on resting
                e.setEnabled(true);
            }
            return works(db);
        } catch (RuntimeException e) {
            Log.w(TAG, "gain not taken", e);
            return false;
        }
    }

    final boolean isOn() {
        try {
            return effect().getEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Leaves the sound alone, but keeps the effect ready. */
    final void rest() {
        try {
            effect().setEnabled(false);
        } catch (RuntimeException e) {
            Log.w(TAG, "effect not rested", e);
        }
    }

    /** Android still has the effect, it is ours, and it was switched on with this gain. Asked of Android, not remembered. */
    final boolean works(float db) {
        try {
            AudioEffect e = effect();
            return e.hasControl() && e.getEnabled() && Math.abs(gain() - db) < 0.05f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    final void close() {
        rest();
        try {
            release();
        } catch (RuntimeException e) {
            Log.w(TAG, "effect not released", e);
        }
    }

    void release() {
        effect().release();
    }

    private static final class Dynamics extends GainEffect {
        /**
         * Two holds on one and the same effect. Android tells the one in charge nothing about its own effect, but tells
         * everybody else who holds it when it is switched on or off. So the second one is there to be told.
         */
        private final DynamicsProcessing witness, fx;

        Dynamics() {
            DynamicsProcessing.Limiter limiter =
                    new DynamicsProcessing.Limiter(true, true, 0, ATTACK_MS, RELEASE_MS, RATIO, LIMIT_DB, 0f);
            DynamicsProcessing.Config config =
                    new DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                            false, 0, false, 0, false, 0, true)
                            .setPreferredFrameDuration(PIECE_MS)
                            .setLimiterAllChannelsTo(limiter)
                            .build();
            witness = new DynamicsProcessing(PRIORITY - 1, OUTPUT_MIX, config);
            try {
                fx = new DynamicsProcessing(PRIORITY, OUTPUT_MIX, config);
            } catch (RuntimeException e) {
                witness.release();
                throw e;
            }
        }

        @Override
        boolean asleep() {
            try {
                return fx.getEnabled() && !witness.getEnabled();
            } catch (RuntimeException e) {
                return true;   // lost altogether
            }
        }

        @Override
        void listen(Runnable changed) {
            witness.setEnableStatusListener((e, enabled) -> changed.run());
        }

        @Override
        void release() {
            try {
                witness.release();
            } finally {
                fx.release();
            }
        }

        @Override
        AudioEffect effect() {
            return fx;
        }

        @Override
        void setGain(float db) {
            fx.setInputGainAllChannelsTo(db);
        }

        @Override
        float gain() {
            return fx.getInputGainByChannelIndex(0);
        }
    }

    private static final class Loudness extends GainEffect {
        private final LoudnessEnhancer fx = new LoudnessEnhancer(OUTPUT_MIX);

        @Override
        AudioEffect effect() {
            return fx;
        }

        @Override
        void setGain(float db) {
            fx.setTargetGain(Math.round(db * 100));
        }

        @Override
        float gain() {
            return fx.getTargetGain() / 100f;
        }
    }
}
