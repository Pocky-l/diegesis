package com.pockyl.diegesis.impl.client.hands;

/**
 * Whether a tracked hand opens the station of a block not open yet. Plain values: {@code openNear} is the player's setting
 * ({@link HandsConfig#openNear}), {@code byTouch} the station type's own wish ({@code StationType.Builder.opensByTouch}),
 * {@code left} that its own code has just left it. A use of the block opens a station whatever is said here.
 */
public final class HandOpening {
    /**
     * A station that waits to be asked hears a grip this near its block, in blocks from the palm to the block's box: further off
     * the grip is the game's.
     */
    public static final double ASK_WITHIN = 0.25;

    private HandOpening() {
    }

    /** Whether the station waits to be asked: neither a hand coming near nor the player stepping up to it opens it. */
    public static boolean waits(boolean openNear, boolean byTouch, boolean left) {
        return !openNear || byTouch || left;
    }

    /**
     * Whether a finger put into the block asks for the station. With {@code openNear} off only where the station is made for it:
     * at any other block a hand held out while walking up to it would open it again.
     */
    public static boolean hearsFinger(boolean openNear, boolean byTouch, boolean left) {
        return byTouch || openNear && left;
    }

    /**
     * Whether the hand opens it now.
     *
     * @param waits    {@link #waits}
     * @param working  another station is open for the hands already
     * @param shut     the hand shut in this tick
     * @param poked    its finger came into the block in this tick, where that is heard ({@link #hearsFinger})
     * @param atNode   it is at a part of the station's scene, which may stand out of the block
     * @param distance blocks from the palm to the block's box
     */
    public static boolean opens(boolean waits, boolean working, boolean shut, boolean poked, boolean atNode, double distance) {
        return waits ? poked || shut && (atNode || distance <= ASK_WITHIN) : !working || shut;
    }
}
