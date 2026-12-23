package com.tj.swell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import java.nio.ByteBuffer;
import java.util.Random;

/**
 * The panel: the big number, the ring of dots and the knob.
 *
 * <p>Everything that does not move is drawn once into a bitmap. A turn of the knob then costs one gradient, a few hundred
 * dots and two bitmaps, and a still knob costs nothing: there is no animation that runs by itself.
 */
final class KnobView extends View {
    interface Turns {
        /** The knob is being turned to this position (0 to 1). */
        void onTurn(float position);

        void onTurnEnd();
    }

    /** The ring starts at seven o'clock and ends at five. */
    private static final float START = 120f, SWEEP = 300f;
    private static final int COLUMNS = 76, GRIPS = 120;
    /** Sizes in the drawing's own unit: the knob is 150 wide from its middle. */
    private static final float KNOB = 150f, RING = KNOB + 32f, SKIRT = 15f;
    /** The knob catches lightly at Android's lowest step and at its maximum; this much of a turn gets it past. */
    private static final float CATCH = 0.012f;
    /** Further in than this a finger turns the knob less than it moves around it. */
    private static final float GRIPPED = 90f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmaps = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density, fontScale;

    private boolean wide;
    private float unit, cx, cy, left, top;
    private Bitmap plate, grip, glow;
    /** The dots of the ring: x, y, radius and column. */
    private float[] dots;
    private int dotCount;

    private Turns turns;
    private boolean on;
    /** Where the knob belongs, where it is drawn, and how far the light is up. */
    private float target, position, light;
    private ValueAnimator move, fade;
    private String level = "", meaning = "", output = "";

    private boolean turning;
    private int finger;
    private float lastAngle, held;

    KnobView(Context c) {
        super(c);
        density = getResources().getDisplayMetrics().density;
        fontScale = Math.min(1.3f, getResources().getConfiguration().fontScale);
        number.setTypeface(font(R.font.numerals));
        text.setTypeface(font(R.font.text));
        setFocusable(true);
    }

    private Typeface font(int id) {
        return getResources().getFont(id);
    }

    void setTurns(Turns t) {
        turns = t;
    }

    // ---------------------------------------------------------------------------------------------- what to show

