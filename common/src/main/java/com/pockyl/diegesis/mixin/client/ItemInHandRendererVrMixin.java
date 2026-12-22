package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.pockyl.diegesis.impl.client.hands.HandLooks;

/**
 * What a tracked hand is shown to hold: nothing of the hotbar at a station, where things are taken in the fist, and nothing that a
 * mod draws itself ({@code HandLook}). Vivecraft draws arm and item at the head of this method and ends it there, from a mixin of
 * priority 999: anything of ours at the same head has to come before it, so this one is apart from {@link ItemInHandRendererMixin}.
 */
@Mixin(value = ItemInHandRenderer.class, priority = 900)
abstract class ItemInHandRendererVrMixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack diegesis$shownInTrackedHand(ItemStack stack, AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand) {
        return HandLooks.shown(hand, stack);
    }
}
