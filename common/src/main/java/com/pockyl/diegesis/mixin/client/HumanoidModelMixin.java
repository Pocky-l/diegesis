package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Lays the stance of a player working at a station over their model, after the game and other mods posed it: their pose is what
 * the stance is blended from, so a mod that poses the model's own parts keeps working under it. Its priority puts this hook
 * behind theirs at the end of the setup.
 *
 * <p>The game poses a model from the player's render state, and every model drawn for that player gets the same state: the
 * body and each piece of armour. The stance is found by that state, so they all take it, and the first-person hand, posed
 * from no state of a working player, stays as it is. Each setup starts from the rest pose: nothing has to be put back.
 */
@Mixin(value = HumanoidModel.class, priority = 1500)
abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void diegesis$stanceAtStation(HumanoidRenderState state, CallbackInfo ci) {
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        BodyAnimator.get().pose(model, state);
        if (!(model instanceof PlayerModel)) {
            // The player's own model: after other mods' animations (PlayerModelMotionMixin).
            Motions.get().pose(model, state);
        }
    }
}
