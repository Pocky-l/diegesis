package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * An elytra goes with the back of a model a puppet plays ({@code ModelPuppet}): sitting down, leaning, sinking to its knees. A
 * cape does by itself here: it hangs on a body posed as the model's.
 */
@Mixin(WingsLayer.class)
abstract class WingsLayerMixin {
    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I"
            + "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0,
                    shift = At.Shift.AFTER), require = 0)
    private void diegesis$onBack(PoseStack poseStack, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot,
            float xRot, CallbackInfo ci) {
        BodyAnimator.get().toBack(state, poseStack);
    }
}
