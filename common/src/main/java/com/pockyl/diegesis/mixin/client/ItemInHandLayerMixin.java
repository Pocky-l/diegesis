package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * A player working at a station has their hands free for it: what they held when they came is put away from the model's hands
 * for as long as it works there ({@code player.hide_held}), instead of a sword waved over the cooking pot. What they carry
 * to the station on their cursor is in the working hand instead, for the players around. At a held station the hands keep
 * their things, but for the item the station's scene shows itself.
 */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
    @Shadow
    protected abstract void renderArmWithItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight);

    /** A hand in a motion out in the world ({@code HandMotion}): what it moves is drawn by the motion. */
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void diegesis$handInMotion(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (com.pockyl.diegesis.impl.client.motion.Motions.get().held(entity, arm) < 0.02F) {
            ci.cancel();
        }
    }

    /** It goes out of the hand and comes back by growing, not at once. */
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;"
            + "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), require = 0)
    private void diegesis$growAfterMotion(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        float held = com.pockyl.diegesis.impl.client.motion.Motions.get().held(entity, arm);
        if (held < 1.0F) {
            poseStack.scale(held, held, held);
        }
    }

    /** What a puppet holds is drawn as large as it says. */
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;"
            + "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), require = 0)
    private void diegesis$puppetHeldSize(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        float size = BodyAnimator.get().puppetHeldSize(entity);
        if (size != 1.0F) {
            poseStack.scale(size, size, size);
        }
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void diegesis$handsFreeAtStation(PoseStack poseStack, MultiBufferSource buffer, int packedLight, LivingEntity entity,
            float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch,
            CallbackInfo ci) {
        BodyAnimator animator = BodyAnimator.get();
        if (animator.holdsForPuppet(entity)) {
            for (HumanoidArm side : HumanoidArm.values()) {
                ItemStack held = animator.puppetHolds(entity, side);
                if (!held.isEmpty()) {
                    poseStack.pushPose();
                    renderArmWithItem(entity, held, side == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                            : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, side, poseStack, buffer, packedLight);
                    poseStack.popPose();
                }
            }
            ci.cancel();
            return;
        }
        ItemStack carried = animator.carried(entity);
        boolean hides = animator.hidesHeld(entity);
        InteractionHand inScene = hides ? null : ClientStations.get().handInScene(entity);
        if (inScene != null) {
            // A held station whose scene shows the held item itself (a rod laid out before the face): it has left the hand
            // for the scene, and is not drawn in both. The other hand keeps its own thing.
            InteractionHand other = inScene == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            boolean mainRight = entity.getMainArm() == HumanoidArm.RIGHT;
            HumanoidArm keptArm = (other == InteractionHand.MAIN_HAND) == mainRight ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            ItemStack kept = entity.getItemInHand(other);
            poseStack.pushPose();
            if (!kept.isEmpty()) {
                renderArmWithItem(entity, kept, keptArm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                        : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, keptArm, poseStack, buffer, packedLight);
            }
            HumanoidArm working = animator.workingArm(entity);
            if (!carried.isEmpty() && (working != keptArm || kept.isEmpty())) {
                animator.holdCarried(entity, poseStack);
                renderArmWithItem(entity, carried, working == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                        : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, working, poseStack, buffer, packedLight);
            }
            poseStack.popPose();
            ci.cancel();
            return;
        }
        if (carried.isEmpty()) {
            if (hides) {
                ci.cancel();
            }
            return;
        }
        HumanoidArm arm = animator.workingArm(entity);
        if (!hides) {
            // The hands keep their own things (a held station's item in the other hand): the carried one only joins them, in a
            // working hand that is empty, and the game draws the rest.
            boolean mainWorks = entity.getMainArm() == arm;
            if (!(mainWorks ? entity.getMainHandItem() : entity.getOffhandItem()).isEmpty()) {
                return;
            }
        }
        poseStack.pushPose();
        animator.holdCarried(entity, poseStack);
        renderArmWithItem(entity, carried, arm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, arm, poseStack, buffer, packedLight);
        poseStack.popPose();
        if (hides) {
            ci.cancel();
        }
    }
}
