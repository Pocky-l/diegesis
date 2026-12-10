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

    static void close() {
        VRClientAPI api = VRClientAPI.instance();
        if (api.isVRActive()) {
            api.closeKeyboard(CloseKeyboardContext.ACTION_COMPLETE);
        }
    }
}
