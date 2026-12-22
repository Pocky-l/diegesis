package com.pockyl.diegesis.api.client;

/**
 * Takes what the player types while no screen is open ({@link WorldHands#typeInto}): the search of a device held in the hand.
 * Experimental, see {@link TrackedHand}.
 */
public interface TypeSink {
    /** A character was typed. True when it was of use; the game does not get it either way. */
    boolean onChar(char character, int modifiers);

    /**
     * A key went down or repeats: Backspace, Enter, the arrows. True when it was of use; the game does not get it either way.
     * Escape comes last: the player pressed it or put the VR mod's keyboard away, and nothing is typed here after it.
     *
     * @param key       the key, as {@code InputConstants} numbers it ({@code InputConstants.KEY_*}; since Minecraft 26.3 an SDL
     *                  scancode, no longer a GLFW key code)
     * @param scan      the key as the keyboard layout names it (SDL keycode)
     * @param modifiers the modifier bits (shift, control, alt)
     */
    boolean onKey(int key, int scan, int modifiers);
}
