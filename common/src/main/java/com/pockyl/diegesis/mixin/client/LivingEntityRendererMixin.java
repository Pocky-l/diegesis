package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.motion.Beds;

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

    /**
     * A player goes to bed and gets up by a movement. Right after the game's own {@code pushPose}, so its {@code popPose} takes it
     * back, also when another mod cancels the method.
     */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER),
            require = 0)
    private void diegesis$goToBed(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera,
            CallbackInfo ci) {
        Beds.get().lay(state, pose);
    }
}
