package com.tj.swell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScaleTest {
    private final Scale scale = new Scale(Scale.typical(15));

    /** The loudness that a level really gives: Android's step plus the effect's gain. */
    private static float loudness(Scale s, float[] db, float level) {
        Scale.Plan p = s.plan(level);
        return db[p.step] + p.gainDb;
    }

    @Test
    public void theWholeKnobOnlyEverGetsLouderAndNeverJumps() {
        for (int steps : new int[] {5, 7, 15, 25, 30, 150}) {
            float[] db = Scale.typical(steps);
            Scale s = new Scale(db);
            float biggestGap = 0;
            for (int i = 2; i <= steps; i++) biggestGap = Math.max(biggestGap, db[i] - db[i - 1]);
            float last = loudness(s, db, s.level(0));
            for (int i = 1; i <= 3000; i++) {
                float now = loudness(s, db, s.level(i / 3000f));
                assertTrue("falls at " + i + " with " + steps, now >= last - 0.001f);
                assertTrue("jumps at " + i + " with " + steps, now - last < 0.35f + biggestGap * 0.06f);
                last = now;
            }
        }
    }

    @Test
    public void theEndsAreWhereTheyShouldBe() {
        assertEquals(7.96f, scale.plan(250).gainDb, 0.01f);
        assertEquals(15, scale.plan(250).step);
        assertEquals(1, scale.plan(0.1f).step);
        assertEquals(-39.4f, scale.plan(0.1f).gainDb, 0.05f);
        assertEquals(250f, scale.level(1), 0.001f);
        assertEquals(0.1f, scale.level(0), 0.001f);
    }

    @Test
    public void belowTheMaximumTheEffectNeverAddsAnything() {
        for (float level = 0.1f; level <= 100f; level += 0.05f) assertTrue(scale.plan(level).gainDb <= 0f);
    }

    @Test
    public void losingTheEffectNeverSoundsLouderThanTheNextAndroidStep() {
        float[] db = Scale.typical(15);
        for (float level = 7f; level <= 100f; level += 0.05f) {
            Scale.Plan p = scale.plan(level);
            assertTrue(p.step == 1 || loudness(scale, db, level) >= db[p.step - 1] - 0.05f);
        }
    }

    @Test
    public void androidsOwnStepsNeedNoEffect() {
        for (int step = 1; step <= 15; step++) {
            Scale.Plan p = scale.plan(scale.levelOfStep(step));
            assertEquals(step, p.step);
            assertFalse("step " + step + " has " + p.gainDb, p.needsEffect());
        }
    }

    @Test
    public void positionAndLevelAreEachOthersInverse() {
        for (int i = 0; i <= 1000; i++) {
            assertEquals(i / 1000f, scale.position(scale.level(i / 1000f)), 0.0005f);
        }
        assertEquals(Scale.QUIET_END, scale.position(scale.lowest()), 0.0001f);
        assertEquals(Scale.NORMAL_END, scale.position(100), 0.0001f);
    }

    @Test
    public void smallStepsReachBothEndsAndStopAtTheTwoLandmarks() {
        int count = 0;
        boolean lowest = false, maximum = false;
        float level = 0.1f;
        while (level < Scale.MAX && count++ < 1000) {
            float next = scale.nudge(level, 1);
            assertTrue(level + " did not move", next > level);
            level = next;
            lowest |= Math.abs(level - scale.lowest()) < 0.0001f;
            maximum |= level == 100f;
        }
        assertEquals(250f, level, 0);
        assertTrue(lowest && maximum);
        assertTrue("only " + count + " steps", count > 300);
        int back = 0;
        while (level > Scale.MIN && back++ < 1000) {
            float next = scale.nudge(level, -1);
            assertTrue(level + " did not move back", next < level);
            level = next;
        }
        assertEquals(count, back, 2);
    }

    @Test
    public void quietHasManySteps() {
        int count = 0;
        for (float level = scale.lowest(); level > Scale.MIN; level = scale.nudge(level, -1)) count++;
        assertTrue("only " + count, count >= 60);
    }

    @Test
    public void labels() {
        assertEquals("3.4", scale.label(3.4f));
        assertEquals("7", scale.label(scale.lowest()));
        assertEquals("100", scale.label(100));
        assertEquals("250", scale.label(250));
        assertEquals("0.1", scale.label(0.1f));
        assertEquals("0", scale.label(0));
    }

    @Test
    public void aTabletThatReportsNonsenseGetsTheTypicalCurve() {
        float[] nonsense = new float[16];
        Scale s = new Scale(nonsense);
        assertEquals(scale.plan(50).gainDb, s.plan(50).gainDb, 0.0001f);
        nonsense[3] = Float.NaN;
        assertEquals(scale.plan(50).gainDb, new Scale(nonsense).plan(50).gainDb, 0.0001f);
    }
}
