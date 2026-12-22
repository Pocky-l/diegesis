package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.TypeSink;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.vr.VrSupport;

/**
 * Typing with no screen open: the letters and keys of the VR mod's keyboard (and of a real one) for the station worked at by
 * tracked hands while it wants text ({@code DiegesisClient.textInput}), or for a mod's {@link TypeSink} away from stations. The
 * game gives letters only to its open screen. While it goes on, no key but F1 to F24 reaches the game: letters neither walk nor
 * throw. Escape, or the headset's keyboard put away by the player, ends it.
 */
public final class HandTyping {
    /** The station worked at said it takes text. */
    private static boolean station;
    private static TypeSink sink;
    /** The headset's keyboard was seen up since the typing began: gone after that, the player put it away. */
    private static boolean keyboardSeen;

    private HandTyping() {
    }

    /**
     * Asks for the characters of a real keyboard: since Minecraft 26.3 they come only while text input is on, and the game turns it on
     * for a focused text field alone. A screen sees to it itself. The headset's keyboard needs none of this.
     */
    private static final GuiEventListener CHARACTERS = new GuiEventListener() {
        @Override
        public void setFocused(boolean focused) {
        }

        @Override
        public boolean isFocused() {
            return false;
        }
    };

    private static void askForCharacters() {
        // Again every tick while it lasts: a screen opened and shut meanwhile (the chat) turned it off. Off only when it was turned on here.
        Minecraft.getInstance().onTextInputFocusChange(CHARACTERS, isOpen());
    }

    /** {@code DiegesisClient.textInput}: at a screen (the mouse's way) it only brings the headset's keyboard and puts it away. */
    public static void textInput(boolean wanted) {
        if (wanted && !station && sink != null) {
            endSink();
        }
        station = wanted;
        keyboard();
    }

    /** {@code WorldHands.typeInto}. */
    public static void typeInto(TypeSink value) {
        sink = value;
        keyboard();
    }

    private static void keyboard() {
        boolean wanted = station || sink != null;
        if (!wanted) {
            keyboardSeen = false;
        }
        VrSupport.textInput(wanted);
        askForCharacters();
    }

    /** Whether what is typed goes to a station or a sink now, and not to the game. */
    public static boolean isOpen() {
        return Minecraft.getInstance().gui.screen() == null && (sink != null || worked() != null);
    }

    private static ClientStation worked() {
        return station && Hands.isActive() && HandsSession.isConfirmed() ? HandsSession.station() : null;
    }

    /** F1 to F12 and F13 to F24 lie apart in these numbers. */
    private static boolean isFunctionKey(int key) {
        return key >= InputConstants.KEY_F1 && key <= InputConstants.KEY_F12 || key >= InputConstants.KEY_F13 && key <= InputConstants.KEY_F24;
    }

    /** A key went down, repeats or came up; true when the game must not hear of it. */
    public static boolean key(int key, int scanCode, int action, int modifiers) {
        if (action == InputConstants.RELEASE || isFunctionKey(key) || !isOpen()) {
            // A key held since before the typing is let go of as ever.
            return false;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            end();
            VrSupport.closeKeyboard();
        } else {
            send(key, scanCode, modifiers);
        }
        return true;
    }

    /** A character was typed; true when the game must not hear of it. */
    public static boolean typed(int codePoint, int modifiers) {
        if (!isOpen()) {
            return false;
        }
        for (char character : Character.toChars(codePoint)) {
            TypeSink to = sink;
            ClientStation at = worked();
            if (to != null) {
                guarded(() -> to.onChar(character, modifiers));
            } else if (at != null) {
                at.typed(character, modifiers);
            }
        }
        return true;
    }

    private static void send(int key, int scanCode, int modifiers) {
        TypeSink to = sink;
        ClientStation at = worked();
        if (to != null) {
            guarded(() -> to.onKey(key, scanCode, modifiers));
        } else if (at != null) {
            at.key(key, scanCode, modifiers);
        }
    }

    /** The player is done: whoever takes the text hears of it and gets nothing after it. */
    private static void end() {
        if (sink != null) {
            endSink();
        } else {
            ClientStation at = worked();
            station = false;
            if (at != null) {
                at.typingEnded();
            }
        }
        keyboard();
    }

    private static void endSink() {
        TypeSink ended = sink;
        guarded(() -> ended.onKey(InputConstants.KEY_ESCAPE, 0, 0));
        if (sink == ended) {
            sink = null;
        }
    }

    private static void guarded(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Typing into {} failed", sink, e);
            sink = null;
        }
    }

    /** End of every client tick: a keyboard the player put away ends the typing. */
    public static void tick() {
        if (!station && sink == null) {
            return;
        }
        if (Minecraft.getInstance().level == null) {
            reset();
        } else if (VrSupport.isKeyboardUp()) {
            keyboardSeen = true;
        } else if (keyboardSeen && Minecraft.getInstance().gui.screen() == null) {
            keyboardSeen = false;
            end();
        }
        askForCharacters();
    }

    /** Another station becomes the one worked at: the one before hears Escape, as its text goes on nowhere. */
    static void stationSteps() {
        if (station && sink == null) {
            end();
        }
    }

    /** The station the player typed at was left. */
    static void stationLeft() {
        if (station) {
            station = false;
            keyboard();
        }
    }

    /** The world was left. */
    public static void reset() {
        if (sink != null) {
            endSink();
        }
        station = false;
        keyboard();
    }
}
