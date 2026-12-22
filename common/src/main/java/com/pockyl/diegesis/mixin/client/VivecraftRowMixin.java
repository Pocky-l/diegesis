package com.pockyl.diegesis.mixin.client;

import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * Vivecraft rows a boat by how fast either hand moves, whatever it holds: a rod swung or its reel turned would row the player
 * away. While a hand's use asks for still swings ({@code HandUse.stillsSwing}) no hand rows; the movement keys do as ever.
 * Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.RowTracker", remap = false)
abstract class VivecraftRowMixin {
    @Inject(method = "isActive", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$noOars(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (Hands.stillsSwing(InteractionHand.MAIN_HAND) || Hands.stillsSwing(InteractionHand.OFF_HAND))) {
            cir.setReturnValue(false);
        }
    }
}
