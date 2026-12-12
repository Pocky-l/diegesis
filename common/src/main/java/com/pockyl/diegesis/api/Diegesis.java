package com.pockyl.diegesis.api;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationListener;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.Listeners;
import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.impl.server.StationManager;

import java.util.Optional;

/**
 * The library's entry point for common code (both sides). Client-only parts are in
 * {@link com.pockyl.diegesis.api.client.DiegesisClient}.
 *
 * <p>Diegesis turns a block's GUI into an interface inside the world: when a player uses the block, the camera moves to
 * it and the player works with the block's parts directly - drags items onto it, carries objects, turns knobs. A mod
 * describes such an interface as a {@link StationType} (code: which blocks, what state, what rules) and a scene
 * (a JSON file: what is drawn where, what can be touched).
 */
public final class Diegesis {
    public static final String MOD_ID = "diegesis";

    private Diegesis() {
    }

    /** Starts a station type; finish it with {@link StationType.Builder#register()}. */
    public static StationType.Builder station(Identifier id) {
        return StationType.builder(id);
    }

    /** Registers a station type. Call it during mod setup, the same on both sides; a menu station on the client only. */
    public static StationType register(StationType type) {
        return StationRegistry.register(type);
    }

    public static Optional<StationType> stationType(Identifier id) {
        return StationRegistry.byId(id);
    }

    /** The station a block state opens, if any. */
    public static Optional<StationType> stationFor(BlockState state) {
        return StationRegistry.find(state);
    }

    /**
     * Opens the station at {@code pos} for a player from server code, e.g. from your block's {@code use} method when
     * you want to decide yourself when it opens. Returns false when the block is not a station, the player is too far
     * or their client lacks the library (then show your usual GUI).
     */
    public static boolean open(ServerPlayer player, BlockPos pos) {
        return StationManager.get(player.level().getServer()).open(player, pos);
    }

    /**
     * Opens the held station of the stack in the player's {@code hand} from server code, e.g. from your item's {@code use} when
     * you decide yourself when it opens ({@code StationType.Builder.heldItems}). The scene opens a moment later, once the
     * client has placed it in front of the player's face; the station's {@code openWhenHeld} condition is not asked. Returns false
     * when the stack is no held station or the player's client lacks the library.
     */
    public static boolean openHeld(ServerPlayer player, net.minecraft.world.InteractionHand hand) {
        return StationManager.get(player.level().getServer()).offerHeld(player, hand);
    }

    /**
     * Opens the entity station of {@code entity} for a player from server code, e.g. from your mob's {@code mobInteract} when you
     * decide yourself when it opens ({@code StationType.Builder.entities}). {@code type} names the station when several take that
     * entity; null takes the first that does. The camera flies a moment later, once the client has answered; the station's
     * {@code openWhenEntity} condition is not asked. Returns false when no such station takes the entity, it is out of reach or
     * in use by another station, or the player's client lacks the library.
     */
    public static boolean openEntity(ServerPlayer player, net.minecraft.world.entity.Entity entity, Identifier type) {
        return StationManager.get(player.level().getServer()).offerEntity(player, entity, type);
    }

    /** The entity station in use at {@code entity}, if any: one entity has one station open at a time. */
    public static Optional<StationContext> activeStation(net.minecraft.world.entity.Entity entity) {
        return entity.level() instanceof ServerLevel level ? StationManager.get(level.getServer()).active(entity) : Optional.empty();
    }

    /** Ends the player's work at whatever station they use. */
    public static void close(ServerPlayer player) {
        StationManager.get(player.level().getServer()).close(player, true);
    }

    /**
     * Watches the stations of one type, yours or another mod's: hears what players do there and may refuse it, but never
     * allow what the station's own logic refused. Call it during mod setup, the same on both sides.
     */
    @org.jetbrains.annotations.ApiStatus.Experimental
    public static void addListener(Identifier station, StationListener listener) {
        Listeners.add(java.util.Objects.requireNonNull(station, "station"), listener);
    }

    /** Like {@link #addListener(Identifier, StationListener)}, for every station of every mod. */
    @org.jetbrains.annotations.ApiStatus.Experimental
    public static void addListener(StationListener listener) {
        Listeners.add(listener);
    }

    /** A station currently in use at {@code pos}. */
    public static Optional<StationContext> activeStation(ServerLevel level, BlockPos pos) {
        return StationManager.get(level.getServer()).active(level, pos);
    }
}
