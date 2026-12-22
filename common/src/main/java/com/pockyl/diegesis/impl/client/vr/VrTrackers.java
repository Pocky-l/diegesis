package com.pockyl.diegesis.impl.client.vr;

import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * What the VR mod does by itself with a moving hand (hitting and digging by a swing, eating near the face) and a mod's use of the
 * hands keeps it from ({@code HandUse.stillsSwing}, {@code HandUse.stillsUse}). The mixins on Vivecraft's trackers tell it when
 * they run; without them nothing here ever says yes.
 */
public final class VrTrackers {
    private static boolean eating;

    private VrTrackers() {
    }

    /** Whether the VR mod must not hit or dig with this hand's swing now. */
    public static boolean stillsSwing(InteractionHand hand) {
        return Hands.isActive() && Hands.uses().stillsSwing(hand);
    }

    /** The VR mod starts or has ended looking for food at the player's face. */
    public static void eating(boolean on) {
        eating = on;
    }

    /** Whether the item use being started comes from the hand near the face and a mod's use of the hand forbids it. */
    public static boolean keepsFromUse(InteractionHand hand) {
        return eating && Hands.isActive() && Hands.uses().stillsUse(hand);
    }
}
