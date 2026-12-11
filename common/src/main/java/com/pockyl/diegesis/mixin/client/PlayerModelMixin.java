package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * Lays the stance of a player working at a station over their model, after the game and other mods posed it: their pose is what
 * the stance is blended from, so a mod that poses the model's own parts keeps working under it. Its priority puts this hook
 * behind theirs at the end of the setup.
 *
 * <p>One model serves every player of a skin shape, and the game does not put back all of what the stance moves (the places of
 * the head and torso, the arms' length): the next setup of a model that was posed here starts from its rest pose again.
 */
@Mixin(value = PlayerModel.class, priority = 1500)
abstract class PlayerModelMixin {
    @Unique
    private boolean diegesis$posed;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void diegesis$backToRest(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (!diegesis$posed) {
            return;
        }
        diegesis$posed = false;
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.head.resetPose();
        model.body.resetPose();
        model.rightArm.resetPose();
        model.leftArm.resetPose();
        model.rightLeg.resetPose();
        model.leftLeg.resetPose();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void diegesis$stanceAtStation(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        if (BodyAnimator.get().pose((PlayerModel<?>) (Object) this, entity)) {
            diegesis$posed = true;
        }
        if (BodyAnimator.get().isDrawing(entity)
                && com.pockyl.diegesis.impl.client.motion.Motions.get().pose((PlayerModel<?>) (Object) this, entity)) {
            diegesis$posed = true;
        }
    }
}
