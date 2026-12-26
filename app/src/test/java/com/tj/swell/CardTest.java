package com.tj.swell;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CardTest {
    private static final long NEVER = Long.MAX_VALUE, SECOND = 1000, HOUR = 3_600_000;

    @Test
    public void aCardThatGoesWhileTheListIsOpenWasSwiped() {
        assertTrue(Card.byHand(true, 2 * SECOND, 3 * HOUR));
        assertTrue(Card.byHand(true, 90 * SECOND, NEVER));
        assertTrue(Card.byHand(false, 2 * SECOND, 30 * HOUR));
    }

    @Test
    public void theTenthAppOnTheGoEditionIsNotASwipe() {
        assertFalse(Card.byHand(true, NEVER, 2 * HOUR));       // from the home screen
        assertFalse(Card.byHand(true, NEVER, 61 * SECOND));
        assertFalse(Card.byHand(true, HOUR, 2 * HOUR));        // the list was open once, long ago
        assertFalse(Card.byHand(true, NEVER, NEVER));          // Swell was started by a restart, and has no screen yet
    }

    @Test
    public void justLeftSwellIsTooSoonForAndroidToTidy() {
        assertTrue(Card.byHand(true, NEVER, 0));
        assertTrue(Card.byHand(true, NEVER, 20 * SECOND));
    }

    @Test
    public void otherEditionsTidyOnlyAfterSixHours() {
        assertTrue(Card.byHand(false, NEVER, 5 * HOUR));
        assertFalse(Card.byHand(false, NEVER, 7 * HOUR));
    }
}
