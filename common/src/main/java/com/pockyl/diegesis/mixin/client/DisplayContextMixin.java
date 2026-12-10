package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.select.DisplayContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.render.SceneDraw;

/** A thing at a station picks the model a {@code display_context} select gives with no context, not the frame's picture. */
@Mixin(DisplayContext.class)
abstract class DisplayContextMixin {
    @Inject(method = "get(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/multiplayer/ClientLevel;"
            + "Lnet/minecraft/world/entity/LivingEntity;ILnet/minecraft/world/item/ItemDisplayContext;)"
            + "Lnet/minecraft/world/item/ItemDisplayContext;", at = @At("RETURN"), cancellable = true, require = 0)
    private void diegesis$thingAtStation(ItemStack stack, ClientLevel level, LivingEntity owner, int seed, ItemDisplayContext context,
            CallbackInfoReturnable<ItemDisplayContext> cir) {
        if (SceneDraw.isThingAtStation() && cir.getReturnValue() == ItemDisplayContext.FIXED) {
            cir.setReturnValue(ItemDisplayContext.NONE);
        }
    }
}
