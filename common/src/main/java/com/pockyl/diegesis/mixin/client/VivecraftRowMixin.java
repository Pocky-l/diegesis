package com.pockyl.diegesis.mixin.client;

import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.vr.VrTrackers;

/**
 * Nor does Vivecraft row a boat with a hand whose swings a mod's use of it stills ({@code HandUse.stillsSwing}): it takes any hand's
 * speed for an oar. Both hands row or none. Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.RowTracker", remap = false)
abstract class VivecraftRowMixin {
    @Inject(method = "isActive", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$noOars(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && (VrTrackers.stillsSwing(InteractionHand.MAIN_HAND) || VrTrackers.stillsSwing(InteractionHand.OFF_HAND))) {
            cir.setReturnValue(false);
        }
    }
}
