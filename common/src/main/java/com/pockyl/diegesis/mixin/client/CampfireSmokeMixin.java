package com.pockyl.diegesis.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.motion.BlockLooks;

/** No smoke from a campfire drawn unlit: the hand that lights it is on its way. */
@Mixin(CampfireBlockEntity.class)
abstract class CampfireSmokeMixin {
    @Inject(method = "particleTick", at = @At("HEAD"), cancellable = true)
    private static void diegesis$wait(Level level, BlockPos pos, BlockState state, CampfireBlockEntity campfire, CallbackInfo ci) {
        if (BlockLooks.any() && BlockLooks.look(pos.asLong(), state) != state) {
            ci.cancel();
        }
    }
}
