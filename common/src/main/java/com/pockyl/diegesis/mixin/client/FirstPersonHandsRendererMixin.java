package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.focus.HandPlace;

/**
 * No hands at all once they have gone down ({@code FirstPersonHandsMixin}). {@code GameRendererMixin} stops the game drawing them,
 * but a shader pack under Iris draws them itself, straight through this method, and a sliver of the held item stayed in view at
 * the station.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsRendererMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$noHandsAtStation(float partialTicks, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
            PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state,
            CallbackInfo ci) {
        if (FocusController.get().isHandGone()) {
            ci.cancel();
        }
    }

    /** Where the hand is seen, for a held scene that sets out from it. */
    @Inject(method = "submitArmWithItem", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void diegesis$noteHand(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks,
            float xRot, InteractionHand hand, float swing, ItemStack stack, float equipped, PoseStack poseStack,
            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
            HandPlace.drawn(right, stack, RenderSystem.getModelViewMatrixCopy().mul(poseStack.last().pose()));
        }
    }
}
