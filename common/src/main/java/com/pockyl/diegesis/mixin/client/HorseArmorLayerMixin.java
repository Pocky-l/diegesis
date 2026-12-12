package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.entity.EntityPoses;

/** A horse's armour is drawn with a model of its own: it moves with the gesture the horse plays, staying on the body. */
@Mixin(HorseArmorLayer.class)
abstract class HorseArmorLayerMixin {
    @Shadow
    @Final
    private HorseModel<Horse> model;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "ILnet/minecraft/world/entity/animal/horse/Horse;FFFFFF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/HorseModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;FFFFF)V",
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$pose(PoseStack pose, MultiBufferSource buffers, int light, Horse horse, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        EntityPoses.get().pose(horse, model, partialTick);
    }
}
