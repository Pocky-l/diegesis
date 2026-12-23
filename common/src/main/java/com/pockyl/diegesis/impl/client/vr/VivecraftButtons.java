package com.pockyl.diegesis.impl.client.vr;

import net.minecraft.world.InteractionHand;
import org.lwjgl.openvr.InputOriginInfo;
import org.lwjgl.openvr.VRInput;
import org.lwjgl.system.MemoryStack;
import org.vivecraft.client.VivecraftVRMod;
import org.vivecraft.client_vr.ClientDataHolderVR;
import org.vivecraft.client_vr.provider.ControllerType;
import org.vivecraft.client_vr.provider.MCVR;
import org.vivecraft.client_vr.provider.openvr_lwjgl.VRInputAction;

import com.pockyl.diegesis.api.client.HandButton;

/**
 * Which button of a controller pressed Vivecraft's interact key: both the trigger and the grip are bound to it, and its mod API does
 * not tell them apart. Read off its own code (1.3.15), so whoever asks has to live with not knowing.
 */
final class VivecraftButtons {
    private static final String CLICK = "/actions/keyboard/in/vivecraft.key.keyboardclick";
    private static final String SHIFT = "/actions/keyboard/in/vivecraft.key.keyboardshift";

    private VivecraftButtons() {
    }

    static HandButton pressed(InteractionHand hand) {
        MCVR vr = ClientDataHolderVR.getInstance().vr;
        VRInputAction action = vr == null ? null : vr.getInputAction(VivecraftVRMod.INSTANCE.keyVRInteract);
        if (action == null) {
            return HandButton.UNKNOWN;
        }
        ControllerType before = action.getCurrentHand();
        long origin;
        try {
            // Vivecraft counts the hands as the game does: the main one first.
            action.setCurrentHand(ControllerType.values()[hand.ordinal()]);
            origin = action.getLastOrigin();
        } finally {
            action.setCurrentHand(before);
        }
        if (origin == 0L) {
            return HandButton.UNKNOWN;
        }
        HandButton button = HandButton.of(part(origin));
        if (button != HandButton.UNKNOWN) {
            return button;
        }
        // A controller whose parts have other names: the trigger types on Vivecraft's keyboard, the grip is its shift.
        return isBoundTo(vr, CLICK, origin) ? HandButton.TRIGGER : isBoundTo(vr, SHIFT, origin) ? HandButton.GRIP : HandButton.UNKNOWN;
    }

    private static String part(long origin) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            InputOriginInfo info = InputOriginInfo.calloc(stack);
            return VRInput.VRInput_GetOriginTrackedDeviceInfo(origin, info, InputOriginInfo.SIZEOF) == 0 ? info.rchRenderModelComponentNameString() : "";
        }
    }

    private static boolean isBoundTo(MCVR vr, String name, long origin) {
        VRInputAction action = vr.getInputActionByName(name);
        return action != null && vr.getOrigins(action).contains(origin);
    }
}
