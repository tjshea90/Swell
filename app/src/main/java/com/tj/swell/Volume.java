package com.tj.swell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/**
 * The volume of the whole tablet, as the knob sees it. One per process, used on the main thread only.
 *
 * <p>Switched on, it keeps Android's own step at or just above the level and lets {@link GainEffect} do the rest. Between
 * two changes it does nothing at all: it only listens for the volume keys, for headphones and for apps starting to play.
 * Switched off, it holds no effect and listens to nothing (apart from the open screen, which follows Android's volume).
 */
final class Volume {
    private static final String TAG = "Swell";
    private static final int MEDIA = AudioManager.STREAM_MUSIC;
    /** Android's own broadcast for "a volume has changed". Not in the public list, but unchanged since Android 1.5. */
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    /** Android needs a moment to pass a new step on to the mixer; the gain waits for it so that nothing gets louder first. */
    private static final int STEP_SETTLE_MS = 30;
    /** At one of Android's own steps the effect has nothing to do and is rested once the knob has been still this long. */
    private static final int REST_MS = 400;
    /** Headphones: Android tells before its own volume has switched over. */
    private static final int OUTPUT_SETTLE_MS = 600;
    /** A tablet that refuses the effect is not asked again more often than this while the knob turns. */
    private static final int RETRY_MS = 3000;

    enum Output { SPEAKER, WIRED, BLUETOOTH }

    interface Listener {
        void onVolume(Volume v);
    }

    private static Volume instance;

    static Volume get(Context c) {
        if (instance == null) instance = new Volume(c.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final AudioManager audio;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();

    private boolean on;
    private boolean watching;
    private Output output;
    private Scale scale;
    private float level;
    /** Android's step that belongs to the level. Any other step means that something else has moved the volume. */
    private int step;
    private GainEffect effect;
    private float gain;
    private boolean effectWorks = true;
    private long nextTry;

    private Volume(Context c) {
        context = c;
        audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        prefs = c.getSharedPreferences("swell", Context.MODE_PRIVATE);
        findOutput();
        followAndroid();
    }

    // ---------------------------------------------------------------------------------------------- what the screen asks

    boolean isOn() {
        return on;
    }

    float level() {
        return level;
    }

    Scale scale() {
        return scale;
    }

    Output output() {
        return output;
    }

    /** False when Android did not take the gain: the knob then only moves Android's own steps. */
    boolean effectWorks() {
        return effectWorks;
    }

    void add(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
        watch();
        if (!on) followAndroid();
    }

    void remove(Listener l) {
        listeners.remove(l);
        watch();
    }

    private void tell() {
        for (Listener l : new ArrayList<>(listeners)) l.onVolume(this);
    }

    /** Whether the owner left Swell switched on. */
    static boolean wantedOn(Context c) {
        return c.getSharedPreferences("swell", Context.MODE_PRIVATE).getBoolean("on", false);
    }

    // ---------------------------------------------------------------------------------------------- on and off

    /** @param start the level to begin with, or NaN for the one that was set last. */
    void switchOn(float start) {
        if (!on) {
            on = true;
            prefs.edit().putBoolean("on", true).apply();
            nextTry = 0;
            effectWorks = true;
            watch();
        }
        // Headphones begin at Android's own volume; only the speaker's level is remembered.
        float last = output == Output.SPEAKER ? prefs.getFloat("level", level) : level;
        set(Float.isNaN(start) ? last : start);
        settle();
    }

    void switchOff() {
        prefs.edit().putBoolean("on", false).apply();
        pause();
    }

    /** Lets go of everything. Android's own volume stays at the step it has. */
    void pause() {
        if (!on) return;
        on = false;
        main.removeCallbacksAndMessages(null);
        if (effect != null) {
            effect.close();
            effect = null;
        }
        effectWorks = true;
        gain = 0;
        watch();
        followAndroid();
        tell();
    }

    // ---------------------------------------------------------------------------------------------- the knob

    /** Moves the volume while the knob is turning. Follow the last one with {@link #settle}. */
    void set(float wanted) {
        level = Scale.clamp(wanted);
        if (on) apply();
        tell();
    }

    /** The knob has come to rest: remember the level, and rest the effect if it has nothing to do. */
    void settle() {
        if (!on) return;
        remember();
        main.removeCallbacks(restEffect);
        if (!scale.plan(level).needsEffect()) main.postDelayed(restEffect, REST_MS);
    }

    void nudge(int count) {
        if (level <= 0 && count < 0) return;
        set(scale.nudge(level, count));
        settle();
    }

    private void remember() {
        // Only the speaker's level is kept: headphones start from Android's own volume each time.
        if (output == Output.SPEAKER && level > 0) prefs.edit().putFloat("level", level).apply();
    }

    private void apply() {
        Scale.Plan plan = scale.plan(level);
        main.removeCallbacks(restEffect);
        int now = audio.getStreamVolume(MEDIA);
        step = plan.step;
        if (plan.step < now) {
            // Down: Android first, then the gain, so that the sound never jumps up in between.
            gain = plan.gainDb;
            setStep(plan.step);
            if (!main.hasCallbacks(applyGain)) main.postDelayed(applyGain, STEP_SETTLE_MS);
            return;
        }
        gain = plan.gainDb;
        if (plan.step > now) {
            main.removeCallbacks(applyGain);
            applyGain.run();
            setStep(plan.step);
        } else if (!main.hasCallbacks(applyGain)) {
            applyGain.run();
        }
    }

    private final Runnable applyGain = this::applyGain;

    private void applyGain() {
        if (!on) return;
        boolean works = effect != null && effect.set(gain);
        if (!works && SystemClock.elapsedRealtime() >= nextTry) {
            // Android's sound service has restarted, or something took the effect: once more with a new one.
            if (effect != null) effect.close();
            effect = GainEffect.open();
            works = effect != null && effect.set(gain);
            if (!works) nextTry = SystemClock.elapsedRealtime() + RETRY_MS;
        }
        if (works != effectWorks) {
            effectWorks = works;
            tell();
        }
    }

    private final Runnable restEffect = this::restEffect;

    private void restEffect() {
        if (on && effect != null && !scale.plan(level).needsEffect()) effect.rest();
    }

    private void setStep(int to) {
        try {
            audio.setStreamVolume(MEDIA, to, 0);
        } catch (SecurityException e) {
            Log.w(TAG, "Android kept its volume (Do not disturb)", e);
        }
        // Android can hold the volume back (its hearing warning with headphones, Do not disturb): follow what it really did.
        if (audio.getStreamVolume(MEDIA) == to) return;
        followAndroid();
        gain = 0;
        main.removeCallbacks(applyGain);
        main.post(applyGain);
    }

    // ---------------------------------------------------------------------------------------------- what others change

    /** The volume keys, another app or Android itself moved the volume: the knob goes exactly there. */
    private void followAndroid() {
        step = audio.getStreamVolume(MEDIA);
        level = scale.levelOfStep(step);
    }

    private void onAndroidVolume() {
        if (audio.getStreamVolume(MEDIA) == step) return;
        followAndroid();
        if (on) {
            main.removeCallbacks(applyGain);
            gain = 0;
            if (effect != null) effect.rest();
            remember();
        }
        tell();
    }

    private final BroadcastReceiver volumeChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            onAndroidVolume();
        }
    };

