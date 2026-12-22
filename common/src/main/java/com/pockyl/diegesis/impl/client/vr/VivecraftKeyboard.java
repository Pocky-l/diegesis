package com.pockyl.diegesis.impl.client.vr;

import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.data.CloseKeyboardContext;
import org.vivecraft.api.client.data.OpenKeyboardContext;

/** Vivecraft's keyboard in the headset, for a station's search (Vivecraft 1.3.0 and later). */
final class VivecraftKeyboard {
    private VivecraftKeyboard() {
    }

    /** Opens it on request: the player clicked into the search, so it comes whatever "open on text fields" says. */
    static void open() {
        VRClientAPI api = VRClientAPI.instance();
        if (api.isVRActive()) {
            api.openKeyboard(OpenKeyboardContext.FORCE);
        }
    }

    /** Puts it away; one the player keeps open by their settings only when they asked for it ({@code asked}). */
    static void close(boolean asked) {
        VRClientAPI api = VRClientAPI.instance();
        if (api.isVRActive()) {
            api.closeKeyboard(asked ? CloseKeyboardContext.FORCE : CloseKeyboardContext.ACTION_COMPLETE);
        }
    }

    /** Whether it is up; the mod API has no question for it. */
    static boolean isUp() {
        return VRClientAPI.instance().isVRActive() && org.vivecraft.client_vr.gameplay.screenhandlers.KeyboardHandler.SHOWING;
    }
}