    void show(float to, boolean isOn, String level, String meaning, String output, boolean animate) {
        boolean newWords = !level.equals(this.level) || !meaning.equals(this.meaning) || !output.equals(this.output);
        this.level = level;
        this.meaning = meaning;
        this.output = output;
        if (newWords) {
            setContentDescription(getResources().getString(R.string.knob) + ", " + level + ", " + meaning);
            invalidate();
        }
        if (isOn != on) {
            on = isOn;
            float goal = on ? 1f : 0f;
            if (fade != null) fade.cancel();
            if (animate) {
                fade = ValueAnimator.ofFloat(light, goal).setDuration(420);
                fade.setInterpolator(new DecelerateInterpolator(1.6f));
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
        if (to != target || !animate) {
            target = to;
            if (move != null) move.cancel();
            float way = Math.abs(target - position);
            if (animate && !turning && way > 0.0005f) {
                move = ValueAnimator.ofFloat(position, target).setDuration((long) (90 + 330 * Math.min(1f, way * 2)));
                move.setInterpolator(new DecelerateInterpolator(1.4f));
                move.addUpdateListener(a -> {
                    position = (float) a.getAnimatedValue();
                    invalidate();
                });
                move.start();
            } else {
                position = target;
                invalidate();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- layout

    /** Where the row of keys goes: its middle and the space it has. */
    float keysX() {
        return wide ? left + 200 * unit : getWidth() / 2f;
    }

    float keysY() {
        return wide ? top + 405 * unit : top + 800 * unit;
    }

    float unit() {
        return unit;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w == 0 || h == 0) return;
        wide = w > h;
        // The drawing is made for the tablet: 565 x 892 upright, 963 x 490 on its side. Anything else scales it.
        float dw = wide ? 940 : 565, dh = wide ? 486 : 880;
        unit = Math.min(w / dw, h / dh);
        left = (w - dw * unit) / 2;
        top = (h - dh * unit) / 2;
        cx = left + (wide ? 640 : 268.5f) * unit;
        cy = top + (wide ? 238 : 470) * unit;
        makeDots();
        makeBitmaps(w, h);
    }

    private static float outer(float t) {
        return 7 + (float) Math.pow(t, 1.55) * 78;
    }

    private void makeDots() {
        dots = new float[COLUMNS * 8 * 4];
        dotCount = 0;
        for (int i = 0; i < COLUMNS; i++) {
            float t = i / (COLUMNS - 1f), edge = outer(t);
            float gap = 9 + 6 * (float) Math.pow(t, 0.6), size = 2.3f + 3.6f * t;
            double a = Math.toRadians(START + SWEEP * t);
            for (float r = 0; r <= edge; r += gap) {
                float dot = size * (float) Math.sqrt(Math.min(1, (edge - r) / gap + 0.25f));
                if (dot < 0.8f) break;
                int k = dotCount++ * 4;
                dots[k] = cx + (RING + r) * unit * (float) Math.cos(a);
                dots[k + 1] = cy + (RING + r) * unit * (float) Math.sin(a);
                dots[k + 2] = dot * unit;
                dots[k + 3] = i;
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- what never moves

    private static long t0;
    private static void tick(String what) { long n = System.nanoTime(); android.util.Log.i("Swell", "TIME " + what + " " + (n - t0) / 10000 / 100f + " ms"); t0 = System.nanoTime(); }
    private void makeBitmaps(int w, int h) {
        t0 = System.nanoTime();
        plate = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(plate);
        c.translate(cx, cy);
        c.scale(unit, unit);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

        // The dots that are not lit.
        p.setColor(Color.WHITE);
        p.setAlpha(22);
        for (int i = 0; i < dotCount; i++) {
            c.drawCircle((dots[i * 4] - cx) / unit, (dots[i * 4 + 1] - cy) / unit, dots[i * 4 + 2] / unit, p);
        }
        mark(c, p, Scale.QUIET_END, R.string.mark_lowest);
        mark(c, p, Scale.NORMAL_END, R.string.mark_maximum);
        mark(c, p, 1f, R.string.mark_boost);

        tick("dots");
        // The knob's shadow, its dark skirt, its bright edge and its turned face.
        p.setColor(Color.BLACK);
        p.setShader(new RadialGradient(0, 24, KNOB * 1.3f, new int[] {0xE6000000, 0xD9000000, 0}, new float[] {0, .58f, 1},
                Shader.TileMode.CLAMP));
        c.drawCircle(0, 24, KNOB * 1.3f, p);
        p.setShader(null);
        p.setColor(0xFF0A0B0C);
        c.drawCircle(0, 0, KNOB + 4, p);

        float edge = KNOB - SKIRT;
        p.setShader(new LinearGradient(-edge * .5f, -edge, edge * .4f, edge,
                new int[] {0xFFE4E7EA, 0xFF6C7075, 0xFF26282B, 0xFF83878D}, new float[] {0, .35f, .7f, 1},
                Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, edge, p);

        tick("shadow, skirt, edge");
        float face = edge - 4;
        int[] grey = {96, 70, 40, 30, 44, 66, 88, 64, 42, 29, 42, 72, 96};
        float[] at = {0, .06f, .14f, .25f, .36f, .44f, .5f, .56f, .64f, .75f, .86f, .94f, 1};
        int[] metal = new int[grey.length];
        for (int i = 0; i < grey.length; i++) metal[i] = Color.rgb(grey[i], grey[i] + 2, grey[i] + 6);
        c.save();
        c.rotate(-121.5f);
        p.setShader(new SweepGradient(0, 0, metal, at));
        c.drawCircle(0, 0, face, p);
        c.restore();
        p.setShader(null);
        tick("sweep");
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.6f);
        Random groove = new Random(7);
        for (float r = 6; r < face; r += 2.1f) {
            p.setColor(groove.nextBoolean() ? 0x0EFFFFFF : 0x12000000);
            c.drawCircle(0, 0, r, p);
        }
        tick("grooves");
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(0, 0, face, new int[] {0x4D000000, 0, 0, 0x47000000}, new float[] {0, .5f, .82f, 1},
                Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, face, p);

        // The grip turns with the knob, the light on it does not: the ribs here, their shine is added in onDraw.
        int size = (int) Math.ceil((KNOB + 1) * 2 * unit);
        grip = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8);
        Canvas g = new Canvas(grip);
        g.translate(size / 2f, size / 2f);
        g.scale(unit, unit);
        Paint rib = new Paint(Paint.ANTI_ALIAS_FLAG);
        rib.setStrokeWidth((float) (KNOB * 2 * Math.PI / GRIPS * .52));
        for (int i = 0; i < GRIPS; i++) {
            g.drawLine(KNOB - SKIRT, 0, KNOB, 0, rib);
            g.rotate(360f / GRIPS);
        }

        tick("shade and grip");
        // The light on the panel, as a mask with a little noise in it: a slow gradient this dark shows rings otherwise.
        glow = Bitmap.createBitmap((w + 1) / 2, (h + 1) / 2, Bitmap.Config.ALPHA_8);
        Canvas l = new Canvas(glow);
        l.scale(.5f, .5f);
        Paint soft = new Paint();
        soft.setShader(new RadialGradient(cx, cy, 470 * unit,
                new int[] {0xF0000000, 0xF0000000, 0x9C000000, 0x54000000, 0x20000000, 0x08000000, 0},
                new float[] {0, .19f, .34f, .49f, .68f, .84f, 1}, Shader.TileMode.CLAMP));
        l.drawPaint(soft);
        soft.setShader(new BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        soft.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        l.setMatrix(null);
        l.drawPaint(soft);
        shine = new SweepGradient(0, 0, shades(), null);
        tick("glow");
    }

    private static Bitmap noise() {
        Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);
        byte[] grain = new byte[b.getRowBytes() * 64];
        Random r = new Random(1);
        for (int i = 0; i < grain.length; i++) grain[i] = (byte) r.nextInt(13);
        b.copyPixelsFromBuffer(ByteBuffer.wrap(grain));
        return b;
    }

    /** How the room's light falls on the grip all around: brightest at the top left. */
    private static int[] shades() {
        int[] s = new int[37];
        for (int i = 0; i < s.length; i++) {
            double facing = .5 + .5 * Math.cos(Math.toRadians(i * 10) + Math.PI / 2 + .5);
            int v = (int) (28 + 128 * Math.pow(facing, 2.2));
            s[i] = Color.rgb(v, v + 1, v + 4);
        }
        return s;
    }

    private void mark(Canvas c, Paint p, float t, int word) {
        double a = Math.toRadians(START + SWEEP * t);
        float x = (float) Math.cos(a), y = (float) Math.sin(a), r = RING + outer(t) + 9;
        p.setColor(Look.ink(.5f));
        p.setStrokeWidth(1.6f);
        c.drawLine(x * r, y * r, x * (r + 12), y * (r + 12), p);
        text.setTextSize(16.5f);
        text.setColor(Look.ink(.72f));
        text.setTextAlign(Math.abs(x) < .35f ? Paint.Align.CENTER : x < 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
        float down = y > .5f ? 16 : y < -.5f ? 0 : 5;
        c.drawText(getResources().getString(word), x * (r + 19), y * (r + 19) + down, text);
    }

    // ---------------------------------------------------------------------------------------------- drawing

    private SweepGradient shine;
    private final Matrix gripLight = new Matrix();

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Look.PANEL);
        if (plate == null) return;
        int color = Look.color(position);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);

        if (light > 0) {
            bitmaps.setColor(Look.fade(color, .19f * light));
            c.save();
            c.scale(2, 2);
            c.drawBitmap(glow, 0, 0, bitmaps);
            c.restore();
        }
        bitmaps.setColor(Color.BLACK);
        c.drawBitmap(plate, 0, 0, bitmaps);

        drawDots(c);
        drawKnob(c, color);
        drawWords(c, color);
    }

    private void drawDots(Canvas c) {
        if (light <= 0) return;
        float end = position * light * (COLUMNS - 1);
        for (int i = 0; i < dotCount; i++) {
            int k = i * 4;
            float lit = end - dots[k + 3] + 1;
            if (lit <= 0) return;   // the dots are in order
            float head = Math.max(0, 1 - Math.abs(end - dots[k + 3]) / 3);
            int color = Look.mix(Look.color(dots[k + 3] / (COLUMNS - 1)), Color.WHITE, head * .55f);
            paint.setColor(Look.fade(color, Math.min(1, lit) * light));
            c.drawCircle(dots[k], dots[k + 1], dots[k + 2], paint);
        }
    }

    private void drawKnob(Canvas c, int color) {
        float turn = START + SWEEP * position;
        c.save();
        c.translate(cx, cy);

        c.save();
        c.rotate(turn);
        paint.setColor(Color.BLACK);
        paint.setShader(shine);
        c.translate(-grip.getWidth() / 2f, -grip.getHeight() / 2f);
        gripLight.setRotate(-turn);
        gripLight.postTranslate(grip.getWidth() / 2f, grip.getHeight() / 2f);
        shine.setLocalMatrix(gripLight);
        c.drawBitmap(grip, 0, 0, paint);
        paint.setShader(null);
        c.restore();

        c.scale(unit, unit);
        c.rotate(turn);
        float to = KNOB - SKIRT - 4 - 13, from = to - 33;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xA6000000);
        paint.setStrokeWidth(9);
        c.drawLine(from, 0, to, 0, paint);
        paint.setColor(Look.fade(color, .25f * light));
        paint.setStrokeWidth(16);
        if (light > 0) c.drawLine(from, 0, to, 0, paint);
        paint.setColor(Look.mix(0xFF8B8F94, Look.mix(color, Color.WHITE, .35f), light));
        paint.setStrokeWidth(5);
        c.drawLine(from, 0, to, 0, paint);
        c.restore();
    }

    private void drawWords(Canvas c, int color) {
        c.save();
        c.translate(left, top);
        c.scale(unit, unit);
        float grow = 1 + (fontScale - 1) * .5f;

        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(17.5f * grow);
        text.setColor(Look.ink(.9f));
        c.drawText(getResources().getString(R.string.app_name), 35, 42, text);
        text.setTextAlign(wide ? Paint.Align.LEFT : Paint.Align.RIGHT);
        text.setColor(Look.ink(.62f));
        c.drawText(output, wide ? 100 : 530, 42, text);

        String digits = level.substring(0, Math.max(0, level.length() - 1));
        float base = wide ? 208 : 172;
        number.setTextSize(136);
        number.setColor(Look.ink(.45f + .55f * light));
        c.drawText(digits, 28, base, number);
        float end = 28 + number.measureText(digits) + 10;
        number.setTextSize(52);
        number.setColor(Look.mix(0xFF6E6F70, color, light));
        c.drawText("%", end, base, number);

        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(17.5f * grow);
        text.setColor(Look.ink(.78f));
        float line = base + 36, widest = wide ? 330 : 495;
        for (String rest = meaning; !rest.isEmpty(); line += 25 * grow) {
            int n = text.breakText(rest, true, widest, null);
            if (n < rest.length()) n = Math.max(1, rest.lastIndexOf(' ', n));
            c.drawText(rest, 0, n, 35, line, text);
            rest = rest.substring(n).trim();
        }
        c.restore();
    }

    // ---------------------------------------------------------------------------------------------- turning

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (reach(e, 0) > RING + 88) return false;
                turning = true;
                if (move != null) move.cancel();
                position = target;
                invalidate();
                follow(e, 0);
                held = 0;
                return true;
            case MotionEvent.ACTION_MOVE:
                int i = turning ? e.findPointerIndex(finger) : -1;
                if (i < 0) return turning;
                float angle = angle(e, i), d = angle - lastAngle;
                if (d > 180) d -= 360;
                if (d < -180) d += 360;
                lastAngle = angle;
                // Close to the middle a small move is a large angle: the knob should not run away there.
                float r = reach(e, i);
                if (r < GRIPPED) d *= r / GRIPPED;
                turnBy(d / SWEEP);
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                // The finger that turned it has gone: another one goes on from where it is, without a jump.
                int gone = e.getActionIndex();
                if (turning && e.getPointerId(gone) == finger) follow(e, gone == 0 ? 1 : 0);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!turning) return false;
                turning = false;
                if (turns != null) turns.onTurnEnd();
                return true;
            default:
                return turning;
        }
    }

