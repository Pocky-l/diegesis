package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * Keeps a player's name over the head of their model at a station: the model rises to its work, sits down and leans, and the
 * game would leave the name where the head of a standing player is.
 */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V", at = @At("HEAD"))
    private void diegesis$nameWithHead(AbstractClientPlayer player, Component name, PoseStack poseStack, MultiBufferSource buffers,
            int light, float partialTick, CallbackInfo ci) {
        poseStack.pushPose();
        Vec3 shift = BodyAnimator.get().headShift(player);
        if (shift != null) {
            poseStack.translate(shift.x, shift.y, shift.z);
        }
    }

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V", at = @At("RETURN"))
    private void diegesis$nameBack(AbstractClientPlayer player, Component name, PoseStack poseStack, MultiBufferSource buffers,
            int light, float partialTick, CallbackInfo ci) {
        poseStack.popPose();
    }
}
