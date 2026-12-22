package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * The first-person hands go down while the camera sets off to a station and come up again as it lands back, the way they do when
 * the held item changes: they no longer vanish in the first frame and pop back in the last. The game moves them each tick and
 * draws them between ticks, so this only holds them as low as the flight wants.
 */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Shadow
    private float mainHandHeight;
    @Shadow
    private float offHandHeight;

    @Inject(method = "tick", at = @At("TAIL"))
    private void diegesis$handsAwayAtStation(CallbackInfo ci) {
        float shown = 1.0F - FocusController.get().handAway();
        mainHandHeight = Math.min(mainHandHeight, shown);
        offHandHeight = Math.min(offHandHeight, shown);
        // A hand in a motion is drawn by it; what it holds then comes up into view as it does when it changes.
        LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        if (Motions.get().lowers(player, InteractionHand.MAIN_HAND)) {
            mainHandHeight = 0.0F;
        }
        if (Motions.get().lowers(player, InteractionHand.OFF_HAND)) {
            offHandHeight = 0.0F;
        }
    }

    /**
     * No hands at all once they have gone down. {@code GameRendererMixin} stops the game drawing them, but a shader pack under Iris
     * draws them itself, straight through this method, and a sliver of the held item stayed in view at the station.
     */
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$noHandsAtStation(float partialTick, PoseStack poseStack, MultiBufferSource.BufferSource buffer,
                                           LocalPlayer player, int light, CallbackInfo ci) {
        if (FocusController.get().isHandGone()) {
            ci.cancel();
        }
    }

    /** The player's own hand out in the world ({@code HandMotion}): the motion draws the arm, and the game no item. */
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void diegesis$handInMotion(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing,
            ItemStack stack, float equipped, PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (Motions.get().drawOwnHand(player, hand, stack, poseStack, buffer, light)) {
            ci.cancel();
        }
    }

    /** Before it, what the hand held goes down out of the picture, as it does when it changes. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float diegesis$stowForMotion(float equipped, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand) {
        return Motions.get().stowed(player, hand, equipped);
    }

    /** And does not swing: the motion is what it does. */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float diegesis$noSwingInMotion(float swing, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand) {
        return Motions.get().stillsSwing(player) ? 0.0F : swing;
    }

    /**
     * Tracked hands at a station hold nothing of the hotbar: Vivecraft draws each controller's item through this method, and the
     * selected stack (or the off hand's, which is never moved aside) stayed in the hand while things were taken in the fist. Not
     * a hand that is a mod's own use of it in the world: what it holds is that use's (a device in the hand).
     */
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack diegesis$emptyHandsAtStation(ItemStack stack, AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand) {
        return !stack.isEmpty() && com.pockyl.diegesis.impl.client.hands.HandsSession.station() != null
                && com.pockyl.diegesis.impl.client.hands.Hands.isActive()
                && !com.pockyl.diegesis.impl.client.hands.Hands.uses().isHidden(hand) ? ItemStack.EMPTY : stack;
    }
}
