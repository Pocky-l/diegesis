package com.pockyl.diegesis.fabric.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;

/**
 * Fabric API ends the block use from its own injection when a mod takes the click in {@code UseBlockCallback}, and an injection at
 * the method's returns does not see that end. The whole method is wrapped, so a click another mod took is known here too.
 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeFabricMixin {
    @WrapMethod(method = "useItemOn")
    private InteractionResult diegesis$useReturned(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            Operation<InteractionResult> original) {
        InteractionResult result = original.call(player, hand, hit);
        DiegesisClientRuntime.useReturned(player, hand, hit, result);
        return result;
    }
}
