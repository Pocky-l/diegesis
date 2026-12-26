package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.platform.Platform;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Punchy! draws the first-person hands itself. Its public API leaves a hand to the game, and so to us, for as long as it is
 * asked to (its version 2), and tells who draws a hand (version 3); called by name, as the mod is optional. The player can
 * switch us off there, so a hand asked for may stay Punchy!'s ({@link HandTurn}).
 */
public final class PunchyHands {
    private static Boolean installed;
    private static boolean registered;
    private static boolean leaves;
    /** {@code PunchyApi.handOwner(boolean mainHand)}; null where the API has none. */
    private static Method handOwner;

    private PunchyHands() {
    }

    public static boolean isInstalled() {
        if (installed == null) {
            installed = Platform.INSTANCE.isModLoaded("punchy");
        }
        return installed;
    }

    /** Called from the first client tick on: Punchy! takes registrations once the client is set up. */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        if (!isInstalled()) {
            return;
        }
        Class<?> api;
        try {
            api = Class.forName("punchy.api.PunchyApi");
            Class<?> condition = Class.forName("punchy.api.PunchyApi$HandCondition");
            Object leave = Proxy.newProxyInstance(condition.getClassLoader(), new Class<?>[] {condition}, (proxy, method, args) ->
                    switch (method.getName()) {
                        case "leave" -> OwnHands.isTaken((Boolean) args[1] ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> "diegesis hands";
                    });
            api.getMethod("leaveHandsToMinecraft", String.class, condition).invoke(null, Diegesis.MOD_ID, leave);
            leaves = true;
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            DiegesisMod.LOGGER.info("This Punchy! is older than the part of its API that leaves hands to others: it keeps them");
            return;
        } catch (ReflectiveOperationException | LinkageError e) {
            DiegesisMod.LOGGER.warn("Punchy! does not leave hands to others", e);
            return;
        }
        try {
            if ((Integer) api.getMethod("version").invoke(null) >= 3
                    && (Boolean) api.getMethod("supports", String.class).invoke(null, "hand_owner")) {
                handOwner = api.getMethod("handOwner", boolean.class);
            }
        } catch (NoSuchMethodException e) {
            // Older than version 3: it leaves the hands it is asked for, and does not tell whose they are.
        } catch (ReflectiveOperationException | LinkageError e) {
            DiegesisMod.LOGGER.warn("Punchy! does not tell who draws the hands", e);
        }
    }

    /** Whether it has a way to leave a hand to others at all. */
    static boolean leavesHands() {
        return leaves;
    }

    /** Who draws {@code hand} now; where Punchy! does not tell, it has every hand but one that is {@code taken}. */
    static HandTurn.Owner owner(InteractionHand hand, boolean taken) {
        if (handOwner != null) {
            try {
                Object answer = handOwner.invoke(null, hand == InteractionHand.MAIN_HAND);
                if ("punchy".equals(answer)) {
                    return HandTurn.Owner.OTHER;
                }
                return "hidden".equals(answer) ? HandTurn.Owner.HIDDEN : HandTurn.Owner.GAME;
            } catch (IllegalAccessException | InvocationTargetException | RuntimeException | LinkageError e) {
                DiegesisMod.LOGGER.warn("Could not ask Punchy! who draws a hand; it is not asked again", e);
                handOwner = null;
            }
        }
        return leaves && taken ? HandTurn.Owner.GAME : HandTurn.Owner.OTHER;
    }
}
