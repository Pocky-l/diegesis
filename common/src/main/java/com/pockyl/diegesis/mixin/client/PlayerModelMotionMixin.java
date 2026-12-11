package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.motion.Beds;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Lays a hand's motion out in the world ({@code HandMotion}) over the model's pose: after playerAnimator (2001), whose animations
 * of walking and standing would have the arm back.
 */
@Mixin(value = PlayerModel.class, priority = 2500)
abstract class PlayerModelMotionMixin {
    @Unique
    private boolean diegesis$moved;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void diegesis$backFromMotion(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (!diegesis$moved) {
            return;
        }
        diegesis$moved = false;
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.head.resetPose();
        model.body.resetPose();
        model.rightArm.resetPose();
        model.leftArm.resetPose();
        model.rightLeg.resetPose();
        model.leftLeg.resetPose();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void diegesis$handInMotion(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (BodyAnimator.get().isDrawing(entity)) {
            PlayerModel<?> model = (PlayerModel<?>) (Object) this;
            diegesis$moved |= Motions.get().pose(model, entity);
            diegesis$moved |= Beds.get().pose(model, entity);
        }
    }
}
