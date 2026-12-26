package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.motion.Motions;

/** What a block is heard and seen to do waits for the hand that makes it. */
@Mixin(LevelEventHandler.class)
abstract class LevelEventHandlerMixin {
    @Shadow
    @Final
    private ClientLevel level;

    @Inject(method = "levelEvent", at = @At("HEAD"), cancellable = true)
    private void diegesis$holdEvent(int type, BlockPos pos, int data, CallbackInfo callback) {
        BlockPos at = pos.immutable();
        Runnable play = () -> ((LevelEventHandler) (Object) this).levelEvent(type, at, data);
        if (Motions.handedOver(play) || Motions.get().onLevelEvent(level, at, play)) {
            callback.cancel();
        }
    }
}
