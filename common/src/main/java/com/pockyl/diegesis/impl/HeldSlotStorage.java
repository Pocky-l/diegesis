package com.pockyl.diegesis.impl;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationType;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A held station's slot group that is the held item's own slots ({@code StationType.Builder#heldSlots}): whatever stack the hand
 * has now, asked again whenever it is another object (a client's hand gets a new stack each time the server sends a change).
 */
public final class HeldSlotStorage implements SlotStorage {
    private final Supplier<ItemStack> hand;
    private final Function<ItemStack, SlotStorage> slots;
    private final int size;
    @Nullable
    private ItemStack seen;
    @Nullable
    private SlotStorage current;

    private HeldSlotStorage(Supplier<ItemStack> hand, Function<ItemStack, SlotStorage> slots, int size) {
        this.hand = hand;
        this.slots = slots;
        this.size = size;
    }

    /** Binds every group of {@code type} that is the held item's own to the stack {@code hand} gives. */
    public static void bind(StationType type, StationState state, Supplier<ItemStack> hand) {
        type.heldSlots().forEach((group, slots) -> state.bindSlots(group,
                new HeldSlotStorage(hand, slots, type.schema().slotGroups().get(group).size())));
    }

    @Nullable
    private SlotStorage current() {
        ItemStack now = hand.get();
        if (now != seen) {
            seen = now;
            current = now.isEmpty() ? null : slots.apply(now);
        }
        return current;
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public ItemStack get(int index) {
        SlotStorage storage = current();
        return storage == null || index >= storage.size() ? ItemStack.EMPTY : storage.get(index);
    }

    @Override
    public void set(int index, ItemStack stack) {
        SlotStorage storage = current();
        if (storage != null && index < storage.size()) {
            storage.set(index, stack);
        }
    }

    @Override
    public boolean mayPlace(int index, ItemStack stack) {
        SlotStorage storage = current();
        return storage != null && index < storage.size() && storage.mayPlace(index, stack);
    }

    @Override
    public int limit(int index, ItemStack stack) {
        SlotStorage storage = current();
        return storage == null || index >= storage.size() ? 0 : storage.limit(index, stack);
    }
}
