package com.pockyl.diegesis.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.EntityKeep;

/**
 * The body of a mob held still at its station stays as its scene lies round it, on the server and on every client that shows
 * the station: the game turns a standing mob's body after its head within a second, and the head follows the worker.
 */
@Mixin(BodyRotationControl.class)
abstract class BodyRotationControlMixin {
    @Shadow
    @Final
    private Mob mob;

    @Inject(method = "clientTick", at = @At("HEAD"), cancellable = true)
    private void diegesis$keepBody(CallbackInfo ci) {
        float body = EntityKeep.heldBody(mob);
        if (!Float.isNaN(body)) {
            mob.setYBodyRot(body);
            ci.cancel();
        }
    }
}
