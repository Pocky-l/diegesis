package com.pockyl.diegesis.mixin.client;

import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.vivecraft.client_vr.gameplay.trackers.ClimbTracker;

import com.pockyl.diegesis.impl.client.vr.VrTrackers;

/**
 * A hand whose swings a mod's use of it stills ({@code HandUse.stillsSwing}) neither hits, digs nor buzzes: Vivecraft makes nothing of a
 * hand's speed while it holds on to a ladder, and such a hand is told to it as one. The attack button does not come this way.
 * Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.SwingTracker", remap = false)
abstract class VivecraftSwingMixin {
    @Redirect(method = "activeProcess", at = @At(value = "INVOKE",
            target = "Lorg/vivecraft/client_vr/gameplay/trackers/ClimbTracker;isGrabbingLadder(I)Z"), require = 0)
    private boolean diegesis$stillHand(ClimbTracker climbing, int controller) {
        return climbing.isGrabbingLadder(controller)
                || controller >= 0 && controller <= 1 && VrTrackers.stillsSwing(InteractionHand.values()[controller]);
    }
}
