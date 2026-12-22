package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandsSession;

/**
 * Bare tracked hands. Vivecraft draws each controller's item from the head of this method and ends it there, at priority 999: a
 * hook at the usual 1000 comes after that and never runs in VR, so this one has a mixin of its own before it.
 */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 900)
abstract class HeldStackMixin {
    /**
     * Tracked hands at a station hold nothing of the hotbar: the selected stack (or the off hand's, which is never moved aside)
     * stayed in the hand while things were taken in the fist.
     */
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack diegesis$emptyHandsAtStation(ItemStack stack) {
        return !stack.isEmpty() && HandsSession.station() != null && Hands.isActive() ? ItemStack.EMPTY : stack;
    }
}
