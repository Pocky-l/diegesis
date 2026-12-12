package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.entity.EntityPoses;

/**
 * An entity's models are set up from its render state as they are drawn: the one of an entity station plays its gesture on them
 * (its own model and a layer's, as a sheep's wool or a cat's collar), and they are put back after.
 */
@Mixin(ModelFeatureRenderer.class)
abstract class ModelFeatureRendererMixin {
    @Inject(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V",
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$entityPose(SubmitNodeStorage.ModelSubmit<?> submit, RenderType renderType, VertexConsumer consumer,
            OutlineBufferSource outlines, MultiBufferSource.BufferSource buffers, CallbackInfo ci) {
        EntityPoses.get().pose(submit.state(), submit.model());
    }

    @Inject(method = "renderModel", at = @At("RETURN"), require = 0)
    private void diegesis$endEntityPose(SubmitNodeStorage.ModelSubmit<?> submit, RenderType renderType, VertexConsumer consumer,
            OutlineBufferSource outlines, MultiBufferSource.BufferSource buffers, CallbackInfo ci) {
        EntityPoses.get().endPose();
    }
}
