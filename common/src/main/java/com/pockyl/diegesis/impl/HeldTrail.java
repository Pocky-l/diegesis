package com.pockyl.diegesis.impl;

import net.minecraft.world.phys.Vec3;

/**
 * How far another player has carried their held scene, glided between the places the server tells of, over as many ticks as the
 * game glides a player: the scene stays before their face as this client sees them.
 */
public final class HeldTrail {
    /** Ticks a move takes, as the game's own for a living entity. */
    private static final int STEPS = 3;
    /** A move longer than this (blocks) is no walk or flight: the scene is there at once. */
    private static final double JUMP = 16.0;

    private Vec3 before = Vec3.ZERO;
    private Vec3 now = Vec3.ZERO;
    private Vec3 target = Vec3.ZERO;
    private int steps;

    /** The scene is {@code moved} blocks from where it opened. */
    public void towards(Vec3 moved) {
        if (moved.equals(target)) {
            return;
        }
        target = moved;
        steps = STEPS;
        if (moved.distanceToSqr(now) > JUMP * JUMP) {
            before = moved;
            now = moved;
            steps = 0;
        }
    }

    public void tick() {
        before = now;
        if (steps > 0) {
            now = now.add(target.subtract(now).scale(1.0 / steps));
            steps--;
        }
    }

    /** How far the scene is from where it opened, {@code partialTick} of the way through this tick. */
    public Vec3 at(float partialTick) {
        return before.equals(now) ? now : before.lerp(now, partialTick);
    }

    public void reset() {
        before = Vec3.ZERO;
        now = Vec3.ZERO;
        target = Vec3.ZERO;
        steps = 0;
    }
}
