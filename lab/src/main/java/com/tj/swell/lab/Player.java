package com.tj.swell.lab;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.media.audiofx.Equalizer;
import android.os.IBinder;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Plays one steady sound the way an app would, for measuring what comes out of the emulator.
 * am start-foreground-service -n com.tj.swell.lab/.Player --es source track --ef db -20 --ei hz 1000 [--ez fx true]
 * Sources: track, fast, media, pool, alarm, notification, equalizer (of the sound that plays), volume, stop.
 */
public final class Player extends Service {
    private static final int RATE = 48000;
    private AudioTrack track;
    private MediaPlayer media;
    private SoundPool pool;
    private Equalizer equalizer;
    private int session;

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("lab", "lab", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "lab").setSmallIcon(android.R.drawable.ic_media_play).build());
        String source = i.getStringExtra("source");
        if ("volume".equals(source)) {   // what the volume panel would do: --ei stream 3 --ei step 7
            getSystemService(android.media.AudioManager.class).setStreamVolume(i.getIntExtra("stream", 3), i.getIntExtra("step", 7), 0);
            return START_NOT_STICKY;
        }
        if ("equalizer".equals(source)) {   // the playing app switches its own equalizer: --ez fx true or false
            if (equalizer == null && session != 0) equalizer = new Equalizer(0, session);
            if (equalizer != null) equalizer.setEnabled(i.getBooleanExtra("fx", false));
            return START_NOT_STICKY;
        }
        if (!i.getBooleanExtra("keep", false)) silence();
        if ("stop".equals(source)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            play(source, i.getFloatExtra("db", -20f), i.getIntExtra("hz", 1000), i.getBooleanExtra("fx", false));
            Log.i("SwellLab", "playing " + source);
        } catch (Exception e) {
            Log.e("SwellLab", "failed " + source, e);
        }
        return START_NOT_STICKY;
    }

    private void play(String source, float db, int hz, boolean fx) throws Exception {
        short[] pcm = tone(db, hz, RATE);
        session = 0;
        switch (source) {
            case "media": {
                media = new MediaPlayer();
                media.setAudioAttributes(use(AudioAttributes.USAGE_MEDIA));
                media.setDataSource(wav(pcm).getPath());
                media.setLooping(true);
                media.prepare();
                media.start();
                session = media.getAudioSessionId();
                break;
            }
            case "pool": {
                pool = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(use(AudioAttributes.USAGE_GAME)).build();
                pool.setOnLoadCompleteListener((p, sound, status) -> p.play(sound, 1, 1, 1, -1, 1));
                pool.load(wav(java.util.Arrays.copyOf(pcm, RATE)).getPath(), 1);
                break;
            }
            default: {
                int usage = "alarm".equals(source) ? AudioAttributes.USAGE_ALARM
                        : "notification".equals(source) ? AudioAttributes.USAGE_NOTIFICATION
                        : "fast".equals(source) ? AudioAttributes.USAGE_GAME : AudioAttributes.USAGE_MEDIA;
                boolean fast = "fast".equals(source);
                int rate = fast ? AudioTrack.getNativeOutputSampleRate(android.media.AudioManager.STREAM_MUSIC) : RATE;
                short[] sound = tone(db, hz, rate);
                AudioFormat f = new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build();
                int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack.Builder().setAudioAttributes(use(usage)).setAudioFormat(f)
                        .setBufferSizeInBytes(fast ? min : min * 4)
                        .setPerformanceMode(fast ? AudioTrack.PERFORMANCE_MODE_LOW_LATENCY : AudioTrack.PERFORMANCE_MODE_NONE)
                        .setTransferMode(AudioTrack.MODE_STREAM).build();
                Log.i("SwellLab", source + " got performance mode " + track.getPerformanceMode() + " at " + rate);
                session = track.getAudioSessionId();
                track.play();
                AudioTrack mine = track;
                Thread feeder = new Thread(() -> {
                    int at = 0;
                    while (mine.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                        int n = mine.write(sound, at, Math.min(2048, sound.length - at));
                        if (n < 0) break;
                        at = (at + n) % sound.length;
                    }
                });
                feeder.setPriority(Thread.MAX_PRIORITY);
                feeder.start();
            }
        }
        if (fx && session != 0) {
            equalizer = new Equalizer(0, session);
            equalizer.setEnabled(true);
            Log.i("SwellLab", "own equalizer on session " + session + ": " + equalizer.getEnabled());
        }
    }

    private static AudioAttributes use(int usage) {
        return new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    }

    /** One second, stereo: loops without a seam at any whole frequency. */
    private static short[] tone(float db, int hz, int rate) {
        short[] pcm = new short[rate * 2];
        double amp = 32767 * Math.pow(10, db / 20);
        for (int i = 0; i < rate; i++) {
            pcm[2 * i] = pcm[2 * i + 1] = (short) Math.round(amp * Math.sin(2 * Math.PI * hz * i / rate));
        }
        return pcm;
    }

    private File wav(short[] pcm) throws Exception {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 2).putInt(RATE).putInt(RATE * 4).putShort((short) 4).putShort((short) 16)
                .put("data".getBytes()).putInt(pcm.length * 2);
        for (short s : pcm) b.putShort(s);
        File f = new File(getCacheDir(), "tone.wav");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(b.array());
        }
        return f;
    }

    private void silence() {
        if (equalizer != null) equalizer.release();
        if (track != null) {
            track.pause();
            track.flush();
            track.release();
        }
        if (media != null) media.release();
        if (pool != null) pool.release();
        equalizer = null;
        track = null;
        media = null;
        pool = null;
    }

    @Override
    public void onDestroy() {
        silence();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
