package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.entity.EntityPoses;

/** A layer with a model of its own (a sheep's wool, a cat's collar) moves with the gesture its entity plays. */
@Mixin(RenderLayer.class)
abstract class RenderLayerMixin {
    @Inject(method = "coloredCutoutModelCopyLayerRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;"
            + "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER), require = 0)
    private static <T extends LivingEntity> void diegesis$pose(EntityModel<T> parent, EntityModel<T> model, ResourceLocation texture,
            PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float headYaw, float headPitch, float partialTick, float red, float green, float blue, CallbackInfo ci) {
        EntityPoses.get().pose(entity, model, partialTick);
    }
}
