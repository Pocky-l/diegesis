package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.impl.client.focus.CameraMods;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** The player's own first-person hands shared with a mod that draws them itself (Punchy!): who takes one, and who has it. */
public final class OwnHands {
    private static final Map<String, Predicate<InteractionHand>> TAKING = new ConcurrentHashMap<>();
    private static final HandTurn[] TURNS = {new HandTurn(), new HandTurn()};
    /** Whether one of our mods takes the main, the off hand in this frame. */
    private static final boolean[] TAKEN = new boolean[2];

    private OwnHands() {
    }

    public static void take(String id, Predicate<InteractionHand> drawing) {
        TAKING.put(id, drawing);
    }

    /** Whether one of our mods wants a hand of the player's now, Punchy! or not. */
    private static boolean isAnyWanted() {
        return isWanted(InteractionHand.MAIN_HAND) || isWanted(InteractionHand.OFF_HAND);
    }

    /** Once a frame, before anything of it is drawn. */
    static void frame(float dt) {
        CameraMods.bodyAside(Minecraft.getInstance().options.getCameraType().isFirstPerson() && isAnyWanted());
        if (!PunchyHands.isInstalled()) {
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            boolean taken = isWanted(hand);
            TAKEN[hand.ordinal()] = taken;
            TURNS[hand.ordinal()].step(taken, PunchyHands.owner(hand, taken), dt);
        }
    }

    private static boolean isWanted(InteractionHand hand) {
        for (Map.Entry<String, Predicate<InteractionHand>> each : TAKING.entrySet()) {
            try {
                if (each.getValue().test(hand)) {
                    return true;
                }
            } catch (RuntimeException | LinkageError e) {
                DiegesisMod.LOGGER.error("{} could not say whether it takes a hand; it is not asked again", each.getKey(), e);
                TAKING.remove(each.getKey());
            }
        }
        return false;
    }

    /** What the other mod is told: whether to leave {@code hand}. */
    static boolean isTaken(InteractionHand hand) {
        return TAKEN[hand.ordinal()];
    }

    public static boolean mayDraw(InteractionHand hand) {
        return !PunchyHands.isInstalled() || TURNS[hand.ordinal()].isOurs();
    }

    public static boolean canTake(InteractionHand hand) {
        return !drawnElsewhere(hand) || PunchyHands.leavesHands() && !TURNS[hand.ordinal()].isRefused();
    }

    public static boolean drawnElsewhere(InteractionHand hand) {
        return PunchyHands.isInstalled() && TURNS[hand.ordinal()].isElsewhere();
    }
}
