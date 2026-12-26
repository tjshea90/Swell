package com.tj.swell;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

/**
 * Keeps the level while other apps are in front. It exists only while Swell is switched on: Android would otherwise end
 * the process, and with it the gain. It does no work of its own; {@link Volume} reacts when something changes. Swiping
 * Swell away from the recent apps switches it off and ends the process.
 */
public final class SwellService extends Service implements Volume.Listener {
    private static final String QUIETER = "quieter", LOUDER = "louder", OFF = "off";
    private static final String CHANNEL = "on";
    private static final int ID = 1;
    /** The notification follows the knob once it is still, not at every step of a turn. */
    private static final int SHOW_MS = 250;
    /** After a swipe the process ends as soon as the screen has gone as well. */
    private static final int END_MS = 300, END_TRIES = 5;
    private static final String TAG = "Swell";
    /** One press in the notification: half a percent while quiet, five percent above that. */
    private static final int PRESS = 5;
    /** Sent when the Home key or the key for the recent apps is pressed, with one of the two reasons below. */
    private static final String CLOSE_DIALOGS = "android.intent.action.CLOSE_SYSTEM_DIALOGS";
    private static final String HOME = "homekey", RECENT_APPS = "recentapps";

    private final Handler main = new Handler(Looper.getMainLooper());
    private Volume volume;
    private String shown = "";
    private boolean listening, closed;

    // ---------------------------------------------------------------------------------------------- the switch

    static void switchOn(Context c) {
        Volume.get(c).switchOn();
        start(c);
    }

    static void switchOn(Context c, float level) {
        Volume.get(c).switchOn(level);
        start(c);
    }

    /** Android has ended the service while Swell was meant to be on. */
    static void goOn(Context c) {
        Volume.get(c).goOn();
        start(c);
    }

    private static void start(Context c) {
        c.startForegroundService(new Intent(c, SwellService.class));
        comeBackAfterRestart(c, true);
    }

    static void switchOff(Context c) {
        Volume.get(c).switchOff();
        c.stopService(new Intent(c, SwellService.class));
        comeBackAfterRestart(c, false);
    }

    /** The receiver for "tablet started" and "app updated" is only there while Swell is on: off, nothing is woken. */
    private static void comeBackAfterRestart(Context c, boolean yes) {
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, RestartReceiver.class),
                yes ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
    }

    // ---------------------------------------------------------------------------------------------- the service

    @Override
    public void onCreate() {
        volume = Volume.get(this);
        NotificationChannel channel =
                new NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Without an intent it is Android bringing back a service whose process has ended: not if the card went with it.
        if (intent == null && Volume.wantedOn(this) && Card.goneUnseen(this)) {
            Log.i(TAG, "closed together with its card");
            close();
            return START_NOT_STICKY;
        }
        // Started again by Android, or by a restart of the tablet: the level first, then the notification that shows it.
        if (Volume.wantedOn(this) && !volume.isOn()) volume.goOn();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, notification());
        }
        String action = intent == null ? null : intent.getAction();
        if (OFF.equals(action) || !Volume.wantedOn(this)) {
            switchOff(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        volume.add(this);
        listen();
        if (QUIETER.equals(action)) volume.nudge(-PRESS);
        if (LOUDER.equals(action)) volume.nudge(PRESS);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (listening) unregisterReceiver(keys);
        volume.remove(this);
        volume.pause();
        if (closed) main.postDelayed(() -> end(volume, END_TRIES), END_MS);
    }

    // ---------------------------------------------------------------------------------------------- swiped away

    @SuppressLint("UnspecifiedRegisterReceiverFlag")   // older versions do not know the flag, and need none
    private void listen() {
        if (listening) return;
        listening = true;
        IntentFilter f = new IntentFilter(CLOSE_DIALOGS);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(keys, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(keys, f);
    }

    private final BroadcastReceiver keys = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String why = i.getStringExtra("reason");
            if (RECENT_APPS.equals(why)) Card.listOpened();
            else if (HOME.equals(why)) Card.wentHome();
        }
    };

    /** Swell's card has left the list of recent apps. */
    @Override
    public void onTaskRemoved(Intent root) {
        if (!volume.isOn() && Volume.wantedOn(this)) {   // a new process: the last one has ended together with the card
            Log.i(TAG, "closed together with its card");
            close();
        } else if (!volume.isOn()) {
            return;
        } else if (Card.swiped(this)) {
            Log.i(TAG, "swiped away");
            close();
        } else {
            Log.i(TAG, "Android has tidied the recent apps: going on");
            Card.expect(this, false);
        }
    }

    /** Off, and out of memory too. */
    private void close() {
        closed = true;
        switchOff(this);
        stopSelf();
    }

    /** What Android does with every app that is swiped away, but not with one that has a service in the foreground. */
    private static void end(Volume volume, int tries) {
        if (volume.isOn()) return;   // opened again meanwhile
        if (!volume.isWatched()) Process.killProcess(Process.myPid());
        else if (tries > 0) new Handler(Looper.getMainLooper()).postDelayed(() -> end(volume, tries - 1), END_MS);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------------------------------------------------------------------------------------- the notification

    @Override
    public void onVolume(Volume v) {
        main.removeCallbacks(show);
        main.postDelayed(show, SHOW_MS);
    }

    private final Runnable show = () -> {
        if (volume.isOn() && !text().equals(shown)) {
            getSystemService(NotificationManager.class).notify(ID, notification());
        }
    };

    private String text() {
        return Words.level(this, volume) + "\n" + Words.meaning(this, volume);
    }

    private Notification notification() {
        shown = text();
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_status)
                .setColor(Look.color(volume.scale().position(volume.level())))
                .setContentTitle(Words.level(this, volume))
                .setContentText(Words.meaning(this, volume))
                .setContentIntent(open)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(action(QUIETER, R.string.quieter, R.drawable.ic_quieter))
                .addAction(action(LOUDER, R.string.louder, R.drawable.ic_louder))
                .addAction(action(OFF, R.string.turn_off, R.drawable.ic_off))
                .build();
    }

    private Notification.Action action(String what, int label, int icon) {
        PendingIntent p = PendingIntent.getService(this, 0,
                new Intent(this, SwellService.class).setAction(what), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), p).build();
    }
}
