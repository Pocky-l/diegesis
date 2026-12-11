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
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * What the model of a player working at a station carries in its working hand: brought to its size about the palm as it is
 * taken and let go, and a tool turned to the work in the fist. The item itself is put into the hand where the player is
 * read for drawing ({@code BodyAnimator.extracted}).
 *
 * <p>The change goes in right after the game's own {@code pushPose} there, so the game's {@code popPose} takes it back: a
 * stack of our own, pushed at the head and popped at the return, stayed pushed whenever another mod cancelled the method in
 * between, and the world crashed on "Pose stack not empty".
 */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
    @Inject(method = "submitArmWithItem",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
                    shift = At.Shift.AFTER))
    private void diegesis$holdCarried(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
            PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        BodyAnimator.get().holdCarried(state, stack, arm, poseStack);
    }

    /**
     * What a hand does a motion out in the world with ({@code HandMotion}) goes out of it and comes back by growing, not at
     * once; what a puppet holds is drawn as large as it says.
     */
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;"
            + "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"), require = 0)
    private void diegesis$heldSize(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm,
            PoseStack poseStack, SubmitNodeCollector collector, int packedLight, CallbackInfo ci) {
        float size = BodyAnimator.get().puppetHeldSize(state) * Motions.get().held(state, arm);
        if (size != 1.0F) {
            poseStack.scale(size, size, size);
        }
    }
}
