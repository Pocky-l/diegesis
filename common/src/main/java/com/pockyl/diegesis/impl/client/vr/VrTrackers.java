package com.pockyl.diegesis.impl.client.vr;

import net.minecraft.world.InteractionHand;

import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * What the VR mod does by itself with a hand near the face (eating, drinking, blowing) and a mod's use of the hands keeps it from
 * ({@code HandUse.stillsUse}). The mixin on Vivecraft's tracker tells it when that runs; without it nothing here ever says yes.
 */
public final class VrTrackers {
    private static boolean eating;

    private VrTrackers() {
    }

    /** The VR mod starts or has ended looking for food at the player's face. */
    public static void eating(boolean on) {
        eating = on;
    }

    /** Whether the item use being started comes from the hand near the face and a mod's use of the hand forbids it. */
    public static boolean keepsFromUse(InteractionHand hand) {
        return eating && Hands.stillsUse(hand);
    }
}
