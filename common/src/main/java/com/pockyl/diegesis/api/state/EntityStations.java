package com.pockyl.diegesis.api.state;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.EntityData;

/**
 * The state of an entity station ({@link StationType#isEntity()}) lives on its entity, one per station: what was put into its
 * kept slots (saddlebags on a donkey), its controls and its own data stay with the animal, saved with it. The library writes it
 * on the server whenever it changes while the station is open; read it from your own code (a sheep sheared today, a bell on a
 * cow). An entity that is a {@link StationHost} itself keeps the state its own way instead.
 *
 * <pre>{@code
 * StationState bags = EntityStations.state(donkey, MyStations.SADDLEBAGS);
 * boolean full = !bags.isEmpty();
 * }</pre>
 *
 * When the entity is killed or discarded, the items in its stations' slots fall where it was. Only the server has it: a client
 * never gets an entity's saved data.
 */
public final class EntityStations {
    /** The key of the states in the entity's saved data: a compound by station id. */
    public static final String KEY = "diegesis:stations";

    private EntityStations() {
    }

    /** Whether the entity carries a state of {@code type}. */
    public static boolean hasState(Entity entity, StationType type) {
        CompoundTag all = EntityData.of(entity).diegesis$stations(false);
        return all != null && all.contains(type.id().toString(), Tag.TAG_COMPOUND);
    }

    /** A copy of the state of {@code type} on the entity; a fresh one (the schema's defaults) when it has none. */
    public static StationState state(Entity entity, StationType type) {
        StationState state = new StationState(type.schema());
        load(entity, type, state);
        return state;
    }

    /** Reads the entity's state of {@code type} into {@code state}; leaves it as it is when the entity has none. */
    public static void load(Entity entity, StationType type, StationState state) {
        CompoundTag all = EntityData.of(entity).diegesis$stations(false);
        if (all != null && all.contains(type.id().toString(), Tag.TAG_COMPOUND)) {
            state.load(all.getCompound(type.id().toString()), entity.registryAccess());
        }
    }

    /**
     * Writes {@code state} as the entity's state of {@code type}. Only on the server, and not while the station is open (the
     * library writes it then): to set an animal up from code, a pack horse spawned with its bags filled.
     */
    public static void save(Entity entity, StationType type, StationState state) {
        EntityData.of(entity).diegesis$stations(true).put(type.id().toString(), state.save(entity.registryAccess()));
    }

    /** Removes the entity's state of {@code type}: its station starts over with the schema's defaults. Items in it are gone. */
    public static void clear(Entity entity, StationType type) {
        CompoundTag all = EntityData.of(entity).diegesis$stations(false);
        if (all != null) {
            all.remove(type.id().toString());
        }
    }
}
