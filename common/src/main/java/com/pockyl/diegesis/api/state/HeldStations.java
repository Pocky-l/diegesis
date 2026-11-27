package com.pockyl.diegesis.api.state;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import com.pockyl.diegesis.api.station.StationType;

/**
 * The state of a held station ({@link StationType#isHeld()}) lives on its item stack: what was put into it, its controls and
 * its own data go wherever the item goes. The library writes it on the server whenever it changes while the scene is open
 * and when the player leaves; read it from your own code for a tooltip, an item model or the item's own use (a rod that
 * casts with the reel and hook put on it).
 *
 * <pre>{@code
 * StationState rod = HeldStations.state(stack, MyStations.ROD);
 * boolean baited = !rod.getItem(SlotRef.of("bait")).isEmpty();
 * }</pre>
 *
 * One stack keeps one state, whatever its count: give held stations items that do not stack.
 */
public final class HeldStations {
    /** The key of the state in the stack's tag. */
    public static final String KEY = "diegesis:station";

    private HeldStations() {
    }

    /** Whether the stack carries a held station's state. */
    public static boolean hasState(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(KEY, Tag.TAG_COMPOUND);
    }

    /** A copy of the state the stack carries, for {@code type}'s schema; a fresh one (the schema's defaults) when it has none. */
    public static StationState state(ItemStack stack, StationType type) {
        StationState state = new StationState(type.schema());
        load(stack, state);
        return state;
    }

    /** Reads the stack's state into {@code state}; leaves it as it is when the stack has none. */
    public static void load(ItemStack stack, StationState state) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(KEY, Tag.TAG_COMPOUND)) {
            state.load(tag.getCompound(KEY));
        }
    }

    /**
     * Writes {@code state} onto the stack. Only on the server, and not while the stack's scene is open (the library writes it
     * then): to set an item up from code, a rod crafted with its reel already on.
     */
    public static void save(ItemStack stack, StationState state) {
        stack.getOrCreateTag().put(KEY, state.save());
    }

    /** Removes the state from the stack: its scene starts over with the schema's defaults. Items it held are gone with it. */
    public static void clear(ItemStack stack) {
        stack.removeTagKey(KEY);
    }
}
