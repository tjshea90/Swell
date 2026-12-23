package com.tj.swell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** A round key on the panel: quieter, power, louder. The two volume keys repeat while they are held. */
final class KeyView extends View {
    static final int QUIETER = 0, POWER = 1, LOUDER = 2;

    interface Press {
        /** @param count 1 for a press; while a key is held, how many steps to take at once. */
        void onPress(int count);
    }

    private static final int FIRST_REPEAT_MS = 420, REPEAT_MS = 70;

    private final int kind;
    private final Press press;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader shadow, rim, rimDown, cap, capDown;
    private float light;
    private int color = Color.WHITE;
    private ValueAnimator fade;
    private int repeats;

    KeyView(Context c, int kind, Press press) {
        super(c);
        this.kind = kind;
        this.press = press;
        setFocusable(true);
        setClickable(true);
        setHapticFeedbackEnabled(true);
        setOnClickListener(v -> press.onPress(1));
        if (kind != POWER) setContentDescription(getResources().getString(kind == LOUDER ? R.string.louder : R.string.quieter));
    }

    /** Lights the power key, or puts it out. The other two look the same at every level. */
    void show(boolean on, int color, boolean animate) {
        if (color != this.color) {
            this.color = color;
            invalidate();
        }
        setContentDescription(getResources().getString(on ? R.string.turn_off : R.string.turn_on));
        if (on == isSelected() && animate) return;
        setSelected(on);
        if (fade != null) fade.cancel();
        float goal = on ? 1f : 0f;
        if (animate) {
            fade = ValueAnimator.ofFloat(light, goal).setDuration(260);
            fade.addUpdateListener(a -> {
                light = (float) a.getAnimatedValue();
                invalidate();
            });
            fade.start();
        } else {
            light = goal;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float r = radius();
        shadow = new RadialGradient(0, r * .1f, r * 1.2f, new int[] {0xD9000000, 0xCC000000, 0}, new float[] {0, .72f, 1},
                Shader.TileMode.CLAMP);
        rim = line(r, 0xFF74787D, 0xFF2B2D31, 0xFF1A1B1E);
        rimDown = line(r, 0xFF1A1B1E, 0xFF2B2D31, 0xFF5A5E63);
        cap = line(r, 0xFF2C2E32, 0xFF232528, 0xFF1C1E21);
        capDown = line(r, 0xFF17181B, 0xFF1C1E21, 0xFF222427);
    }

    private static Shader line(float r, int... colors) {
        return new LinearGradient(0, -r, 0, r, colors, null, Shader.TileMode.CLAMP);
    }

    /** The view is larger than the key it draws, to give its shadow and the finger room. */
    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2.62f;
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float r = radius(), u = r / 34;
        boolean down = isPressed();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        if (!down) {
            paint.setShader(shadow);
            c.drawCircle(0, r * .1f, r * 1.2f, paint);
        }
        paint.setShader(down ? rimDown : rim);
        c.drawCircle(0, 0, r, paint);
        paint.setShader(down ? capDown : cap);
        c.drawCircle(0, 0, r - 1.6f * u, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (isFocused() && !isInTouchMode()) {
            paint.setColor(Look.INK);
            paint.setStrokeWidth(2 * u);
            c.drawCircle(0, 0, r + 5 * u, paint);
        }
        if (kind == POWER) {
            u = r / 46;
            paint.setColor(Look.mix(0xFF3A3C40, color, light));
            paint.setStrokeWidth(2.6f * u);
            c.drawCircle(0, 0, 38 * u, paint);
            paint.setColor(Look.mix(0xFFB9B7B2, Look.mix(color, Color.WHITE, .45f), light));
            paint.setStrokeWidth(3.2f * u);
            c.drawArc(-12.5f * u, -11.5f * u, 12.5f * u, 13.5f * u, -56, 292, false, paint);
            c.drawLine(0, -15.5f * u, 0, -3 * u, paint);
        } else {
            paint.setColor(Look.ink(.9f));
            paint.setStrokeWidth(2.7f * u);
            c.drawLine(-10.5f * u, 0, 10.5f * u, 0, paint);
            if (kind == LOUDER) c.drawLine(0, -10.5f * u, 0, 10.5f * u, paint);
        }
    }

    // ---------------------------------------------------------------------------------------------- holding a key

    private final Runnable repeat = new Runnable() {
        @Override
        public void run() {
            if (!isPressed()) return;
            repeats++;
            press.onPress(repeats < 14 ? 1 : repeats < 34 ? 2 : 4);
            postDelayed(this, REPEAT_MS);
        }
    };

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        boolean handled = super.onTouchEvent(e);
        if (kind == POWER) return handled;
        int what = e.getActionMasked();
        if (what == MotionEvent.ACTION_DOWN) {
            repeats = 0;
            postDelayed(repeat, FIRST_REPEAT_MS);
        } else if (what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(repeat);
        }
        return handled;
    }

    @Override
    public boolean performClick() {
        // The end of a hold is not one press more.
        if (repeats > 0) {
            repeats = 0;
            return true;
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        return super.performClick();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(repeat);
        super.onDetachedFromWindow();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return kind == POWER ? android.widget.Switch.class.getName() : android.widget.Button.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (kind == POWER) {
            info.setCheckable(true);
            info.setChecked(isSelected());
        }
    }
}
