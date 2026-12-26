package com.tj.swell;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Swell's card in the list of recent apps. The owner swiping it away means "close, and sleep": the same as switching off.
 *
 * <p>Android calls {@code onTaskRemoved} for that, but also when it tidies the list by itself. The Go edition keeps nine
 * cards: with the tenth app opened after Swell, Swell's card goes, and nobody has closed anything. The call does not say
 * which of the two it was, so {@link #byHand} works it out. Where this was read in Android's source: docs/SOUND.md.
 */
final class Card {
    /** A card is swiped away soon after the list was opened, or was still flying off when Home was pressed. */
    private static final long LIST_MS = 2 * 60_000, FLIES_OFF_MS = 1000;
    /** Nobody opens nine other apps in less than this. Android's other editions leave a card alone for six hours. */
    private static final long GO_TIDIES_MS = 60_000, OTHERS_TIDY_MS = 6 * 3_600_000L;

    /** Until when a card that goes was swiped from the list of recent apps. */
    private static long listUntil;
    /** When Swell's screen was left, 0 while it is in front, or -1 if it has not been opened in this process. */
    private static long screenLeft = -1;

    private Card() {}

    static void listOpened() {
        listUntil = SystemClock.elapsedRealtime() + LIST_MS;
    }

    static void wentHome() {
        listUntil = Math.min(listUntil, SystemClock.elapsedRealtime() + FLIES_OFF_MS);
    }

    static void screenOpened(Context c) {
        screenLeft = 0;
        expect(c, true);
    }

    static void screenLeft() {
        screenLeft = SystemClock.elapsedRealtime();
    }

    /** Swell's card has gone: was that the owner's hand? */
    static boolean swiped(Context c) {
        long now = SystemClock.elapsedRealtime();
        return byHand(c.getSystemService(ActivityManager.class).isLowRamDevice(),
                now < listUntil,
                screenLeft < 0 ? Long.MAX_VALUE : screenLeft == 0 ? 0 : now - screenLeft);
    }

    /**
     * @param go        this is Android's Go edition
     * @param list      the list of recent apps was opened just now
     * @param sinceSeen how long ago Swell's screen was in front
     */
    static boolean byHand(boolean go, boolean list, long sinceSeen) {
        return list || sinceSeen < (go ? GO_TIDIES_MS : OTHERS_TIDY_MS);
    }

    // ------------------------------------------------------------------------ when the process was ended with the card

    /** Notes whether Swell has a card, for {@link #goneUnseen}. */
    static void expect(Context c, boolean card) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean("card", false) != card) p.edit().putBoolean("card", card).apply();
    }

    static boolean there(Context c) {
        return !c.getSystemService(ActivityManager.class).getAppTasks().isEmpty();
    }

    /** Some tablets end an app's process with its card, and Swell is not told. The card is then simply missing. */
    static boolean goneUnseen(Context c) {
        return prefs(c).getBoolean("card", false) && !there(c);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("swell", Context.MODE_PRIVATE);
    }
}
