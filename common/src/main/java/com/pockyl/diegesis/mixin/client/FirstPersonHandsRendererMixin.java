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
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.focus.HandPlace;
import com.pockyl.diegesis.impl.client.motion.Motions;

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

    /** The player's own hand out in the world ({@code HandMotion}): the motion draws the arm, and the game no item. */
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$handInMotion(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks,
            float xRot, InteractionHand hand, float swing, ItemStack stack, float equipped, PoseStack poseStack,
            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && Motions.get().drawOwnHand(player, hand, stack, poseStack, collector, light)) {
            ci.cancel();
        }
    }

    /** Before it, what the hand held goes down out of the picture, as it does when it changes. */
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float diegesis$stowForMotion(float equipped, PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state,
            float partialTicks, float xRot, InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? equipped : Motions.get().stowed(player, hand, equipped);
    }

    /** And does not swing: the motion is what it does. */
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float diegesis$noSwingInMotion(float swing) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && Motions.get().stillsSwing(player) ? 0.0F : swing;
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
