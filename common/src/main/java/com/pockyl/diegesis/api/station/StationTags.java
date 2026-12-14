package com.pockyl.diegesis.api.station;

import com.pockyl.diegesis.api.Diegesis;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Item tags the library reads. */
public final class StationTags {
    /**
     * Items whose own use on a block or an entity goes before any station: with one in the main hand, using a station's block or
     * entity does what it does without the library (a wand that turns the block into another, a tool held on it). Another mod
     * adds its items through a data pack: {@code data/diegesis/tags/items/never_opens_stations.json}. The tag comes from the
     * server: on a server without the library it is empty, and the stations open as before.
     */
    @SuppressWarnings("removal")
    public static final TagKey<Item> NEVER_OPENS_STATIONS = TagKey.create(Registries.ITEM,
            new ResourceLocation(Diegesis.MOD_ID, "never_opens_stations"));

    /**
     * Things that set fire: a flint and steel, a fire charge, another mod's lighter. Fire is never meant for a station's places:
     * a station opened with one in the hand has {@code StationView.openedByUse()} false, so nothing lays it down, and one held on
     * a block it lights (an unlit campfire or candle) keeps the block closed. Another mod adds its lighters through a data pack:
     * {@code data/diegesis/tags/items/igniters.json}. Flint and steel and fire charges count without the tag too.
     */
    @SuppressWarnings("removal")
    public static final TagKey<Item> IGNITERS = TagKey.create(Registries.ITEM, new ResourceLocation(Diegesis.MOD_ID, "igniters"));

    private StationTags() {
    }

    /** Whether the item in {@code player}'s main hand keeps block and entity stations closed. */
    public static boolean keepsStationsClosed(Player player) {
        return player.getMainHandItem().is(NEVER_OPENS_STATIONS);
    }

    /** Whether {@code stack} sets fire ({@link #IGNITERS}, or any flint and steel or fire charge, also on a server without the tag). */
    public static boolean isIgniter(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(IGNITERS) || stack.getItem() instanceof FlintAndSteelItem
                || stack.getItem() instanceof FireChargeItem);
    }

    /**
     * Whether {@code player} holds an igniter in the main hand on a block it lights, by the game's own test: an unlit campfire,
     * candle or candle cake. The block's own use goes on, as without the library. A station on another block lit by hand (a
     * stove) leaves it out in its open condition with {@link #isIgniter}.
     */
    public static boolean lightsBlock(Player player, BlockState state) {
        return isIgniter(player.getMainHandItem())
                && (CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state));
    }
}
