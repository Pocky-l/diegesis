package com.pockyl.diegesis.neoforge.mixin;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.network.handlers.ClientPayloadHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.menu.MenuSession;

/**
 * The common {@code ClientPacketListenerMixin} for a menu that opens with extra data: NeoForge sends it in a packet of its own
 * and makes the screen without vanilla's {@code handleOpenScreen}. A mod may add such data to every menu, a crafting table's
 * too. A NeoForge that names the method otherwise only loses this, hence {@code require = 0}.
 */
@Mixin(ClientPayloadHandler.class)
abstract class ClientPayloadHandlerMixin {
    @Inject(method = "createMenuScreen", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesis$takeStationMenu(Component name, MenuType<?> type, int id, RegistryFriendlyByteBuf data,
            CallbackInfo ci) {
        if (MenuSession.get().onOpenScreen(type, id, inventory -> type.create(id, inventory, data))) {
            ci.cancel();
        }
    }
}
