package com.tj.swell;

import android.media.audiofx.AudioEffect;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;

/**
 * The gain that Android itself applies to everything it plays (audio session 0, the output mix).
 *
 * <p>First choice is DynamicsProcessing: it takes any gain, up or down, changes it without clicks, brings its own limiter,
 * and Android never suspends it when another app switches on an effect of its own. LoudnessEnhancer is for a tablet
 * without it. Why, and where in Android's source: docs/SOUND.md.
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

    /** Sets the gain and says whether Android has really taken it. */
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

    /** Leaves the sound alone, but keeps the effect ready. */
    final void rest() {
        try {
            effect().setEnabled(false);
        } catch (RuntimeException e) {
            Log.w(TAG, "effect not rested", e);
        }
    }

    /** Android still has the effect, it is ours, and it is on with this gain. Asked of Android, not remembered. */
    final boolean works(float db) {
        try {
            AudioEffect e = effect();
            return e.hasControl() && e.getEnabled() && Math.abs(gain() - db) < 0.05f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    final void close() {
        try {
            effect().release();
        } catch (RuntimeException e) {
            Log.w(TAG, "effect not released", e);
        }
    }

    private static final class Dynamics extends GainEffect {
        private final DynamicsProcessing fx;

        Dynamics() {
            DynamicsProcessing.Limiter limiter =
                    new DynamicsProcessing.Limiter(true, true, 0, ATTACK_MS, RELEASE_MS, RATIO, LIMIT_DB, 0f);
            fx = new DynamicsProcessing(PRIORITY, OUTPUT_MIX,
                    new DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                            false, 0, false, 0, false, 0, true)
                            .setPreferredFrameDuration(PIECE_MS)
                            .setLimiterAllChannelsTo(limiter)
                            .build());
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
