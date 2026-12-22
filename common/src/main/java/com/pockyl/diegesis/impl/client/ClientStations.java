package com.pockyl.diegesis.impl.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.scene.SceneLibrary;
import com.pockyl.diegesis.impl.network.DiegesisNetwork;
import com.pockyl.diegesis.impl.network.Packets;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * The stations this client shows: the one the player works at, the ones others use nearby (the server sends their
 * state), and idle ones whose scene stays visible (found among the block entities around the player).
 */
public final class ClientStations {
    private static final ClientStations INSTANCE = new ClientStations();
    /** Stations farther than this (blocks) are dropped. */
    private static final double KEEP_RANGE = 48.0;
    /** Idle scenes are looked for this far (chunks) around the player. */
    private static final int IDLE_SCAN_CHUNKS = 2;
    private static final int IDLE_SCAN_TICKS = 20;

    private final Map<BlockPos, ClientStation> stations = new HashMap<>();
    /** The held stations among {@link #stations}: asked about every armed model drawn, so kept apart from the many block stations. */
    private final Map<BlockPos, ClientStation> held = new HashMap<>();
    /** The body yaws of the mobs held still by the entity stations shown here, by entity id; refreshed every tick. */
    private final Map<Integer, Float> heldBodies = new HashMap<>();
    /** Stations made only to stand other players' models at: see {@link #forModel}. */
    private final Map<BlockPos, ClientStation> modelOnly = new HashMap<>();
    private ClientLevel level;
    /** The station types the server has; null until it says (and on a server that never does). */
    private Set<ResourceLocation> serverTypes;
    /** The later parts of the protocol the server has, a bit each; 0 until it says. */
    private int serverFeatures;
    private int ticks;
    /** The entity the server holds still for the local player's client-only station, and that station's type; -1 for none. */
    private int holding = -1;
    private ResourceLocation holdingType;

    private ClientStations() {
    }

    public static ClientStations get() {
        return INSTANCE;
    }

    public ClientStation at(BlockPos pos) {
        return stations.get(pos);
    }

    /** The hand of {@code entity} whose item a held station shows in its scene now, or null. */
    public net.minecraft.world.InteractionHand handInScene(net.minecraft.world.entity.Entity entity) {
        if (held.isEmpty() || !(entity instanceof net.minecraft.world.entity.player.Player)) {
            return null;
        }
        for (ClientStation station : held.values()) {
            net.minecraft.world.InteractionHand hand = station.handInScene(entity);
            if (hand != null) {
                return hand;
            }
        }
        return null;
    }

    public Collection<ClientStation> all() {
        return Collections.unmodifiableCollection(stations.values());
    }

    /** The station at {@code pos} for a type, created when missing (or replaced when the type changed). */
    public ClientStation getOrCreate(StationType type, BlockPos pos, Direction facing) {
        if (level == null || level != Minecraft.getInstance().level) {
            stations.clear();
            held.clear();
            level = Minecraft.getInstance().level;
        }
        ClientStation station = stations.get(pos);
        if (station == null || station.type() != type) {
            station = new ClientStation(type, level, pos, facing);
            stations.put(pos.immutable(), station);
            held.remove(pos);
        } else {
            station.setFacing(facing);
        }
        return station;
    }

    /** The held station keyed at {@code pos}, its scene where {@code frame} puts it; created when missing or of another kind. */
    public ClientStation getOrCreateHeld(StationType type, BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame) {
        if (level == null || level != Minecraft.getInstance().level) {
            stations.clear();
            held.clear();
            level = Minecraft.getInstance().level;
        }
        ClientStation station = stations.get(pos);
        if (station == null || station.type() != type || !station.isHeld()) {
            if (station != null) {
                station.clearRemote();
            }
            station = new ClientStation(type, level, pos, frame);
            stations.put(pos.immutable(), station);
            held.put(pos.immutable(), station);
        } else {
            station.setHeldFrame(frame);
        }
        return station;
    }

