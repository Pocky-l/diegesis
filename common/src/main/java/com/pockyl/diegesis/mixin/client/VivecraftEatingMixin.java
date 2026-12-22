package com.pockyl.diegesis.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.vr.VrTrackers;

/**
 * Says when Vivecraft uses what a hand near the face holds, so that {@link MultiPlayerGameModeMixin} can keep it from a stack a
 * mod's use of the hand forbids it for ({@code HandUse.stillsUse}). Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.EatingTracker", remap = false)
abstract class VivecraftEatingMixin {
    @Inject(method = "activeProcess", at = @At("HEAD"), require = 0)
    private void diegesis$eats(CallbackInfo ci) {
        VrTrackers.eating(true);
    }

    @Inject(method = "activeProcess", at = @At("RETURN"), require = 0)
    private void diegesis$ate(CallbackInfo ci) {
        VrTrackers.eating(false);
    }
}
