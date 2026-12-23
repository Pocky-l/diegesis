package com.pockyl.diegesis.api.client;

/**
 * The button a tracked hand (VR) shut its grip with ({@link WorldHands#button}). Both make the same grip everywhere in the library; a
 * mod that has two things to do with a hand asks which one it was, and has to have a sensible answer for {@link #UNKNOWN}: the
 * player may have bound something else, or the VR mod does not say. Experimental, see {@link TrackedHand}.
 */
public enum HandButton {
    /** The one under the index finger: it presses what the hand points at. */
    TRIGGER,
    /** The one under the other fingers: it takes hold. */
    GRIP,
    UNKNOWN;

    /** By the name the VR runtime gives the part of the controller ("trigger", "grip", "handgrip"). */
    public static HandButton of(String part) {
        String name = part == null ? "" : part.toLowerCase(java.util.Locale.ROOT);
        return name.contains("trigger") ? TRIGGER : name.contains("grip") || name.contains("squeeze") ? GRIP : UNKNOWN;
    }
}
