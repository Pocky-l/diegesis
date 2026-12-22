package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.pockyl.diegesis.impl.client.hands.HandLooks;
import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandsSession;

/**
 * Bare tracked hands. Vivecraft draws each controller's item from the head of this method and ends it there, at priority 999: a
 * hook at the usual 1000 comes after that and never runs in VR, so this one has a mixin of its own before it.
 */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 900)
abstract class HeldStackMixin {
    /**
     * A stack a mod draws in the hand by itself ({@code HandLook}) is not drawn here too. And tracked hands at a station hold
     * nothing of the hotbar: the selected stack (or the off hand's, which is never moved aside) stayed in the hand while things
     * were taken in the fist. Not a hand that is a mod's own use of it in the world: what it holds is that use's (a device in the
     * hand). The item whose own station is open is in that station's scene.
     */
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack diegesis$bareHand(ItemStack stack, PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float partialTick,
            float pitch, InteractionHand hand) {
        if (stack.isEmpty() || !Hands.isActive()) {
            return stack;
        }
        return HandLooks.draws(hand) || HandsSession.isHolder(hand) || HandsSession.station() != null && !Hands.uses().isHidden(hand) ? ItemStack.EMPTY : stack;
    }
}
