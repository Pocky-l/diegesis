package com.pockyl.diegesis.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.EntityKeep;

/**
 * A mob whose entity station a player works at stands still and looks at them: its goals, brain and navigation wait that tick
 * ({@code StationType.holdsEntityStill()}). Every other mob is left alone.
 */
@Mixin(Mob.class)
abstract class MobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void diegesis$holdStill(CallbackInfo ci) {
        if (EntityKeep.holdStill((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
