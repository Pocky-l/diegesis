package com.pockyl.diegesis.impl.client.hands;

/** The inventory board that stays where it was hung ({@link HandsConfig#boardFollows} off). Plain numbers. */
public final class HandBoard {
    /** The body this far along the floor from where it stood as the board was hung has left it behind, in the player's metres. */
    private static final double REACH = 1.0;

    private HandBoard() {
    }

    /** Whether the player has gone out of the board's reach, {@code along} blocks from where they stood; it is hung anew then. */
    public static boolean isOutOfReach(double along, double worldScale) {
        return along > REACH * worldScale;
    }

    /** The heading in a room turned by {@code turn} that keeps the board at {@code worldHeading} in the world, radians. */
    public static double headingKept(double worldHeading, double turn) {
        return Math.IEEEremainder(worldHeading - turn, 2.0 * Math.PI);
    }
}
