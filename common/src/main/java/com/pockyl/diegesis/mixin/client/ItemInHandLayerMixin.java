package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * What the model of a player working at a station carries in its working hand: brought to its size about the palm as it is
 * taken and let go, and a tool turned to the work in the fist. The item itself is put into the hand where the player is
 * read for drawing ({@code BodyAnimator.extracted}).
 */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void diegesis$holdCarried(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
            PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        poseStack.pushPose();
        BodyAnimator.get().holdCarried(state, stack, arm, poseStack);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void diegesis$heldCarried(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
            PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        poseStack.popPose();
    }
}
