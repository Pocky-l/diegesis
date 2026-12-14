package com.pockyl.diegesis.api.station;

import com.pockyl.diegesis.api.Diegesis;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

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

    private StationTags() {
    }

    /** Whether the item in {@code player}'s main hand keeps block and entity stations closed. */
    public static boolean keepsStationsClosed(Player player) {
        return player.getMainHandItem().is(NEVER_OPENS_STATIONS);
    }
}