    /** The entity station keyed at {@code pos}, its scene where {@code frame} puts it; created when missing or of another kind. */
    public ClientStation getOrCreateEntity(StationType type, BlockPos pos, com.pockyl.diegesis.impl.EntityFrame frame) {
        if (level == null || level != Minecraft.getInstance().level) {
            stations.clear();
            held.clear();
            level = Minecraft.getInstance().level;
        }
        ClientStation station = stations.get(pos);
        if (station == null || station.type() != type || !station.isEntity()
                || station.entityFrame().entity() != frame.entity()) {
            if (station != null) {
                station.clearRemote();
            }
            station = new ClientStation(type, level, pos, frame);
            stations.put(pos.immutable(), station);
            held.remove(pos);
        } else {
            station.setEntityFrame(frame);
        }
        return station;
    }

    /**
     * The body yaw a shown entity station holds {@code entity} at ({@code StationType.holdsEntityStill()}, a server station open or
     * watched here), or NaN: the client turns the body as the server does, so the scene stays round it.
     */
    public double heldBody(net.minecraft.world.entity.Entity entity) {
        if (heldBodies.isEmpty()) {
            return Double.NaN;
        }
        Float yaw = heldBodies.get(entity.getId());
        return yaw == null ? Double.NaN : yaw;
    }

    /** The entity station this client shows at the entity with network id {@code entity}, or null. */
    public ClientStation atEntity(int entity) {
        for (ClientStation station : stations.values()) {
            if (station.isEntity() && station.entityFrame().entity() == entity) {
                return station;
            }
        }
        return null;
    }

    /**
     * The station at {@code pos} for showing the model of another player who works there. One the server tells this client of
     * is the one in the world. One it tells nothing of (over a block's own menu, or living on the client) is made here from
     * the block, stood as the working player's client has it, and kept apart: it only says where its things are, it is
     * neither drawn nor run. Null when the block is no such station.
     */
    public ClientStation forModel(BlockPos pos, Direction facing, float turn) {
        ClientStation live = stations.get(pos);
        if (live != null) {
            return live;
        }
        if (level == null || level != Minecraft.getInstance().level) {
            return null;
        }
        ClientStation model = modelOnly.get(pos);
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        if (model != null && model.type().matches(state)) {
            if (model.facing() != facing) {
                model.setFacing(facing);
            }
            model.setTurn(turn);
            return model;
        }
        modelOnly.remove(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type == null || type.authority() == com.pockyl.diegesis.api.station.Authority.SERVER || type.isHeld()
                || SceneLibrary.INSTANCE.scene(type.scene()) == null) {
            return null;
        }
        model = new ClientStation(type, level, pos, facing);
        model.setTurn(turn);
        modelOnly.put(pos.immutable(), model);
        return model;
    }

    /** Whether {@code station} is one of the world's: drawn and run here, its nodes where the player sees them. */
    public boolean isLive(ClientStation station) {
        return stations.get(station.pos()) == station;
    }

    /** Drops the stations kept only for models ({@link #forModel}) at which none works any more. */
    public void keepModelOnly(java.util.function.Predicate<BlockPos> working) {
        if (!modelOnly.isEmpty()) {
            modelOnly.keySet().removeIf(pos -> !working.test(pos) || stations.containsKey(pos));
        }
    }

    /** Whether the server this client plays on has that part of the protocol ({@code BodyState.FEATURE}). */
    public boolean serverHasFeature(int feature) {
        return (serverFeatures & feature) != 0;
    }

    void remove(BlockPos pos) {
        ClientStation station = stations.remove(pos);
        held.remove(pos);
        if (station != null) {
            station.clearRemote();
        }
    }

    public void onScenesReloaded() {
        Minecraft.getInstance().execute(() -> {
            stations.values().forEach(ClientStation::rebuildScene);
            com.pockyl.diegesis.impl.client.body.BodyAnimator.get().onModelsReloaded();
        });
    }

