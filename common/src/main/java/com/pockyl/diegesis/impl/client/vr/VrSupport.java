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
                VivecraftKeyboard.close();
            }
        } catch (LinkageError | RuntimeException e) {
            vivecraft = false;
            org.slf4j.LoggerFactory.getLogger("diegesis").warn("Vivecraft's keyboard could not be used: {}", e.toString());
        }
    }
}
