package com.pockyl.diegesis.fabric.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;

/**
 * Fabric API ends the block use from its own injection when a mod takes the click in {@code UseBlockCallback}, and an injection at
 * the method's returns does not see that end. The game's call is wrapped, so a click another mod took is known here too. The call
 * and not the method: {@code @WrapMethod} needs Fabric Loader 0.16, and this line runs from 0.15.
 */
@Mixin(Minecraft.class)
abstract class MinecraftFabricMixin {
    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult diegesis$useReturned(MultiPlayerGameMode gameMode, LocalPlayer player, InteractionHand hand,
            BlockHitResult hit, Operation<InteractionResult> original) {
        InteractionResult result = original.call(gameMode, player, hand, hit);
        DiegesisClientRuntime.useReturned(player, hand, hit, result);
        return result;
    }
}
