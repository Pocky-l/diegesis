package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.motion.Beds;
import com.pockyl.diegesis.impl.client.motion.Motions;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * A player's model at a station fades while it stands between the camera of the player working there and what their cursor is
 * on (the scene's {@code player.fade}): the body is drawn see-through, and what other layers lay over it (armour, a cape, things
 * in the hands) is left out while it is faded, as they would not fade with it.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer("
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"), index = 4, require = 0)
    private int diegesis$fade(int colour) {
        float fade = BodyAnimator.get().drawnFade();
        return fade >= 1.0F ? colour : FastColor.ARGB32.color(Math.round(FastColor.ARGB32.alpha(colour) * fade), colour);
    }

    @Redirect(method = RENDER, at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), require = 0)
    private Iterator<?> diegesis$layers(List<?> layers) {
        return BodyAnimator.get().drawnFade() < 0.98F ? Collections.emptyIterator() : layers.iterator();
    }

    /**
     * A player goes to bed and gets up by a movement. Right after the game's own {@code pushPose}, so its {@code popPose} takes it
     * back, also when another mod cancels the method.
     */
    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$goToBed(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        Beds.get().lay(entity, pose, partialTick);
    }

    @org.spongepowered.asm.mixin.Shadow
    protected net.minecraft.client.model.EntityModel<?> model;

    /** The entity of an entity station turns its head to what it looks at there (put back after drawing). */
    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void diegesis$beginEntityPose(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci) {
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().beginDraw(entity, partialTick);
    }

    /** ... and its model plays the gesture it plays there, over the game's own animation of it. */
    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim("
            + "Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER), require = 0)
    private void diegesis$entityPose(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci) {
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().pose(entity, model, partialTick);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void diegesis$endEntityPose(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, CallbackInfo ci) {
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().endDraw(entity);
    }

    /** A body whose hand does a motion out in the world ({@code HandMotion}) does not swing that hand too. */
    @Inject(method = "getAttackAnim", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$noSwingInMotion(LivingEntity entity, float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Motions.get().moves(entity)) {
            cir.setReturnValue(0.0F);
        }
    }
}
