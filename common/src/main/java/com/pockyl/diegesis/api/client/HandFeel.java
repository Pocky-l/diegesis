package com.pockyl.diegesis.api.client;

/**
 * What a tracked hand (VR) feels in its controller: one language for every station. The library plays these where its own
 * hand work happens (the palm coming over a slot, a thing taken, a thing laid, a control worked, the palm near fire, a
 * thing drawn through a liquid, the hand meeting a surface), so a station needs no code of its own for them; a station's own
 * hand work asks for them by name with {@link StationView#feelHand}. Experimental, see {@link TrackedHand}.
 *
 * <p>Each is a short buzz of its own length, pitch and strength; the share asked for scales the strength (0 to 1). The
 * same feel asked again before its own length is over is one feel: no buzz runs on by itself.
 */
public enum HandFeel {
    /** A light tick: the palm came over a slot, a stack of the inventory board, or a part made to be worked. */
    TICK(0.012F, 320.0F, 0.3F),
    /** A soft pop: a thing taken into the hand, out of a slot, off the board or caught. */
    POP(0.03F, 170.0F, 0.6F),
    /** A dull thud: a thing came down in a slot or onto the station. */
    THUD(0.06F, 70.0F, 0.75F),
    /** A click: a button pressed, a toggle flipped, a page turned, a choice made. */
    CLICK(0.012F, 420.0F, 0.65F),
    /** A hard knock: a tool meeting something solid, a hammer on the anvil, a blade on the board. */
    KNOCK(0.05F, 110.0F, 1.0F),
    /** A rough buzz while something is worked against the hand: a block on a saw, a crank turned, a blade through food. */
    GRIND(0.05F, 230.0F, 0.45F),
    /** Thickness: a thing drawn through a liquid, the harder the faster. */
    THICK(0.02F, 90.0F, 0.5F),
    /** Warmth: a faint slow swell with the palm near fire. */
    WARMTH(0.18F, 40.0F, 0.14F),
    /** The hand meeting a surface it does not go into. */
    BUMP(0.025F, 130.0F, 0.45F),
    /** A soft thing under the palm: fur stroked, a fish's side. */
    SOFT(0.04F, 55.0F, 0.22F);

    private final float seconds;
    private final float frequency;
    private final float strength;

    HandFeel(float seconds, float frequency, float strength) {
        this.seconds = seconds;
        this.frequency = frequency;
        this.strength = strength;
    }

    /** How long it lasts, in seconds. */
    public float seconds() {
        return seconds;
    }

    /** Its pitch, in hertz, where the controller can play one. */
    public float frequency() {
        return frequency;
    }

    /** How strong it is at its full share, 0 to 1. */
    public float strength() {
        return strength;
    }
}
