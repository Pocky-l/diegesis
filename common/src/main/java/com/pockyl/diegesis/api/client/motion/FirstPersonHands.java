package com.pockyl.diegesis.api.client.motion;

import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Predicate;

import com.pockyl.diegesis.impl.client.motion.Motions;
import com.pockyl.diegesis.impl.client.motion.OwnHands;

/**
 * The player's own hands in the first person, shared with mods that draw them all the time (Punchy!). A mod that draws a hand
 * itself for a while says so here once ({@link #take}), and draws it only while {@link #mayDraw} says the hand is its own; so
 * there are never two. A {@link HandMotion} does both by itself. Without such a mod installed every hand is free. Client only.
 */
@ApiStatus.Experimental
public final class FirstPersonHands {
    private FirstPersonHands() {
    }

    /**
     * Takes a hand from the mod that draws it, for as long as {@code drawing} is true for that hand. It is asked every frame, so
     * it should read a field or two and no more.
     *
     * @param id the mod's id, or {@code <mod id>/<name>} for one of several; replaces what was set under it before
     */
    public static void take(String id, Predicate<InteractionHand> drawing) {
        OwnHands.take(id, drawing);
    }

    /**
     * Whether what takes {@code hand} may draw it in this frame. The other mod may need a moment to let go, and the player may
     * have told it not to: then this stays false for the whole taking. Draw nothing of your own then, and leave the game's
     * drawing of the hands as it is. Once true it stays so until the end, unless the other mod draws the hand all the same.
     */
    public static boolean mayDraw(InteractionHand hand) {
        return OwnHands.mayDraw(hand);
    }

    /**
     * Whether a hand can be had at all, as far as is known: false when the other mod has no way to leave it or refused it the
     * last time. For what is no good without its hands and has another way to show itself.
     */
    public static boolean canTake(InteractionHand hand) {
        return OwnHands.canTake(hand);
    }

    /**
     * Whether another mod draws {@code hand} when nobody takes it. What gives way asks this as it begins and keeps to the
     * answer until its end.
     */
    public static boolean drawnElsewhere(InteractionHand hand) {
        return OwnHands.drawnElsewhere(hand);
    }

    /**
     * Whether the game really draws {@code hand}: it came to it in this frame or one of the two before. False with the HUD
     * hidden, and while another mod shows no hand of the game's (Epic Fight, a body seen from within). For what changes how the
     * hands are drawn; not a reason to draw or not to ({@link #mayDraw}).
     */
    public static boolean isDrawn(InteractionHand hand) {
        return Motions.get().isHandDrawn(hand);
    }
}
