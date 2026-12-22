package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/**
 * Hands drawn at a place a mod says and not where they are ({@code WorldHands.placeHand}): on the knob of a crank they turn.
 * A place holds for one frame, the same for both eyes; said no more, the drawn hand goes back to its own place over a moment.
 * Knows nothing of the client, so it is tested without one. {@link Hands} feeds it.
 */
public final class HandPlaces {
    /** How long the drawn hand takes to go back, in seconds. */
    public static final double BACK_SECONDS = 0.12;
    private static final int HANDS = InteractionHand.values().length;

    /** What was said since the last frame began. */
    private final Vec3[] asked = new Vec3[HANDS];
    /** Where each hand is drawn this frame; null when nobody places it. */
    private final Vec3[] placed = new Vec3[HANDS];
    /** How far from its own place each hand was drawn when it was last placed, and when that was; null once it is back. */
    private final Vec3[] away = new Vec3[HANDS];
    private final double[] placedAt = new double[HANDS];
    /** How much of that way is still left this frame, 1 to 0. */
    private final double[] left = new double[HANDS];

    /** The hand is to be drawn at a point of the world in the frame that begins next, or that is beginning now. */
    public void place(InteractionHand hand, Vec3 at) {
        asked[hand.ordinal()] = at;
    }

    /**
     * The hand is to be drawn at a point of the world in this frame already: said after {@link #frame}, but before anything of the
     * frame's first eye shows a hand (a station's own code placing a finger on its display).
     *
     * @param own as in {@link #frame}
     */
    public void placeNow(InteractionHand hand, Vec3 at, Vec3 own, double now) {
        int i = hand.ordinal();
        placed[i] = at;
        away[i] = at.subtract(own);
        placedAt[i] = now;
    }

    /** Whether a mod has the hand somewhere this frame. */
    public boolean isPlaced(InteractionHand hand) {
        return placed[hand.ordinal()] != null;
    }

    /**
     * Once a frame for each hand, before any eye is drawn.
     *
     * @param own where the hand is drawn when nobody places it; null while it is not tracked
     * @param now in seconds
     */
    public void frame(InteractionHand hand, Vec3 own, double now) {
        int i = hand.ordinal();
        placed[i] = own == null ? null : asked[i];
        asked[i] = null;
        if (own == null) {
            away[i] = null;
        } else if (placed[i] != null) {
            away[i] = placed[i].subtract(own);
            placedAt[i] = now;
        } else if (away[i] != null) {
            double gone = (now - placedAt[i]) / BACK_SECONDS;
            left[i] = 1.0 - gone * gone * (3.0 - 2.0 * gone);
            if (gone >= 1.0) {
                away[i] = null;
            }
        }
    }

    /** Where the hand is drawn this frame, {@code own} being its own place now. */
    public Vec3 drawn(InteractionHand hand, Vec3 own) {
        int i = hand.ordinal();
        if (placed[i] != null) {
            return placed[i];
        }
        return away[i] == null ? own : own.add(away[i].scale(left[i]));
    }
}
