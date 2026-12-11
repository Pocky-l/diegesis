package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * A player's model at a station fades while it stands between the camera of the player working there and what their cursor is
 * on (the scene's {@code player.fade}): the body is drawn see-through, and what other layers lay over it is left out
 * ({@code AvatarRendererMixin}).
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$fade(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        float fade = BodyAnimator.get().drawnFade(state);
        if (fade < 1.0F) {
            cir.setReturnValue(ARGB.multiplyAlpha(cir.getReturnValueI(), fade));
        }
    }
}
