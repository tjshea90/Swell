package com.tj.swell;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Keeps the level while other apps are in front. It exists only while Swell is switched on: Android would otherwise end
 * the process, and with it the gain. It does no work of its own; {@link Volume} reacts when something changes.
 */
public final class SwellService extends Service implements Volume.Listener {
    private static final String QUIETER = "quieter", LOUDER = "louder", OFF = "off";
    private static final String CHANNEL = "on";
    private static final int ID = 1;
    /** The notification follows the knob once it is still, not at every step of a turn. */
    private static final int SHOW_MS = 250;
    /** One press in the notification: half a percent while quiet, five percent above that. */
    private static final int PRESS = 5;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Volume volume;
    private String shown = "";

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
        if (QUIETER.equals(action)) volume.nudge(-PRESS);
        if (LOUDER.equals(action)) volume.nudge(PRESS);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        volume.remove(this);
        volume.pause();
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
