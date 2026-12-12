package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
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
    @Inject(method = "prepareModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V",
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$entityPose(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        EntityPoses.get().pose(submit.state(), submit.model());
    }

    @Inject(method = "prepareModel", at = @At("RETURN"), require = 0)
    private void diegesis$endEntityPose(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        EntityPoses.get().endPose();
    }
}
