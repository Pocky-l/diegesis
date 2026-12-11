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
 *
 * <p>The shift goes in right after the game's own {@code pushPose} there, so the game's {@code popPose} takes it back: a
 * stack of our own, pushed at the head and popped at the return, stayed pushed whenever another mod cancelled the method in
 * between, and the world crashed on "Pose stack not empty".
 */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    /** A model its station's code plays is tipped and squashed as a whole here, everything on it too. */
    @Inject(method = "scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"))
    private void diegesis$tip(AbstractClientPlayer player, PoseStack poseStack, float partialTick, CallbackInfo ci) {
        BodyAnimator.get().tip(player, poseStack);
    }

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
                    shift = At.Shift.AFTER))
    private void diegesis$nameWithHead(AbstractClientPlayer player, Component name, PoseStack poseStack, MultiBufferSource buffers,
            int light, float partialTick, CallbackInfo ci) {
        Vec3 shift = BodyAnimator.get().headShift(player);
        if (shift != null) {
            poseStack.translate(shift.x, shift.y, shift.z);
        }
    }
}
