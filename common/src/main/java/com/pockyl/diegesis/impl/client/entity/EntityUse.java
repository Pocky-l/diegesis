package com.pockyl.diegesis.impl.client.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

import java.util.function.Predicate;

/**
 * The game's own use of an entity, made from a station: the right click the player would make on it, with a stack of their
 * inventory in the hand for that click. It goes to the server as that click does, so the result is the game's own (wool shorn,
 * milk in the bucket, a wolf tamed), on any server.
 */
public final class EntityUse {
    /** True while a use made here runs: the station's own opening lets it through. */
    private static boolean using;

    private EntityUse() {
    }

    public static boolean isUsing() {
        return using;
    }

    /**
     * Uses {@code entity} with the first stack of the local player's inventory that {@code which} takes: the one in the main hand,
     * then the hotbar, the off hand, then the rest of the inventory (swapped into the hand for the click and back). Returns
     * whether the use was made and the game took it on this client.
     */
    public static boolean use(Entity entity, Predicate<ItemStack> which) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        MultiPlayerGameMode mode = minecraft.gameMode;
        if (player == null || mode == null || entity == null || !entity.isAlive() || player.isSpectator()
                || player.distanceToSqr(entity) >= 36.0) {
            return false;
        }
        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        if (which.test(inventory.getItem(selected))) {
            return click(player, mode, entity, InteractionHand.MAIN_HAND);
        }
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (which.test(inventory.getItem(slot))) {
                inventory.setSelectedSlot(slot);
                try {
                    return click(player, mode, entity, InteractionHand.MAIN_HAND);
                } finally {
                    inventory.setSelectedSlot(selected);
                }
            }
        }
        if (!player.getOffhandItem().isEmpty() && which.test(player.getOffhandItem())) {
            return click(player, mode, entity, InteractionHand.OFF_HAND);
        }
        // From the rest of the inventory: swapped with the hand's slot for the click, as a number key in the inventory does.
        if (player.containerMenu != player.inventoryMenu) {
            return false;
        }
        for (int slot = Inventory.getSelectionSize(); slot < Inventory.INVENTORY_SIZE; slot++) {
            if (which.test(inventory.getItem(slot))) {
                int containerId = player.inventoryMenu.containerId;
                mode.handleContainerInput(containerId, slot, selected, ContainerInput.SWAP, player);
                try {
                    return click(player, mode, entity, InteractionHand.MAIN_HAND);
                } finally {
                    mode.handleContainerInput(containerId, slot, selected, ContainerInput.SWAP, player);
                }
            }
        }
        return false;
    }

    /** The click as the game makes it on an entity (one call with the point on this line), the arm swinging when it took. */
    private static boolean click(LocalPlayer player, MultiPlayerGameMode mode, Entity entity, InteractionHand hand) {
        using = true;
        try {
            EntityHitResult hit = new EntityHitResult(entity, entity.getBoundingBox().getCenter());
            net.minecraft.world.item.component.SwingAnimation swing = player.getItemInHand(hand).getInteractAnimation();
            InteractionResult result = mode.interact(player, entity, hit, hand);
            if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                player.swing(hand, swing, false);
            }
            return result.consumesAction();
        } finally {
            using = false;
        }
    }
}
