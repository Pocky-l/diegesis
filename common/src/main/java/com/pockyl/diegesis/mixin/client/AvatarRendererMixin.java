package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/** A player's model at a station as a whole: played by the station's own code, or faded out of the way of the view. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    /** A model its station's code plays is tipped and squashed here, everything on it too. */
    @Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("TAIL"))
    private void diegesis$tip(AvatarRenderState state, PoseStack poseStack, CallbackInfo ci) {
        BodyAnimator.get().tip(state, poseStack);
    }

    /** What is laid over a faded body (armour, a cape, things in the hands) is left out: it would not fade with it. */
    @Inject(method = "shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Z", at = @At("RETURN"),
            cancellable = true, require = 0)
    private void diegesis$layers(AvatarRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && BodyAnimator.get().drawnFade(state) < 0.98F) {
            cir.setReturnValue(false);
        }
    }
}