    private void follow(MotionEvent e, int index) {
        finger = e.getPointerId(index);
        lastAngle = angle(e, index);
    }

    private float angle(MotionEvent e, int index) {
        return (float) Math.toDegrees(Math.atan2(e.getY(index) - cy, e.getX(index) - cx));
    }

    private float reach(MotionEvent e, int index) {
        return (float) Math.hypot(e.getX(index) - cx, e.getY(index) - cy) / unit;
    }

    private void turnBy(float d) {
        if (d == 0) return;
        float from = target;
        for (float notch : new float[] {Scale.QUIET_END, Scale.NORMAL_END}) {
            if (Math.abs(from - notch) < 0.0001f) {
                held += d;
                if (Math.abs(held) < CATCH) return;
                d = held - Math.signum(held) * CATCH;
                held = 0;
            }
        }
        float to = Math.max(0, Math.min(1, from + d));
        for (float notch : new float[] {Scale.QUIET_END, Scale.NORMAL_END}) {
            if ((from < notch - 0.0001f && to >= notch) || (from > notch + 0.0001f && to <= notch)) {
                to = notch;
                held = 0;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        }
        if (to != from && turns != null) turns.onTurn(to);
    }

    // ---------------------------------------------------------------------------------------------- screen readers

    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.SeekBar.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, 100, Math.round(target * 100)));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle args) {
        boolean more = action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        if (more || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            if (turns != null) {
                turns.onTurn(Math.max(0, Math.min(1, target + (more ? .02f : -.02f))));
                turns.onTurnEnd();
            }
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
