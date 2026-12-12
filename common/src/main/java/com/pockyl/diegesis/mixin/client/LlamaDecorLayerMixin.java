package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.LlamaDecorLayer;
import net.minecraft.world.entity.animal.horse.Llama;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.entity.EntityPoses;

/** A llama's carpet is drawn with a model of its own: it moves with the gesture the llama plays, staying on the body. */
@Mixin(LlamaDecorLayer.class)
abstract class LlamaDecorLayerMixin {
    @Shadow
    @Final
    private LlamaModel<Llama> model;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "ILnet/minecraft/world/entity/animal/horse/Llama;FFFFFF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/LlamaModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractChestedHorse;FFFFF)V",
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$pose(PoseStack pose, MultiBufferSource buffers, int light, Llama llama, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        EntityPoses.get().pose(llama, model, partialTick);
    }
}
