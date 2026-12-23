package com.pockyl.diegesis.impl.client.hands;

/** How far the player goes from the station their hands work at before it is left. Plain numbers. */
public final class HandReach {
    /** A station is left once the player's eyes are further than this from it, blocks. */
    public static final double LEFT_BEYOND = 3.5;
    /** One with a display used from further off is left only this much further than it was used from. */
    private static final double MARGIN = 1.0;

    private HandReach() {
    }

    /**
     * For a station with a display, opened from {@code from} blocks away: it is worked from there by pointing, and would else be left
     * in the very tick it opened.
     */
    public static double ofDisplay(double from) {
        return Math.max(LEFT_BEYOND, from + MARGIN);
    }
}
