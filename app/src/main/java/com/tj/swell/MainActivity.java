package com.tj.swell;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;

/** The one screen: the knob, and three keys under it. */
public final class MainActivity extends Activity implements Volume.Listener, KnobView.Turns {
    private Volume volume;
    private KnobView knob;
    private KeyView quieter, power, louder;
    private boolean drawn;

    @Override
    protected void onCreate(Bundle saved) {
        long a = System.nanoTime(); android.util.Log.i("Swell", "TIME process to onCreate " + (android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()) + " ms");
        super.onCreate(saved);
        volume = Volume.get(this);
        knob = new KnobView(this);
        knob.setTurns(this);
        quieter = new KeyView(this, KeyView.QUIETER, n -> nudge(-n));
        power = new KeyView(this, KeyView.POWER, n -> togglePower());
        louder = new KeyView(this, KeyView.LOUDER, this::nudge);
        Panel panel = new Panel();
        if (Build.VERSION.SDK_INT >= 35) {   // there the app is laid out behind the system bars
            panel.setBackgroundColor(Look.PANEL);
            panel.setOnApplyWindowInsetsListener((v, all) -> {
                Insets i = all.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(panel); android.util.Log.i("Swell", "TIME onCreate " + (System.nanoTime() - a) / 1000000f + " ms");
        getWindow().getDecorView().post(() -> android.util.Log.i("Swell", "TIME first frame laid out " + (System.nanoTime() - a) / 1000000f + " ms"));
    }

    /** The knob fills the panel; the keys sit where the drawing leaves room for them. */
    private final class Panel extends ViewGroup {
        Panel() {
            super(MainActivity.this);
            addView(knob);
            addView(quieter);
            addView(power);
            addView(louder);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l - getPaddingLeft() - getPaddingRight(), h = b - t - getPaddingTop() - getPaddingBottom();
            put(knob, w / 2f, h / 2f, w, h);
            float u = knob.unit(), x = knob.keysX(), y = knob.keysY();
            put(quieter, x - 130 * u, y, 34 * u * 2.62f, 34 * u * 2.62f);
            put(power, x, y, 46 * u * 2.62f, 46 * u * 2.62f);
            put(louder, x + 130 * u, y, 34 * u * 2.62f, 34 * u * 2.62f);
        }

        private void put(View v, float x, float y, float w, float h) {
            int l = Math.round(getPaddingLeft() + x - w / 2), t = Math.round(getPaddingTop() + y - h / 2);
            v.measure(MeasureSpec.makeMeasureSpec(Math.round(w), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(h), MeasureSpec.EXACTLY));
            v.layout(l, t, l + Math.round(w), t + Math.round(h));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Android may have ended the service while Swell was meant to be on.
        if (Volume.wantedOn(this) && !volume.isOn()) SwellService.goOn(this);
        drawn = false;
        volume.add(this);
        onVolume(volume);
        drawn = true;
    }

    @Override
    protected void onStop() {
        volume.remove(this);
        super.onStop();
    }

    // ---------------------------------------------------------------------------------------------- what the owner does

    private void togglePower() {
        if (volume.isOn()) {
            SwellService.switchOff(this);
        } else {
            askForNotification();
            SwellService.switchOn(this);
        }
    }

    @Override
    public void onTurn(float position) {
        float level = volume.scale().level(position);
        if (volume.isOn()) volume.set(level);
        else SwellService.switchOn(this, level);
    }

    @Override
    public void onTurnEnd() {
        volume.settle();
    }

    private void nudge(int count) {
        if (volume.isOn()) volume.nudge(count);
        else {
            SwellService.switchOn(this, volume.scale().nudge(volume.level(), count));
            volume.settle();
        }
    }

    /** With Swell in front, the tablet's volume keys turn the knob, past Android's own ends too. */
    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            nudge(code == KeyEvent.KEYCODE_VOLUME_UP ? 3 : -3);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        return code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || super.onKeyUp(code, e);
    }

    /** Android 13 and newer hide the notification with the Quieter, Louder and Turn off buttons until it is allowed. */
    private void askForNotification() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    // ---------------------------------------------------------------------------------------------- what the screen shows

    @Override
    public void onVolume(Volume v) {
        float position = v.scale().position(v.level());
        knob.show(position, v.isOn(), Words.level(this, v), Words.meaning(this, v), Words.output(this, v), drawn);
        power.show(v.isOn(), Look.color(position), drawn);
    }
}
