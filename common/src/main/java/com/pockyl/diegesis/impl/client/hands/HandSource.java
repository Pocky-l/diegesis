package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.world.InteractionHand;

/**
 * Something that knows where the local player's real hands are: a VR runtime, or a stand-in driven by a test. The
 * stations never ask what it is.
 */
public interface HandSource {
    /** Whether the hands are tracked right now (the player is in VR, standing, in a world). */
    boolean isTracking();

    /** Whether the player is in VR at all, also sitting with no hands tracked. */
    default boolean isVr() {
        return isTracking();
    }

    /** The hand as it is drawn this frame, or null when it is not tracked. */
    HandPose pose(InteractionHand hand);

    /** The button that shut the hand's grip, asked as it shuts. */
    default com.pockyl.diegesis.api.client.HandButton button(InteractionHand hand) {
        return com.pockyl.diegesis.api.client.HandButton.UNKNOWN;
    }

    /** Whether the hand's trigger is down in this frame, whatever else the hand holds down; null when the source cannot tell. */
    default Boolean triggerDown(InteractionHand hand) {
        return null;
    }

    /** A short buzz in the hand's controller; nothing where there is none. */
    default void pulse(InteractionHand hand, float seconds, float strength) {
    }

    /** A buzz of a pitch (hertz) where the controller can play one; else as {@link #pulse(InteractionHand, float, float)}. */
    default void pulse(InteractionHand hand, float seconds, float frequency, float strength) {
        pulse(hand, seconds, strength);
    }

    /** One of the named feels, at {@code share} of its strength. */
    default void feel(InteractionHand hand, com.pockyl.diegesis.api.client.HandFeel feel, float share) {
        pulse(hand, feel.seconds(), feel.frequency(), feel.strength() * share);
    }
}
