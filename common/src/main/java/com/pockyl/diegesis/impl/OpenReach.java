package com.pockyl.diegesis.impl;

/**
 * How far from a station's block the player may be for it to open, by the distance between the eyes and the block's middle where
 * they are in the world.
 */
public final class OpenReach {
    /**
     * A use the game let through opens a menu station from wherever it was made, but not from further than this (blocks). Physics
     * mods (Valkyrien Skies, Create: Interactive) keep a ship's blocks in a far corner of the level and only draw them at the
     * ship: such a block can be used from beside the ship, and the camera would fly millions of blocks to where it is kept, with
     * nothing round it to draw. More than any reach a player is given, less than any such corner is away.
     */
    public static final double SAME_PLACE = 64.0;

    private OpenReach() {
    }

    /**
     * Whether a station opens for a player {@code distanceSqr} (squared) from its block.
     *
     * @param reach  the station's own reach
     * @param byGame the game's reach decides, not the station's: the block was used, and its station opens on every such use
     */
    public static boolean opens(double distanceSqr, double reach, boolean byGame) {
        double limit = byGame ? Math.max(reach, SAME_PLACE) : reach;
        return distanceSqr <= limit * limit;
    }
}
