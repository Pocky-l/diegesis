package com.pockyl.diegesis.impl;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.station.StationType;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Every registered station type, looked up by id and by block state. */
public final class StationRegistry {
    private static final Map<ResourceLocation, StationType> BY_ID = new ConcurrentHashMap<>();
    private static final Map<Block, List<StationType>> BY_BLOCK = new ConcurrentHashMap<>();
    private static final List<StationType> BY_TAG = new CopyOnWriteArrayList<>();
    private static final List<StationType> HELD = new CopyOnWriteArrayList<>();
    private static final List<StationType> ENTITY = new CopyOnWriteArrayList<>();

    private StationRegistry() {
    }

    public static StationType register(StationType type) {
        StationType previous = BY_ID.putIfAbsent(type.id(), type);
        if (previous != null) {
            throw new IllegalStateException("Station " + type.id() + " is registered twice");
        }
        type.blocks().forEach(block -> BY_BLOCK.computeIfAbsent(block, key -> new CopyOnWriteArrayList<>()).add(type));
        if (type.isHeld()) {
            HELD.add(type);
        } else if (type.isEntity()) {
            ENTITY.add(type);
        } else if (!type.tags().isEmpty() || type.hasLateBlocks()) {
            BY_TAG.add(type);
        }
        DiegesisMod.LOGGER.debug("Registered station {}", type.id());
        return type;
    }

    public static Optional<StationType> byId(ResourceLocation id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    /** The first station that matches the block state: stations listing the block directly win over tag matches. */
    public static Optional<StationType> find(BlockState state) {
        List<StationType> direct = BY_BLOCK.get(state.getBlock());
        if (direct != null) {
            for (StationType type : direct) {
                if (type.matches(state)) {
                    return Optional.of(type);
                }
            }
        }
        for (StationType type : BY_TAG) {
            if (type.matches(state)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    /** The first held station a stack in a hand belongs to, in the order they were registered. */
    public static Optional<StationType> findHeld(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        for (StationType type : HELD) {
            if (type.matchesHeld(stack)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    /** Whether any held station is registered: the use of an item is looked at only then. */
    public static boolean hasHeld() {
        return !HELD.isEmpty();
    }

    /**
     * The first entity station, in the order they were registered, that {@code entity} belongs to and that a use by {@code player}
     * opens now ({@link StationType#entityOpenCondition()}). A condition that throws counts as a no, and is reported to
     * {@code failed}.
     */
    public static Optional<StationType> findEntity(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity,
            java.util.function.BiConsumer<StationType, RuntimeException> failed) {
        return findEntity(player, entity, false, failed);
    }

    /**
     * The first entity station that takes a ridden animal's inventory ({@code MenuBinding.mount()}) as the server opens it for
     * {@code entity}: of its kinds, and its open condition lets it through.
     */
    public static Optional<StationType> findMount(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity,
            java.util.function.BiConsumer<StationType, RuntimeException> failed) {
        return findEntity(player, entity, true, failed);
    }

    /**
     * Whether a station over a ridden animal's inventory takes {@code entity}'s kind ({@code matchesEntity}); its open condition
     * is not asked, as it looks at the menu the server has not opened yet. A condition that fails counts as no.
     */
    public static boolean hasMount(net.minecraft.world.entity.Entity entity) {
        for (StationType type : ENTITY) {
            try {
                if (type.menuBinding() != null && type.menuBinding().acceptsMount() && type.matchesEntity(entity)) {
                    return true;
                }
            } catch (RuntimeException e) {
                // Logged where the station opens (findMount).
            }
        }
        return false;
    }

    /** Stations over a mount's inventory open on that inventory's arrival, never on the use: a use looks only at the others. */
    private static Optional<StationType> findEntity(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity,
            boolean mount, java.util.function.BiConsumer<StationType, RuntimeException> failed) {
        if (!mount && com.pockyl.diegesis.api.station.StationTags.keepsStationsClosed(player)) {
            return Optional.empty();
        }
        for (StationType type : ENTITY) {
            boolean takesMount = type.menuBinding() != null && type.menuBinding().acceptsMount();
            if (takesMount != mount) {
                continue;
            }
            try {
                if (type.matchesEntity(entity) && type.entityOpenCondition().test(player, entity)) {
                    return Optional.of(type);
                }
            } catch (RuntimeException e) {
                failed.accept(type, e);
            }
        }
        return Optional.empty();
    }

    /** The entity stations, in the order they were registered. */
    public static List<StationType> entityStations() {
        return java.util.Collections.unmodifiableList(ENTITY);
    }

    /** Whether any entity station is registered: the use of an entity is looked at only then. */
    public static boolean hasEntity() {
        return !ENTITY.isEmpty();
    }

    public static boolean isEmpty() {
        return BY_ID.isEmpty();
    }

    public static Collection<StationType> all() {
        return BY_ID.values();
    }
}