    private final AudioDeviceCallback outputs = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            outputsChanged();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            outputsChanged();
        }
    };

    private void outputsChanged() {
        if (currentOutput() == output) return;
        // Nobody wants the speaker's boost in their ears, not even for a moment.
        if (on && effect != null) effect.rest();
        main.removeCallbacks(switchOutput);
        main.postDelayed(switchOutput, OUTPUT_SETTLE_MS);
    }

    private final Runnable switchOutput = this::switchOutput;

    private void switchOutput() {
        findOutput();
        followAndroid();
        if (on && output == Output.SPEAKER) {
            set(prefs.getFloat("level", level));
            settle();
        } else {
            if (on) {
                gain = 0;
                if (effect != null) effect.rest();
            }
            tell();
        }
    }

    /** An app has started or stopped playing: the moment to see whether Android still has the effect. */
    private final AudioManager.AudioPlaybackCallback playing = new AudioManager.AudioPlaybackCallback() {
        @Override
        public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
            if (!on || main.hasCallbacks(applyGain) || !scale.plan(level).needsEffect()) return;
            if (effect == null || !effect.works(gain)) applyGain();
        }
    };

    private void watch() {
        boolean want = on || !listeners.isEmpty();
        if (want == watching) return;
        watching = want;
        if (want) {
            context.registerReceiver(volumeChanged, new IntentFilter(VOLUME_CHANGED));
            audio.registerAudioDeviceCallback(outputs, main);
            audio.registerAudioPlaybackCallback(playing, main);
        } else {
            context.unregisterReceiver(volumeChanged);
            audio.unregisterAudioDeviceCallback(outputs);
            audio.unregisterAudioPlaybackCallback(playing);
        }
    }

    // ---------------------------------------------------------------------------------------------- where the sound goes

    private void findOutput() {
        output = currentOutput();
        int type = output == Output.BLUETOOTH ? AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                : output == Output.WIRED ? AudioDeviceInfo.TYPE_WIRED_HEADPHONES : AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
        float[] db = new float[audio.getStreamMaxVolume(MEDIA) + 1];
        for (int i = 0; i < db.length; i++) {
            try {
                db[i] = audio.getStreamVolumeDb(MEDIA, i, type);
            } catch (RuntimeException e) {
                db[i] = Float.NaN;
            }
        }
        scale = new Scale(db);
    }

    private Output currentOutput() {
        Output found = Output.SPEAKER;
        for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                    return Output.BLUETOOTH;
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                    found = Output.WIRED;
                    break;
                default:
                    break;
            }
        }
        return found;
    }
}