    /**
     * Whether the server this client plays on has the station type: false only once the server has said which it has and this one
     * is not among them (its addon is missing there).
     */
    public boolean serverHas(StationType type) {
        return serverTypes == null || serverTypes.contains(type.id());
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) {
            serverTypes = null;
            serverFeatures = 0;
            holding = -1;
        }
        if (minecraft.level != level) {
            stations.clear();
            held.clear();
            modelOnly.clear();
            level = minecraft.level;
            FocusController.get().reset();
            com.pockyl.diegesis.impl.client.hands.HandsSession.reset();
            HiddenBlocks.sync(java.util.Set.of());
            com.pockyl.diegesis.impl.client.entity.EntityPoses.get().reset();
            holding = -1;
        }
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            return;
        }
        Iterator<ClientStation> iterator = stations.values().iterator();
        while (iterator.hasNext()) {
            ClientStation station = iterator.next();
            boolean stillThere = station.stillThere();
            boolean near = player.distanceToSqr(SubLevels.center(level, station.pos(), true)) < KEEP_RANGE * KEEP_RANGE;
            boolean wanted = station.isFocused() || station.isInSession() || station.isIdleVisible() || station.holdsBlock()
                    // A held scene sinks back into the hands while the camera turns back.
                    || station.isHeld() && station.isShown()
                    // An entity's scene while it is open or the camera flies back from it.
                    || station.isEntity() && station.isShown()
                    // Still drawing the block until the chunk shows it again.
                    || station.isBlockHidden()
                    // A menu station waits for its menu as the station the camera flies to: nothing else brings it back.
                    || station.type().authority() == com.pockyl.diegesis.api.station.Authority.MENU
                    && FocusController.get().station() == station;
            if (!station.isFocused() && (!stillThere || !near || !wanted)) {
                station.clearRemote();
                iterator.remove();
                held.remove(station.pos());
            }
        }
        heldBodies.clear();
        for (ClientStation station : stations.values()) {
            if (station.isEntity() && station.isInSession() && station.type().holdsEntityStill()
                    && station.type().authority() == com.pockyl.diegesis.api.station.Authority.SERVER) {
                heldBodies.put(station.entityFrame().entity(), station.entityFrame().yaw() - 180.0F);
            }
        }
        holdForClientStation();
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().tick(stations.values());
        if (++ticks % IDLE_SCAN_TICKS == 0) {
            scanIdle(player);
        }
        for (ClientStation station : stations.values()) {
            station.tick();
        }
        syncHiddenBlocks();
    }

    /**
     * A client-only entity station (or one over a mount's menu) cannot stop its mob, the server moves it: a server with the
     * library holds it still for the player while they work there, as it does for a station of its own, and lets it go when
     * they leave.
     */
    private void holdForClientStation() {
        FocusController focus = FocusController.get();
        ClientStation station = focus.isActive() && !focus.isExiting() ? focus.station() : null;
        if (station == null && com.pockyl.diegesis.impl.client.hands.Hands.isActive()
                && com.pockyl.diegesis.impl.client.hands.HandsSession.isConfirmed()) {
            // Worked by tracked hands, the camera in the head.
            station = com.pockyl.diegesis.impl.client.hands.HandsSession.station();
        }
        boolean wanted = station != null && station.isEntity() && station.type().holdsEntityStill()
                && (station.type().authority() == com.pockyl.diegesis.api.station.Authority.CLIENT
                || station.type().authority() == com.pockyl.diegesis.api.station.Authority.MENU)
                && com.pockyl.diegesis.platform.ClientPlatform.INSTANCE.serverHasChannel() && serverHasFeature(Packets.FEATURE_ENTITY);
        int entity = wanted ? station.entityFrame().entity() : -1;
        if (entity != holding) {
            if (holding >= 0) {
                com.pockyl.diegesis.platform.ClientPlatform.INSTANCE.sendToServer(new Packets.HoldEntity(holding, holdingType, 0.0F, false));
            }
            if (entity >= 0) {
                com.pockyl.diegesis.platform.ClientPlatform.INSTANCE.sendToServer(new Packets.HoldEntity(entity, station.type().id(),
                        station.entityFrame().yaw() - 180.0F, true));
            }
            holding = entity;
            holdingType = wanted ? station.type().id() : null;
        }
        if (entity >= 0) {
            heldBodies.put(entity, station.entityFrame().yaw() - 180.0F);
        }
    }

    /**
     * Leaves the blocks of the stations whose scenes stand in for them out of the chunks, from the next frame on: asked after
     * the stations' frames and on every tick, so that a scene and its block swap in one frame.
     */
    public void syncHiddenBlocks() {
        java.util.Set<BlockPos> hidden = new java.util.HashSet<>();
        if (level != null) {
            for (ClientStation station : stations.values()) {
                if (station.type().hidesBlock() && (station.isInSession() || station.holdsBlock())) {
                    hidden.addAll(station.type().hiddenBlocks(level, station.pos()));
                }
            }
        }
        HiddenBlocks.sync(hidden);
    }

    /** Finds block entities around the player whose station scene stays visible while idle. */
    private void scanIdle(LocalPlayer player) {
        if (StationRegistry.isEmpty()) {
            return;
        }
        ChunkPos center = player.chunkPosition();
        for (int dx = -IDLE_SCAN_CHUNKS; dx <= IDLE_SCAN_CHUNKS; dx++) {
            for (int dz = -IDLE_SCAN_CHUNKS; dz <= IDLE_SCAN_CHUNKS; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(center.x + dx, center.z + dz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    BlockPos pos = blockEntity.getBlockPos();
                    if (stations.containsKey(pos)) {
                        continue;
                    }
                    StationRegistry.find(blockEntity.getBlockState()).ifPresent(type -> {
                        // A block of a multiblock whose station lives at another block shows nothing of its own: its main block's
                        // scene stands in for all of them.
                        if (!type.anchor().resolve(level, pos, blockEntity.getBlockState()).equals(pos)) {
                            return;
                        }
                        SceneDefinition scene = SceneLibrary.INSTANCE.scene(type.scene());
                        if (scene != null && scene.idleVisible() && !scene.nodes().isEmpty()) {
                            Direction facing = type.orientation().resolve(blockEntity.getBlockState(), Direction.NORTH);
                            getOrCreate(type, pos, facing);
                        }
                    });
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Messages from the server
    // ---------------------------------------------------------------------------------------------------------------

    public void handle(Packets.ServerPacket packet) {
        if (packet instanceof Packets.Stations known) {
            // It comes as the player joins, maybe before the level is there.
            serverTypes = Set.copyOf(known.types());
            return;
        }
        if (packet instanceof Packets.Features named) {
            serverFeatures = named.features();
            if (serverFeatures != 0) {
                // Only a server that names features knows the answer.
                com.pockyl.diegesis.platform.ClientPlatform.INSTANCE.sendToServer(
                        new Packets.Hello(com.pockyl.diegesis.impl.network.BodyState.FEATURE | Packets.FEATURE_DROP
                                | com.pockyl.diegesis.impl.network.BodyState.FEATURE_HANDS | Packets.FEATURE_MANY
                                | Packets.FEATURE_ENTITY));
            }
            return;
        }
        if (level == null) {
            level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
        }
        if (packet instanceof Packets.Opened opened) {
            StationRegistry.byId(opened.type()).ifPresentOrElse(type -> {
                if (type.isEntity() && (stations.get(opened.pos()) == null || !stations.get(opened.pos()).isEntity())) {
                    FocusController.get().abort(opened.pos());
                    return;
                }
                ClientStation station = getOrCreate(type, opened.pos(), opened.facing());
                station.state().readChanges(DiegesisNetwork.wrap(opened.state(), level.registryAccess()));
                station.setInSession(true);
                station.setSeat(opened.seat());
                FocusController.get().confirm(station);
                com.pockyl.diegesis.impl.client.hands.HandsSession.confirm(station);
                if (station.isHeld() && FocusController.get().station() == station && FocusController.get().isExiting()) {
                    // Closed again before the server's answer came: the camera is on its way back, and the tick drops the scene after it.
                    station.setInSession(false);
                } else if (station.isHeld() && FocusController.get().station() != station
                        && com.pockyl.diegesis.impl.client.hands.HandsSession.station() != station) {
                    // Closed again before the server's answer came, which hears of it now: nothing says so once more.
                    station.setInSession(false);
                    remove(opened.pos());
                }
            }, () -> {
                DiegesisMod.LOGGER.warn("Server opened unknown station {}; is the same mod installed on both sides?", opened.type());
                FocusController.get().abort(opened.pos());
            });
        } else if (packet instanceof Packets.HeldPlace place) {
            StationRegistry.byId(place.type()).ifPresent(type -> getOrCreateHeld(type, place.pos(), place.frame()).setInSession(true));
        } else if (packet instanceof Packets.EntityPlace place) {
            StationRegistry.byId(place.type()).ifPresent(type -> getOrCreateEntity(type, place.pos(), place.frame()).setInSession(true));
        } else if (packet instanceof Packets.EntityCueRelay cue) {
            com.pockyl.diegesis.impl.client.entity.EntityCues.receive(cue.entity(), cue.cue());
        } else if (packet instanceof Packets.OfferEntity offer) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                DiegesisClientRuntime.openEntity(player, level.getEntity(offer.entity()), offer.type());
            }
        } else if (packet instanceof Packets.OfferHeld offer) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                DiegesisClientRuntime.openHeld(player, offer.hand(), true);
            }
        } else if (packet instanceof Packets.Denied denied) {
            FocusController.get().abort(denied.pos());
            com.pockyl.diegesis.impl.client.hands.HandsSession.closedByServer(denied.pos());
        } else if (packet instanceof Packets.Closed closed) {
            FocusController.get().serverClosed(closed.pos());
            com.pockyl.diegesis.impl.client.hands.HandsSession.closedByServer(closed.pos());
            ClientStation station = stations.get(closed.pos());
            if (station != null) {
                // Also while the camera still flies back: the tick drops the station once it has landed.
                station.setInSession(false);
            }
            if (station != null && !station.isFocused()) {
                station.clearRemote();
                if (!station.isIdleVisible()) {
                    remove(closed.pos());
                }
            }
        } else if (packet instanceof Packets.StateSync sync) {
            StationRegistry.byId(sync.type()).ifPresent(type -> {
                if (type.isEntity() && (stations.get(sync.pos()) == null || !stations.get(sync.pos()).isEntity())) {
                    // An entity's station comes with its place first; without it (the entity out of sight) there is nothing to show.
                    return;
                }
                ClientStation station = getOrCreate(type, sync.pos(), sync.facing());
                FocusController focus = FocusController.get();
                if (!station.isHeld() || focus.station() != station || !focus.isExiting()) {
                    // Not at a held station just closed: this was sent before the server heard of it, and no Closed follows.
                    station.setInSession(true);
                }
                station.state().readChanges(DiegesisNetwork.wrap(sync.data(), level.registryAccess()));
            });
        } else if (packet instanceof Packets.PresenceRelay relay) {
            ClientStation station = stations.get(relay.pos());
            if (station != null) {
                station.setRemote(relay.player(), relay.presence());
            }
        } else if (packet instanceof Packets.BodyRelay relay) {
            com.pockyl.diegesis.impl.client.body.BodyAnimator.get().remote(relay.pos(), relay.player(), relay.facing(), relay.turn(),
                    relay.body());
        } else if (packet instanceof Packets.Effect effect) {
            ClientStation station = stations.get(effect.pos());
            if (station != null) {
                station.playEffect(effect.effect(), effect.node().isEmpty() ? null : effect.node(), effect.data());
            }
        }
    }

    /** Sends a scene event to the station's behaviour. */
    public static void fire(ClientStation station, SceneEvent event) {
        station.onEvent(event);
    }
}
