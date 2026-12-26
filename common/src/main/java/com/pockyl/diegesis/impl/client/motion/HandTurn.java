package com.pockyl.diegesis.impl.client.motion;

/**
 * Whose turn it is to draw one of the player's own first-person hands, ours or a mod's that draws the hands itself (Punchy!),
 * from what that mod says frame by frame. Its answer flickers as the held item changes, so nothing here follows a single frame:
 * a taking of the hand is answered once, and is lost at most once.
 */
public final class HandTurn {
    /** Who draws the hand in this frame. */
    public enum Owner {
        /** The game, and so us. */
        GAME,
        /** The other mod. */
        OTHER,
        /** The other mod, which draws no arm there now. */
        HIDDEN
    }

    /** How long (seconds) the other mod may go on drawing a hand it is asked for, before that counts as a no. */
    public static final float ANSWERS_WITHIN = 0.3F;
    /** How long (seconds) the game must have had a hand nobody takes, to count as the game's. */
    public static final float SETTLES_IN = 0.25F;

    private boolean elsewhere = true;
    private float free;
    private boolean taken;
    private boolean ours;
    private boolean lost;
    private float held;
    private boolean refused;

    /** One frame of {@code dt} seconds: whether one of our mods takes the hand, and who draws it. */
    public void step(boolean wanted, Owner owner, float dt) {
        if (!wanted) {
            taken = false;
            if (owner != Owner.GAME) {
                elsewhere = true;
                free = 0.0F;
            } else if (elsewhere && (free += dt) >= SETTLES_IN) {
                elsewhere = false;
            }
            return;
        }
        if (!taken) {
            taken = true;
            ours = false;
            lost = false;
            held = 0.0F;
            free = 0.0F;
        }
        if (owner != Owner.OTHER) {
            held = 0.0F;
            refused = false;
            ours |= !lost;
        } else if (!lost && (held += dt) >= ANSWERS_WITHIN) {
            // It keeps the hand: the player switched us off there. Ours stays away until the next taking.
            ours = false;
            lost = true;
            refused = true;
        }
    }

    /** Whether the hand is ours to draw now. */
    public boolean isOurs() {
        return taken ? ours : !elsewhere;
    }

    /** Whether the other mod draws the hand when none of ours takes it. */
    public boolean isElsewhere() {
        return elsewhere;
    }

    /** Whether the last taking of the hand was refused. */
    public boolean isRefused() {
        return refused;
    }
}
