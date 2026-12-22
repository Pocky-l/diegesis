package com.pockyl.diegesis.mixin.client;

import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.vivecraft.client_vr.gameplay.trackers.ClimbTracker;

import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * A hand whose use asks for it ({@code HandUse.stillsSwing}) hits no mob and digs no block by being swung: Vivecraft leaves a
 * hand that holds on to a ladder out of its swings, and is told the same of this one, that hand only. Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.SwingTracker", remap = false)
abstract class VivecraftSwingMixin {
    @Redirect(method = "activeProcess", at = @At(value = "INVOKE",
            target = "Lorg/vivecraft/client_vr/gameplay/trackers/ClimbTracker;isGrabbingLadder(I)Z"), require = 0)
    private boolean diegesis$stillHand(ClimbTracker climbing, int controller) {
        return climbing.isGrabbingLadder(controller)
                || controller >= 0 && controller <= 1 && Hands.stillsSwing(InteractionHand.values()[controller]);
    }
}
