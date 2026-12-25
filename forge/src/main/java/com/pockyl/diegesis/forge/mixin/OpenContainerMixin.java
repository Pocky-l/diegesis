package com.pockyl.diegesis.forge.mixin;

import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.network.PlayMessages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.menu.MenuSession;

/**
 * The common {@code ClientPacketListenerMixin} for a menu opened through Forge ({@code NetworkHooks.openScreen}): it comes
 * in Forge's own packet, which makes the screen without vanilla's {@code handleOpenScreen}. Injected into the part that runs on
 * the game thread. A Forge that names it otherwise only loses this, hence {@code require = 0}.
 */
@Mixin(value = PlayMessages.OpenContainer.class, remap = false)
abstract class OpenContainerMixin {
    @Inject(method = "lambda$handle$1(Lnet/minecraftforge/network/PlayMessages$OpenContainer;)V", at = @At("HEAD"),
            cancellable = true, require = 0, remap = false)
    private static void diegesis$takeStationMenu(PlayMessages.OpenContainer message, CallbackInfo ci) {
        MenuType<?> type = message.getType();
        int id = message.getWindowId();
        if (type != null && MenuSession.get().onOpenScreen(type, id,
                inventory -> type.create(id, inventory, message.getAdditionalData()))) {
            message.getAdditionalData().release();
            ci.cancel();
        }
    }
}
