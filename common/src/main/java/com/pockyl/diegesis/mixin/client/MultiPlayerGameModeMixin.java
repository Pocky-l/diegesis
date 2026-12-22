package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import com.pockyl.diegesis.impl.client.vr.VrTrackers;

/**
 * Keeps a use from reaching a station block while the camera is taken, before anything is sent to the server. The station
 * itself opens from the loader's use-block event (its last listener), so mods that take the click there go first; the use
 * packet the game sends after that event is held back by {@link ClientCommonPacketListenerMixin}. The use of a held station's
 * item opens its scene at the head of the item use, before anything is sent, and the use of an entity its entity station at
 * the head of the entity use (both of the game's calls: the one with the hit point comes first).
 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void diegesis$guardStation(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult result = DiegesisClientRuntime.beforeUseBlock(player, hand, hit);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void diegesis$heldStation(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (VrTrackers.keepsFromUse(hand)) {
            cir.setReturnValue(InteractionResult.PASS);
            return;
        }
        if (player instanceof LocalPlayer local) {
            InteractionResult result = DiegesisClientRuntime.onUseItem(local, hand);
            if (result != null) {
                cir.setReturnValue(result);
            }
        }
    }

    @Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
    private void diegesis$entityStationAt(Player player, Entity entity, EntityHitResult hit, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        diegesis$openEntity(player, entity, hand, cir);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void diegesis$entityStation(Player player, Entity entity, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        diegesis$openEntity(player, entity, hand, cir);
    }

    @Unique
    private static void diegesis$openEntity(Player player, Entity entity, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (player instanceof LocalPlayer local) {
            InteractionResult result = DiegesisClientRuntime.onInteractEntity(local, hand, entity);
            if (result != null) {
                cir.setReturnValue(result);
            }
        }
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void diegesis$endUse(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        DiegesisClientRuntime.afterUseBlock(player, hand, hit, cir.getReturnValue());
    }
}
