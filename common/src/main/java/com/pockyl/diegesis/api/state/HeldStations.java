package com.pockyl.diegesis.api.state;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import com.pockyl.diegesis.api.station.StationType;

/**
 * The state of a held station ({@link StationType#isHeld()}) lives on its item stack: what was put into it, its controls and
 * its own data go wherever the item goes. The library writes it on the server whenever it changes while the scene is open
 * and when the player leaves; read it from your own code for a tooltip, an item model or the item's own use (a rod that
 * casts with the reel and hook put on it).
 *
 * <pre>{@code
 * StationState rod = HeldStations.state(stack, MyStations.ROD, level.registryAccess());
 * boolean baited = !rod.getItem(SlotRef.of("bait")).isEmpty();
 * }</pre>
 *
 * One stack keeps one state, whatever its count: give held stations items that do not stack. The state is a key of the
 * stack's {@code minecraft:custom_data} component; items in it need the registries, as {@link StationState#save} does.
 */
public final class HeldStations {
    /** The key of the state in the stack's custom data. */
    public static final String KEY = "diegesis:station";

    private HeldStations() {
    }

    /** Whether the stack carries a held station's state. */
    public static boolean hasState(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(KEY, Tag.TAG_COMPOUND);
    }

    /** A copy of the state the stack carries, for {@code type}'s schema; a fresh one (the schema's defaults) when it has none. */
    public static StationState state(ItemStack stack, StationType type, HolderLookup.Provider registries) {
        StationState state = new StationState(type.schema());
        load(stack, state, registries);
        return state;
    }

    /** Reads the stack's state into {@code state}; leaves it as it is when the stack has none. */
    public static void load(ItemStack stack, StationState state, HolderLookup.Provider registries) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return;
        }
        CompoundTag tag = data.copyTag();
        if (tag.contains(KEY, Tag.TAG_COMPOUND)) {
            state.load(tag.getCompound(KEY), registries);
        }
    }

    /**
     * Writes {@code state} onto the stack. Only on the server, and not while the stack's scene is open (the library writes it
     * then): to set an item up from code, a rod crafted with its reel already on.
     */
    public static void save(ItemStack stack, StationState state, HolderLookup.Provider registries) {
        CompoundTag saved = state.save(registries);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, saved));
    }

    /** Removes the state from the stack: its scene starts over with the schema's defaults. Items it held are gone with it. */
    public static void clear(ItemStack stack) {
        if (hasState(stack)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
        }
    }
}
