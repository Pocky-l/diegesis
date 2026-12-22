package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.hands.Hands;

/**
 * Vivecraft changes the held stack when a hand goes behind the head, unless a grip is shut meanwhile. A rod drawn far back with
 * the use button held would be put away in the middle of the cast: not while a hand whose use asks for still swings
 * ({@code HandUse.stillsSwing}) is using what it holds. Nothing without Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.gameplay.trackers.BackpackTracker", remap = false)
abstract class VivecraftBackpackMixin {
    @Inject(method = "isActive", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$keepWhatIsSwung(LocalPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && player != null && player.isUsingItem() && Hands.stillsSwing(player.getUsedItemHand())) {
            cir.setReturnValue(false);
        }
    }
}
