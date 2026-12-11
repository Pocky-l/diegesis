package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/** A cape goes with the back of a model a puppet plays ({@code ModelPuppet}): sitting down, leaning, sinking to its knees. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
            + "Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
                    shift = At.Shift.AFTER), require = 0)
    private void diegesis$onBack(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer entity, float limbSwing,
            float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, CallbackInfo ci) {
        BodyAnimator.get().toBack(entity, poseStack);
    }
}
