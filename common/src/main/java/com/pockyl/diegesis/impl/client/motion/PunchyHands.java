package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.DiegesisMod;

import java.lang.reflect.Proxy;

/**
 * Punchy! draws the first-person hands itself, on top of the hand of a motion. Its API leaves a hand to the game, and so to
 * the motion, for as long as it is asked to; called by name, as the mod is optional.
 */
final class PunchyHands {
    private PunchyHands() {
    }

    static void register() {
        try {
            Class<?> api = Class.forName("punchy.api.PunchyApi");
            Class<?> condition = Class.forName("punchy.api.PunchyApi$HandCondition");
            Object leave = Proxy.newProxyInstance(condition.getClassLoader(), new Class<?>[] {condition}, (proxy, method, args) ->
                    switch (method.getName()) {
                        case "leave" -> Motions.get().busy(Minecraft.getInstance().player,
                                (Boolean) args[1] ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> "diegesis motions";
                    });
            api.getMethod("leaveHandsToMinecraft", String.class, condition).invoke(null, "diegesis", leave);
        } catch (ClassNotFoundException e) {
            // Not installed, or older than this part of its API.
        } catch (ReflectiveOperationException | LinkageError e) {
            DiegesisMod.LOGGER.warn("Punchy! does not leave hands to motions", e);
        }
    }
}
