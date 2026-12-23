package com.pockyl.diegesis.impl.client.vr;

import com.pockyl.diegesis.platform.Platform;

/**
 * Finds a VR mod and gives its hands to the stations. The classes that name another mod's types are loaded only when that
 * mod is there.
 */
public final class VrSupport {
    private VrSupport() {
    }

    /** Whether Vivecraft's mod API is there (1.3.0+). */
    private static boolean vivecraft;
    /** Whether the headset's keyboard is up because a station wanted text. */
    private static boolean keyboardOpened;
    /** Whether Vivecraft can be asked if its keyboard is up. */
    private static boolean keyboardKnown = true;
    /** Whether Vivecraft can be asked which button a hand was shut with, and whether a trigger is down. */
    private static boolean buttonsKnown = true;
    private static boolean triggersKnown = true;

    /** Once, while the client starts: Vivecraft takes interact modules only before the game loop. */
    public static void init() {
        if (Platform.INSTANCE.isModLoaded("vivecraft")) {
            try {
                Class.forName("org.vivecraft.api.client.VRClientAPI");
                vivecraft = true;
            } catch (ClassNotFoundException | LinkageError e) {
                vivecraft = false;
            }
            try {
                VivecraftHands.register();
            } catch (LinkageError | RuntimeException e) {
                // A Vivecraft before 1.3.0 has no API for other mods: the stations stay as they are without VR.
                org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft's mod API is missing (needs 1.3.0+), hands are off: {}",
                        e.toString());
            }
        }
    }

    /**
     * The headset, for what hangs at the player's body.
     *
     * @param position where it is in the world, as last drawn
     * @param forward  the way it looks, unit length, in the world
     * @param up       its top, unit length, in the world
     * @param turn     how far the world is turned from the room (the player's snap or smooth turns), radians, the way
     *                 Minecraft's yaw goes
     */
    public record Head(net.minecraft.world.phys.Vec3 position, net.minecraft.world.phys.Vec3 forward, net.minecraft.world.phys.Vec3 up,
            double turn) {
    }

    /**
     * The player's room in the world as this frame is drawn: what moves with the player's steps and turns and not with their body.
     * Null without a VR mod or out of VR.
     */
    public static com.pockyl.diegesis.impl.client.hands.HandRide.Room room(float partialTick) {
        if (!vivecraft) {
            return null;
        }
        try {
            return VivecraftHands.room(partialTick);
        } catch (LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** The VR mod's world scale, 1 without one. */
    public static float worldScale() {
        if (!vivecraft) {
            return 1.0F;
        }
        try {
            return VivecraftHands.worldScale();
        } catch (LinkageError | RuntimeException e) {
            return 1.0F;
        }
    }

    /** The headset while a VR mod has the player in VR, else null (the player's own eyes are the head then). */
    public static Head head() {
        if (!vivecraft) {
            return null;
        }
        try {
            return VivecraftHands.head();
        } catch (LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** Whether the level is drawn for the first of the eyes in this frame; true without a VR mod and out of VR. */
    public static boolean isFirstEye() {
        if (!vivecraft) {
            return true;
        }
        try {
            return VivecraftHands.isFirstEye();
        } catch (LinkageError | RuntimeException e) {
            return true;
        }
    }

    /** The button that has just shut the hand; unknown when Vivecraft does not say. */
    static com.pockyl.diegesis.api.client.HandButton button(net.minecraft.world.InteractionHand hand) {
        if (!vivecraft || !buttonsKnown) {
            return com.pockyl.diegesis.api.client.HandButton.UNKNOWN;
        }
        try {
            return VivecraftButtons.pressed(hand);
        } catch (LinkageError | RuntimeException e) {
            // Read off Vivecraft's own code: another version may not have it there. Every grip is one of an unknown button then.
            buttonsKnown = false;
            org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft does not tell the trigger from the grip: {}", e.toString());
            return com.pockyl.diegesis.api.client.HandButton.UNKNOWN;
        }
    }

    /** Whether the hand's trigger is down in this frame; null when Vivecraft does not say. */
    static Boolean triggerDown(net.minecraft.world.InteractionHand hand) {
        if (!vivecraft || !triggersKnown) {
            return null;
        }
        try {
            return VivecraftButtons.triggerDown(hand);
        } catch (LinkageError | RuntimeException e) {
            triggersKnown = false;
            org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft does not tell whether a trigger is down: {}", e.toString());
            return null;
        }
    }

    /** Whether the headset's keyboard is up, whoever opened it. */
    public static boolean isKeyboardUp() {
        if (!vivecraft || !keyboardKnown) {
            return false;
        }
        try {
            return VivecraftKeyboard.isUp();
        } catch (LinkageError | RuntimeException e) {
            // It is read off Vivecraft's own code: another version may not have it there. Escape still ends the typing.
            keyboardKnown = false;
            return false;
        }
    }

    /** The player asked for the headset's keyboard to go (Escape on it). */
    public static void closeKeyboard() {
        keyboardOpened = false;
        if (vivecraft) {
            try {
                VivecraftKeyboard.close(true);
            } catch (LinkageError | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft's keyboard could not be put away: {}", e.toString());
            }
        }
    }

    /**
     * {@code DiegesisClient.textInput}: the headset's keyboard comes up when a station starts taking text and goes when it stops,
     * only if it came for it (one the player opened themselves stays). Leaving the station puts it away too.
     */
    public static void textInput(boolean wanted) {
        if (!vivecraft || wanted == keyboardOpened) {
            return;
        }
        keyboardOpened = wanted;
        try {
            if (wanted) {
                VivecraftKeyboard.open();
            } else {
                VivecraftKeyboard.close(false);
            }
        } catch (LinkageError | RuntimeException e) {
            vivecraft = false;
            org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft's keyboard could not be used: {}", e.toString());
        }
    }
}
