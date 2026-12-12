package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundHorseScreenOpenPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import com.pockyl.diegesis.impl.client.menu.MenuSession;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Takes the menu a menu-backed station expects without making its screen, and notes when the server closes it; holds back
 * the use packet of a block that opened a station. Injected
 * at calls vanilla reaches on the game thread; with no menu station open everything goes on as in vanilla. Slots the
 * server's menu has beyond the station's are left out ({@link MenuSession#beyondMenu}).
 */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Shadow
    private ClientLevel level;

    @Inject(method = "handleOpenScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/MenuScreens;create(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/Minecraft;ILnet/minecraft/network/chat/Component;)V"),
            cancellable = true)
    private void diegesis$takeStationMenu(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (MenuSession.get().onOpenScreen(packet.getType(), packet.getContainerId())) {
            ci.cancel();
        }
    }

    /**
     * The inventory of an animal the player rides or used with shift: vanilla has made its menu the open one; a station over a
     * mount's inventory takes it instead of the screen.
     */
    @Inject(method = "handleHorseScreenOpen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"),
            cancellable = true, require = 0)
    private void diegesis$takeMountMenu(ClientboundHorseScreenOpenPacket packet, CallbackInfo ci) {
        net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && level != null
                && MenuSession.get().onMountScreen(level.getEntity(packet.getEntityId()), player.containerMenu)) {
            ci.cancel();
        }
    }

    /** What a block does by itself waits for the hand that makes it. */
    @Inject(method = "handleBlockEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;blockEvent(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;II)V"),
            cancellable = true, require = 0)
    private void diegesis$holdBlockEvent(ClientboundBlockEventPacket packet, CallbackInfo ci) {
        if (Motions.get().onBlockEvent(level, packet.getPos(), packet.getBlock(), packet.getB0(), packet.getB1())) {
            ci.cancel();
        }
    }

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void diegesis$holdStationUse(Packet<?> packet, CallbackInfo ci) {
        if (DiegesisClientRuntime.dropsPacket(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerClose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;clientSideCloseContainer()V"))
    private void diegesis$noteServerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        MenuSession.get().onServerClose();
    }

    @Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;setItem(IILnet/minecraft/world/item/ItemStack;)V"),
            cancellable = true)
    private void diegesis$skipSlotBeyondStationMenu(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (MenuSession.get().beyondMenu(packet.getContainerId(), packet.getSlot())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;initializeContents(ILjava/util/List;Lnet/minecraft/world/item/ItemStack;)V"),
            cancellable = true)
    private void diegesis$fitContentsToStationMenu(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (MenuSession.get().fitContents(packet.getContainerId(), packet.getStateId(), packet.getItems(), packet.getCarriedItem())) {
            ci.cancel();
        }
    }
}
