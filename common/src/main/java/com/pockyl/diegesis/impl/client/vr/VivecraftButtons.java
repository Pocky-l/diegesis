package com.pockyl.diegesis.impl.client.vr;

import net.minecraft.client.Minecraft;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Which button of a controller pressed Vivecraft's interact key, and whether a trigger is down: both the trigger and the grip are bound
 * to that key, and its mod API does not tell them apart. Read off its own code (1.3.15), so whoever asks has to live with not knowing.
 */
final class VivecraftButtons {
    private static final String CLICK = "/actions/keyboard/in/vivecraft.key.keyboardclick";
    private static final String SHIFT = "/actions/keyboard/in/vivecraft.key.keyboardshift";
    /** The bindings are looked up anew this often (nanoseconds): the player may change them in the headset's own menu. */
    private static final long LOOK_UP = 3_000_000_000L;

    /** What only the other hand's trigger is bound to. */
    private static final List<VRInputAction> OTHER = new ArrayList<>();
    private static long lookedUp;
    private static boolean everLookedUp;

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

    /**
     * Whether the hand's trigger is down as the runtime said last (each frame, before the game's tick or the picture), or null when
     * that cannot be told. Vivecraft holds back what a key does while another has the button, but goes on reading every one: so the
     * main hand's is the attack key's own state, the other's that of a key bound to nothing but its trigger (teleport, by default).
     */
    static Boolean triggerDown(InteractionHand hand) {
        MCVR vr = ClientDataHolderVR.getInstance().vr;
        if (vr == null) {
            return null;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            VRInputAction attack = vr.getInputAction(Minecraft.getInstance().options.keyAttack);
            return attack == null || !attack.isActive() ? null : attack.isButtonPressed();
        }
        long now = System.nanoTime();
        if (!everLookedUp || now - lookedUp > LOOK_UP) {
            everLookedUp = true;
            lookedUp = now;
            lookUp(vr);
        }
        for (VRInputAction action : OTHER) {
            if (action.isActive()) {
                return action.isButtonPressed();
            }
        }
        return null;
    }

    private static void lookUp(MCVR vr) {
        OTHER.clear();
        long other = source(ClientDataHolderVR.getInstance().vrSettings.reverseHands ? "/user/hand/right" : "/user/hand/left");
        for (VRInputAction action : vr.getInputActions()) {
            if (!action.type.equals("boolean") || action.isHanded()) {
                continue;
            }
            List<Long> origins;
            try {
                origins = vr.getOrigins(action);
            } catch (RuntimeException e) {
                // The runtime knows no such key now.
                continue;
            }
            if (!origins.isEmpty() && origins.stream().allMatch(origin -> isTriggerOf(origin, other))) {
                OTHER.add(action);
            }
        }
    }

    private static boolean isTriggerOf(long origin, long controller) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            InputOriginInfo info = InputOriginInfo.calloc(stack);
            return VRInput.VRInput_GetOriginTrackedDeviceInfo(origin, info, InputOriginInfo.SIZEOF) == 0 && info.devicePath() == controller
                    && HandButton.of(info.rchRenderModelComponentNameString()) == HandButton.TRIGGER;
        }
    }

    private static long source(String path) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            java.nio.LongBuffer handle = stack.callocLong(1);
            return VRInput.VRInput_GetInputSourceHandle(path, handle) == 0 ? handle.get(0) : 0L;
        }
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
