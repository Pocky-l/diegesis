package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * The first-person hands go down while the camera sets off to a station and come up again as it lands back, the way they do when
 * the held item changes: they no longer vanish in the first frame and pop back in the last. The game moves them each tick and
 * draws them between ticks, so this only holds them as low as the flight wants.
 */
@Mixin(FirstPersonHandsAndItems.class)
abstract class FirstPersonHandsMixin {
    @Shadow
    private float mainHandHeight;
    @Shadow
    private float offHandHeight;

    @Inject(method = "tick", at = @At("TAIL"))
    private void diegesis$handsAwayAtStation(LocalPlayer player, CallbackInfo ci) {
        float shown = 1.0F - FocusController.get().handAway();
        mainHandHeight = Math.min(mainHandHeight, shown);
        offHandHeight = Math.min(offHandHeight, shown);
        // A hand in a motion is drawn by it; what it holds then comes up into view as it does when it changes.
        if (Motions.get().lowers(player, InteractionHand.MAIN_HAND)) {
            mainHandHeight = 0.0F;
        }
        if (Motions.get().lowers(player, InteractionHand.OFF_HAND)) {
            offHandHeight = 0.0F;
        }
    }
}
