package com.tj.swell;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CardTest {
    private static final long NEVER = Long.MAX_VALUE, SECOND = 1000, HOUR = 3_600_000;

    @Test
    public void aCardThatGoesWhileTheListIsOpenWasSwiped() {
        assertTrue(Card.byHand(true, true, 3 * HOUR));
        assertTrue(Card.byHand(true, true, NEVER));
        assertTrue(Card.byHand(false, true, 30 * HOUR));
    }

    @Test
    public void theTenthAppOnTheGoEditionIsNotASwipe() {
        assertFalse(Card.byHand(true, false, 2 * HOUR));
        assertFalse(Card.byHand(true, false, 61 * SECOND));
        assertFalse(Card.byHand(true, false, NEVER));          // Swell was started by a restart, and has no screen yet
    }

    @Test
    public void justLeftSwellIsTooSoonForAndroidToTidy() {
        assertTrue(Card.byHand(true, false, 0));
        assertTrue(Card.byHand(true, false, 20 * SECOND));
    }

    @Test
    public void otherEditionsTidyOnlyAfterSixHours() {
        assertTrue(Card.byHand(false, false, 5 * HOUR));
        assertFalse(Card.byHand(false, false, 7 * HOUR));
    }
}
