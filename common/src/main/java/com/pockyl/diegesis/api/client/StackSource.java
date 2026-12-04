package com.pockyl.diegesis.api.client;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.ApiStatus;

import java.util.List;

/**
 * Stacks a player has beyond the vanilla inventory, kept by another mod (an inventory extended past its 36 slots, a backpack),
 * offered at a station beside the inventory's own. A drawer with the {@code hotbar} layout shows those the station can use
 * ({@link StationView#setInventoryFilter}) in rows of their own over the inventory's ({@code extra_rows}), with their tooltips
 * and recipe viewer keys. They are in no slot the station's menu or actions reach, so a click on one is the source's to answer:
 * it brings the stack where the station can take it, into the inventory. Added with {@link DiegesisClient#addStackSource}.
 */
@ApiStatus.Experimental
public interface StackSource {
    /**
     * The stacks to offer now, in a fixed order: the index of a stack is what {@link #click} is told. Asked every frame while a
     * station shows them, on the client; empty stacks are skipped. The list and its stacks are read, never changed.
     */
    List<ItemStack> stacks(Player player);

    /**
     * The player clicked the stack at {@code index} of {@link #stacks} with the left (0) or right (1) mouse button, shift held or
     * not. True when the click was taken; false lets it go nowhere.
     */
    boolean click(StationView station, int index, int button, boolean shift);
}
