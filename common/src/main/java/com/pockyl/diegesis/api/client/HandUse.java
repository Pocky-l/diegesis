package com.pockyl.diegesis.api.client;

import net.minecraft.world.InteractionHand;

/**
 * What a tracked hand (VR) does in the world away from any station: a pet stroked, a device held and worked, food given from
 * the palm. Registered once with {@link WorldHands#register}; the hands of a player without VR never reach it.
 *
 * <p>A grip goes to the first of these that has something for it: a thing of a station at the palm or in the fist, then the
 * uses in the order they were registered, then the game and the VR mod as without the library. Once begun it stays with who
 * took it until the hand opens. Experimental, see {@link TrackedHand}.
 */
public interface HandUse {
    /**
     * Whether a grip of this hand would be this use's now: the VR mod then gives the library the button instead of the game.
     * Asked every tick while the hand is open and no station has a thing for it (not asked means no), and at times once more as
     * the hand shuts: answer only, change nothing here. Not asked while a screen of the game is open.
     */
    boolean wants(WorldHand hand);

    /**
     * Whether this hand is this use's whole, as with a device held in it: no station sees it (it hovers over nothing, opens
     * nothing, takes nothing off the inventory board), no other use is asked about it, and what it holds stays shown at a
     * station. Asked every tick while the hands are tracked. A hand that has hold of a thing of a station is taken once it let
     * go of it.
     */
    default boolean takesHand(InteractionHand hand) {
        return false;
    }

    /**
     * Whether the VR mod is to make nothing of this hand's swings now, as with a rod cast by swinging it or a pet stroked: no mob is
     * hit and no block hit or dug by the hand's movement, and a boat is not rowed by either hand's. The attack button works as
     * ever, and the other hand still hits. Asked every tick while the hands are tracked, whoever has the hand.
     */
    default boolean stillsSwing(InteractionHand hand) {
        return false;
    }

    /**
     * Whether the VR mod must not start eating, drinking or blowing what this hand holds when it comes near the face: a device is
     * looked at closely. The use button works as ever.
     */
    default boolean stillsUse(InteractionHand hand) {
        return false;
    }

    /** The hand shut, and the grip is this use's until {@link #release}. */
    default void press(WorldHand hand) {
    }

    /** Every tick while that grip is shut. */
    default void hold(WorldHand hand) {
    }

    /** That grip ended: the hand opened, is not tracked any more, or a screen of the game came up. Called once for every press. */
    default void release(InteractionHand hand) {
    }
}
