package com.pockyl.diegesis.mixin.client;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandSolid;

/**
 * Solid hands ({@link HandSolid}): Vivecraft draws each controller's hand and what it holds at the place this answers, in the
 * world; moved out of a block's surface there, the drawn hand rests on it. Nothing without Vivecraft, nothing while working
 * by hand is off.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.render.helpers.RenderHelper", remap = false)
abstract class VivecraftHandPlaceMixin {
    @Inject(method = "getControllerRenderPos", at = @At("RETURN"), cancellable = true, require = 0)
    private static void diegesis$solidHand(int controller, CallbackInfoReturnable<Vec3> cir) {
        if (controller < 0 || controller > 1 || !Hands.isActive() || cir.getReturnValue() == null) {
            return;
        }
        Vec3 offset = HandSolid.offset(InteractionHand.values()[controller]);
        if (offset.lengthSqr() > 0.0) {
            cir.setReturnValue(cir.getReturnValue().add(offset));
        }
    }
}
