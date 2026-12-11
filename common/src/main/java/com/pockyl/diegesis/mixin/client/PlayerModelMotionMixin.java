package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Lays a hand's motion out in the world ({@code HandMotion}) over the model's pose: after Player Animation Library (2001), whose
 * animations of walking and standing would have the arm back. Armour is no such model: {@code HumanoidModelMixin}.
 */
@Mixin(value = PlayerModel.class, priority = 2500)
abstract class PlayerModelMotionMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void diegesis$handInMotion(AvatarRenderState state, CallbackInfo ci) {
        Motions.get().pose((PlayerModel) (Object) this, state);
    }
}
