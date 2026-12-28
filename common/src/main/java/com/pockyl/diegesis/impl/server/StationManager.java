package com.pockyl.diegesis.impl.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationTags;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.action.ActionHandler;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.network.BodyState;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.network.Presence;
import com.pockyl.diegesis.platform.Platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The server's stations in use: opens and closes them for players, applies their actions, relays what they hold and
 * ticks them. One instance per running server.
 */
public final class StationManager {
    /** Actions a player may send per second before the rest are dropped (a burst of 40 is fine). */
    private static final int ACTION_BUDGET_PER_SECOND = 40;
    /** Shared effects a player's client may pass on to the others in a second. */
    private static final int EFFECT_BUDGET_PER_SECOND = 10;
    private static final int PRESENCE_BUDGET_PER_SECOND = 25;
    /** What a player's model does is told on change only, a few times a second: more than this is a client gone wrong. */
    private static final int BODY_BUDGET_PER_SECOND = 20;
    /** How far (blocks) from a block a player's model may be said to work at it. */
    private static final double OWN_BODY_RANGE = 8.0;
    /** Who sees the block of such a model is looked up this often (ticks), for those who come to see it later. */
    private static final int OWN_BODY_WATCH_TICKS = 10;

    private static StationManager instance;

    private final MinecraftServer server;
    private final Map<Key, ActiveStation> stations = new HashMap<>();
    /**
     * The stations each player works at, the one opened last at the end. A player works at one, but a client with tracked
     * hands joins the stations within reach of them at once ({@link Packets#FEATURE_MANY}).
     */
    private final Map<UUID, List<ActiveStation>> byPlayer = new HashMap<>();
    private final Map<UUID, RateLimit> actionLimits = new HashMap<>();
    private final Map<UUID, RateLimit> effectLimits = new HashMap<>();
    private final Map<UUID, RateLimit> presenceLimits = new HashMap<>();
    private final Map<UUID, RateLimit> bodyLimits = new HashMap<>();
    /** The model of each player who works at a station the server runs nothing of. */
    private final Map<UUID, OwnBody> ownBodies = new HashMap<>();
    /** The later parts of the protocol each player's client said it has ({@code Packets.Hello}); none for one that never said. */
    private final Map<UUID, Integer> features = new HashMap<>();
    private final Map<UUID, PourBudget> pourBudgets = new HashMap<>();
    /** Held stations server code asked a client to open ({@code Diegesis.openHeld}), by player: the hand and the tick asked. */
    private final Map<UUID, Offer> offers = new HashMap<>();
    /** Entity stations server code asked a client to open ({@code Diegesis.openEntity}), by player. */
    private final Map<UUID, EntityOffer> entityOffers = new HashMap<>();
    /** The entity stations in use, by their entity: one entity has one station at a time. */
    private final Map<UUID, ActiveStation> byEntity = new HashMap<>();
    /** Mobs held still for players at client-only entity stations, by player. */
    private final Map<UUID, ClientHold> clientHolds = new HashMap<>();
    /** Ticks a client has to answer an offer. */
    private static final int OFFER_TICKS = 100;

    private StationManager(MinecraftServer server) {
        this.server = server;
    }

    public static synchronized StationManager get(MinecraftServer server) {
        if (instance == null || instance.server != server) {
            instance = new StationManager(server);
        }
        return instance;
    }

    /** Forgets everything of a stopping server (its players are gone already). */
    public static synchronized void onServerStopped(MinecraftServer server) {
        if (instance != null && instance.server == server) {
            instance = null;
        }
    }

    public Optional<StationContext> active(ServerLevel level, BlockPos pos) {
        return Optional.ofNullable(stations.get(new Key(level.dimension(), pos)));
    }

    /** The entity station in use at {@code entity}, if any. */
    public Optional<StationContext> active(net.minecraft.world.entity.Entity entity) {
        ActiveStation station = byEntity.get(entity.getUUID());
        return station != null && station.level() == entity.level() ? Optional.of(station) : Optional.empty();
    }

    public void handle(ServerPlayer player, Packets.ClientPacket packet) {
        if (packet instanceof Packets.Open open) {
            if (!Platform.INSTANCE.hasChannel(player) || !openAt(player, open.pos(), false, open.side())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.OpenHeld open) {
            if (!openHeld(player, open.frame().hand(), open.pos(), open.frame())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.OpenOnHand open) {
            if (!Platform.INSTANCE.hasChannel(player)
                    || !openHeldWithoutChannelCheck(player, open.frame().hand(), open.pos(), open.frame(), open.rides(), open.gesture())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.OpenEntity open) {
            if (!openEntity(player, open.type(), open.entity(), open.pos())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.Close) {
            close(player, false);
        } else if (packet instanceof Packets.Join join) {
            if (!Platform.INSTANCE.hasChannel(player) || !openAt(player, join.pos(), true)) {
                Platform.INSTANCE.send(player, new Packets.Denied(join.pos()));
            }
        } else if (packet instanceof Packets.Leave leave) {
            leave(player, leave.pos(), false);
        } else if (packet instanceof Packets.Action action) {
            handleAction(player, action);
        } else if (packet instanceof Packets.PresenceUpdate update) {
            handlePresence(player, update);
        } else if (packet instanceof Packets.Hello hello) {
            features.put(player.getUUID(), hello.features());
        } else if (packet instanceof Packets.BodyUpdate update) {
            handleBody(player, update);
        } else if (packet instanceof Packets.DropAt drop) {
            dropAt(player, drop);
        } else if (packet instanceof Packets.HoldEntity hold) {
            holdForClient(player, hold);
        } else if (packet instanceof Packets.EntityCue cue) {
            relayCue(player, cue);
        }
    }

    /** Whether the player's client reads that part of the protocol ({@code BodyState.FEATURE}). */
    public boolean hasFeature(ServerPlayer player, int feature) {
        return (features.getOrDefault(player.getUUID(), 0) & feature) != 0;
    }

    /** The model's state as {@code viewer} may get it: without tracked hands for a client that does not read them. */
    public Packets.BodyRelay forViewer(ServerPlayer viewer, Packets.BodyRelay packet) {
        if (!packet.body().hands().any() || hasFeature(viewer, BodyState.FEATURE_HANDS)) {
            return packet;
        }
        return new Packets.BodyRelay(packet.pos(), packet.player(), packet.facing(), packet.turn(),
                packet.body().withHands(BodyState.Hands.NONE));
    }

    /** Opens the station at {@code pos} for the player; false when it cannot be opened. */
    public boolean open(ServerPlayer player, BlockPos pos) {
        return Platform.INSTANCE.hasChannel(player) && openWithoutChannelCheck(player, pos);
    }

    /** {@link #open} for players without the library's channel: game tests (mock players) and load tests only. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openWithoutChannelCheck(ServerPlayer player, BlockPos pos) {
        return openAt(player, pos, false);
    }

    /**
     * Opens the station at {@code pos} for the player. {@code keep}: the stations they already work at stay open (a client with
     * tracked hands at stations side by side); else they leave them first.
     */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openAt(ServerPlayer player, BlockPos pos, boolean keep) {
        return openAt(player, pos, keep, null);
    }

    /** As above; {@code side}: the side of the block the player works from, null for where they stand. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openAt(ServerPlayer player, BlockPos pos, boolean keep, @org.jetbrains.annotations.Nullable Direction side) {
        try {
            return openAtUnguarded(player, pos, keep, side);
        } catch (RuntimeException e) {
            // A station's code or another mod's listener failed while it opened: the client still gets its answer (a refusal),
            // else its camera waited at a station that never came, and the player is not left half at it.
            DiegesisMod.LOGGER.error("Opening the station at {} for {} failed", pos, player.getGameProfile().getName(), e);
            try {
                leave(player, pos, false);
            } catch (RuntimeException ignored) {
                // Its closing failed as well: what is left of it ends with the player's next use or logout.
            }
            return false;
        }
    }

    private boolean openAtUnguarded(ServerPlayer player, BlockPos pos, boolean keep, @org.jetbrains.annotations.Nullable Direction side) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos) || player.isSpectator()) {
            return false;
        }
        BlockState blockState = level.getBlockState(pos);
        StationType type = StationRegistry.find(blockState).orElse(null);
        if (type == null || type.authority() != Authority.SERVER || StationTags.keepsStationsClosed(player)
                || StationTags.lightsBlock(player, blockState) || !type.openCondition().test(player, pos, blockState)
                || !type.anchor().resolve(level, pos, blockState).equals(pos)) {
            return false;
        }
        double reach = type.reach();
        if (SubLevels.distanceSqr(level, pos, player.getEyePosition()) > reach * reach) {
            return false;
        }
        Key key = new Key(level.dimension(), pos.immutable());
        ActiveStation station = stations.get(key);
        if (station != null && mine(player.getUUID()).contains(station)) {
            return true;
        }
        // Opening stands in for the right-click the client cancelled: spawn protection, the world border and claim mods
        // (through the loader's block-use event) decide as they would for that click.
        if (!level.mayInteract(player, pos) || !Platform.INSTANCE.mayUseBlock(player, pos)) {
            return false;
        }
        vacate(key);
        station = stations.get(key);
        if (station != null && (station.type() != type || !type.shared() && !station.isEmpty())) {
            return false;
        }
        if (keep) {
            // A held station is in the player's hand: it does not stay open beside a block's.
            for (ActiveStation other : List.copyOf(mine(player.getUUID()))) {
                if (other.heldFrame() != null || other.entityFrame() != null) {
                    leave(player, other.pos(), true);
                }
            }
        } else {
            close(player, true);
        }
        if (station == null) {
            // On a moving structure, where the player stands as seen from the structure's own blocks.
            Vec3 from = SubLevels.toLevel(level, pos, player.position(), false);
            Direction towardsPlayer = Direction.getNearest(from.x - pos.getX() - 0.5, 0.0, from.z - pos.getZ() - 0.5);
            if (!towardsPlayer.getAxis().isHorizontal()) {
                towardsPlayer = player.getDirection().getOpposite();
            }
            station = new ActiveStation(type, level, key.pos(), type.orientation().resolve(blockState, side != null ? side : towardsPlayer));
            stations.put(key, station);
        }
        byPlayer.computeIfAbsent(player.getUUID(), uuid -> new ArrayList<>()).add(station);
        station.addUser(player);
        return true;
    }

    /** The stations the player works at, the one opened last at the end; empty for none. */
    private List<ActiveStation> mine(UUID player) {
        return byPlayer.getOrDefault(player, List.of());
    }

    /** The station at {@code pos} the player works at, or null. */
    private ActiveStation mineAt(UUID player, BlockPos pos) {
        for (ActiveStation station : mine(player)) {
            if (station.pos().equals(pos)) {
                return station;
            }
        }
        return null;
    }

    /** The station the player opened last of those they work at, or null. */
    private ActiveStation latest(UUID player) {
        List<ActiveStation> list = mine(player);
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    /**
     * Opens the held station of the stack in the player's {@code hand}, its scene where {@code frame} puts it, keyed at {@code pos}
     * (the client chose both: only it knows the scene); false when it cannot be opened.
     */
    public boolean openHeld(ServerPlayer player, net.minecraft.world.InteractionHand hand, BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame) {
        return Platform.INSTANCE.hasChannel(player) && openHeldWithoutChannelCheck(player, hand, pos, frame);
    }

    /** {@link #openHeld} for players without the library's channel: game tests (mock players) only. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openHeldWithoutChannelCheck(ServerPlayer player, net.minecraft.world.InteractionHand hand, BlockPos pos,
            com.pockyl.diegesis.impl.HeldFrame frame) {
        return openHeldWithoutChannelCheck(player, hand, pos, frame, ActiveStation.Carry.BEFORE_EYES, false);
    }

    /**
     * As above, by tracked hands. {@code onHand}: the scene rides on the player's hand, so walking does not end it and nobody else is
     * shown it; otherwise it hangs in the air where it opened. {@code gesture}: a gesture of a mod's own opens it, no use of the item, so a condition that asks for a sneaking
     * use (or for one that does not sneak) holds as well.
     */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openHeldWithoutChannelCheck(ServerPlayer player, net.minecraft.world.InteractionHand hand, BlockPos pos,
            com.pockyl.diegesis.impl.HeldFrame frame, boolean onHand, boolean gesture) {
        return openHeldWithoutChannelCheck(player, hand, pos, frame, onHand ? ActiveStation.Carry.ON_HAND : ActiveStation.Carry.HUNG, gesture);
    }

    private boolean openHeldWithoutChannelCheck(ServerPlayer player, net.minecraft.world.InteractionHand hand, BlockPos pos,
            com.pockyl.diegesis.impl.HeldFrame frame, ActiveStation.Carry carry, boolean gesture) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos) || player.isSpectator() || frame == null || !frame.isFinite() || frame.hand() != hand) {
            return false;
        }
        net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
        StationType type = StationRegistry.findHeld(stack).orElse(null);
        if (type == null || type.authority() != Authority.SERVER) {
            return false;
        }
        Offer offer = offers.remove(player.getUUID());
        boolean offered = offer != null && offer.hand() == hand && server.getTickCount() - offer.tick() <= OFFER_TICKS;
        if (!offered && !type.heldOpenCondition().test(player, hand, stack) && !(gesture && opensOtherwise(type, player, hand, stack))) {
            return false;
        }
        com.pockyl.diegesis.impl.HeldFrame placed = new com.pockyl.diegesis.impl.HeldFrame(player.getId(), hand, frame.x(), frame.y(),
                frame.z(), frame.yaw());
        // The scene must be in front of the holder's face: its cell no farther than an arm's length or so from the eyes.
        double far = com.pockyl.diegesis.impl.HeldFrame.MAX_DISTANCE
                + (carry != ActiveStation.Carry.HUNG && player.isPassenger() ? com.pockyl.diegesis.impl.HeldFrame.VEHICLE_LAG : 0.0);
        if (placed.toWorld(pos, new org.joml.Vector3f(8.0F, 8.0F, 8.0F)).distanceToSqr(player.getEyePosition()) > far * far) {
            return false;
        }
        Key key = new Key(level.dimension(), pos.immutable());
        ActiveStation mine = latest(player.getUUID());
        if (mine != null && mine.heldFrame() != null && mine.heldStack() == stack) {
            return mine.pos().equals(pos);
        }
        vacate(key);
        // Its key must be free: no station in use there, and no station block a client would show an idle scene for.
        if (stations.containsKey(key) || StationRegistry.find(level.getBlockState(pos)).isPresent()) {
            return false;
        }
        close(player, true);
        ActiveStation station = new ActiveStation(type, level, key.pos(), placed, player, carry);
        stations.put(key, station);
        byPlayer.computeIfAbsent(player.getUUID(), uuid -> new ArrayList<>()).add(station);
        station.addUser(player);
        return true;
    }

    /** Whether the station's open condition holds for the player if they sneaked now, or did not when they do. */
    private static boolean opensOtherwise(StationType type, ServerPlayer player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.item.ItemStack stack) {
        boolean sneaks = player.isShiftKeyDown();
        player.setShiftKeyDown(!sneaks);
        try {
            return type.heldOpenCondition().test(player, hand, stack);
        } finally {
            player.setShiftKeyDown(sneaks);
        }
    }

    /**
     * A scene that goes with its holder keeps the cell it was opened in while they move about with it. Once they are off from there,
     * whoever else opens something in that cell gets it, and the scene is closed as by its holder.
     */
    private void vacate(Key key) {
        ActiveStation there = stations.get(key);
        if (there != null && there.isCarriedOff()) {
            leave(there.holder(), key.pos(), true);
        }
    }

    /**
     * Asks the player's client to open the held station of the stack in {@code hand} ({@code Diegesis.openHeld}): it places the
     * scene and asks back, skipping the station's open condition. False when the stack is no held station or the client lacks the
     * library.
     */
    public boolean offerHeld(ServerPlayer player, net.minecraft.world.InteractionHand hand) {
        StationType type = StationRegistry.findHeld(player.getItemInHand(hand)).orElse(null);
        if (type == null || type.authority() != Authority.SERVER || !Platform.INSTANCE.hasChannel(player) || player.isSpectator()) {
            return false;
        }
        offers.put(player.getUUID(), new Offer(hand, server.getTickCount()));
        Platform.INSTANCE.send(player, new Packets.OfferHeld(hand));
        return true;
    }

    /**
     * Opens the entity station {@code typeId} at the entity with network id {@code entityId} for the player, keyed at {@code pos} (the
     * client chose it: the cell the entity stands in, or the nearest free one); false when it cannot be opened. A second player
     * joins the station already open at the entity when it is shared.
     */
    public boolean openEntity(ServerPlayer player, ResourceLocation typeId, int entityId, BlockPos pos) {
        return Platform.INSTANCE.hasChannel(player) && openEntityWithoutChannelCheck(player, typeId, entityId, pos);
    }

    /** {@link #openEntity} for players without the library's channel: game tests (mock players) only. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openEntityWithoutChannelCheck(ServerPlayer player, ResourceLocation typeId, int entityId, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        net.minecraft.world.entity.Entity entity = level.getEntity(entityId);
        StationType type = StationRegistry.byId(typeId).orElse(null);
        if (entity == null || type == null || !type.isEntity() || type.authority() != Authority.SERVER || player.isSpectator()
                || !level.isLoaded(pos) || !type.matchesEntity(entity)) {
            return false;
        }
        EntityOffer offer = entityOffers.remove(player.getUUID());
        boolean offered = offer != null && offer.entity() == entityId && offer.type().equals(typeId)
                && server.getTickCount() - offer.tick() <= OFFER_TICKS;
        if (!offered && (StationTags.keepsStationsClosed(player) || !type.entityOpenCondition().test(player, entity))) {
            return false;
        }
        double reach = type.reach();
        if (player.getEyePosition().distanceToSqr(entity.getBoundingBox().getCenter()) > reach * reach) {
            return false;
        }
        // The key is the entity's cell or one next to it, never a far one that would show the scene elsewhere for the others.
        if (Vec3.atBottomCenterOf(pos).distanceToSqr(entity.position()) > ENTITY_KEY_REACH * ENTITY_KEY_REACH) {
            return false;
        }
        ActiveStation station = byEntity.get(entity.getUUID());
        if (station != null && station.level() == level) {
            if (mine(player.getUUID()).contains(station)) {
                return station.pos().equals(pos);
            }
            if (station.type() != type || !type.shared() && !station.isEmpty() || !station.pos().equals(pos)) {
                return false;
            }
        }
        // Opening stands in for the right-click the client cancelled: spawn protection and claim mods decide as for that click.
        if (!level.mayInteract(player, entity.blockPosition()) || !Platform.INSTANCE.mayUseEntity(player, entity)) {
            return false;
        }
        Key key = new Key(level.dimension(), pos.immutable());
        vacate(key);
        if (station == null && (stations.containsKey(key) || StationRegistry.find(level.getBlockState(pos)).isPresent())) {
            return false;
        }
        close(player, true);
        if (station == null) {
            station = new ActiveStation(type, level, key.pos(), com.pockyl.diegesis.impl.EntityFrame.of(entity, key.pos()), entity);
            stations.put(key, station);
            byEntity.put(entity.getUUID(), station);
        }
        byPlayer.computeIfAbsent(player.getUUID(), uuid -> new ArrayList<>()).add(station);
        station.addUser(player);
        return true;
    }

    /** A mob held still for a player at a client-only entity station: where it stood when it was asked. */
    private record ClientHold(UUID entity, ResourceLocation type, Vec3 at) {
    }

    /**
     * A client-only entity station asks the server to hold its mob still while the player works there, or to let it go. Held
     * only when the station would open at it (the player near, the station's entity, claims as for its use) and no station of
     * the server's own or another player holds it.
     */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean holdForClient(ServerPlayer player, Packets.HoldEntity hold) {
        releaseClientHold(player);
        if (!hold.hold() || player.isSpectator()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        net.minecraft.world.entity.Entity entity = level.getEntity(hold.entity());
        StationType type = StationRegistry.byId(hold.type()).orElse(null);
        if (!(entity instanceof net.minecraft.world.entity.Mob mob) || type == null || !type.isEntity()
                || type.authority() != Authority.CLIENT && type.authority() != Authority.MENU || !type.holdsEntityStill() || !type.matchesEntity(entity)
                || !Float.isFinite(hold.bodyYaw()) || byEntity.containsKey(entity.getUUID()) || !nearEntity(player, entity, type)) {
            return false;
        }
        com.pockyl.diegesis.impl.EntityData data = com.pockyl.diegesis.impl.EntityData.of(mob);
        net.minecraft.world.entity.Entity worker = data.diegesis$worker();
        if (worker != null && worker != player && worker.isAlive() && !worker.isRemoved()) {
            return false;
        }
        if (!level.mayInteract(player, entity.blockPosition()) || !Platform.INSTANCE.mayUseEntity(player, entity)) {
            return false;
        }
        data.diegesis$setHoldYaw(hold.bodyYaw());
        data.diegesis$setWorker(player);
        clientHolds.put(player.getUUID(), new ClientHold(entity.getUUID(), type.id(), entity.position()));
        return true;
    }

    private static boolean nearEntity(ServerPlayer player, net.minecraft.world.entity.Entity entity, StationType type) {
        double reach = type.reach() + 1.5;
        return player.getEyePosition().distanceToSqr(entity.getBoundingBox().getCenter()) <= reach * reach;
    }

    /** Lets go the mob held for the player, if they hold one and it is still theirs. */
    private void releaseClientHold(ServerPlayer player) {
        ClientHold hold = clientHolds.remove(player.getUUID());
        if (hold == null) {
            return;
        }
        net.minecraft.world.entity.Entity entity = player.serverLevel().getEntity(hold.entity());
        if (entity != null) {
            com.pockyl.diegesis.impl.EntityData data = com.pockyl.diegesis.impl.EntityData.of(entity);
            if (data.diegesis$worker() == player) {
                data.diegesis$setWorker(null);
            }
        }
    }

    /** A held mob goes free when its player can no longer be working at it: gone, out of reach, or the mob carried off. */
    private void tickClientHolds() {
        if (clientHolds.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, ClientHold> entry : List.copyOf(clientHolds.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                clientHolds.remove(entry.getKey());
                continue;
            }
            ClientHold hold = entry.getValue();
            net.minecraft.world.entity.Entity entity = player.serverLevel().getEntity(hold.entity());
            StationType type = StationRegistry.byId(hold.type()).orElse(null);
            boolean keep = entity != null && entity.isAlive() && type != null && player.isAlive() && type.matchesEntity(entity)
                    && nearEntity(player, entity, type) && entity.position().distanceToSqr(hold.at()) <= 1.5 * 1.5
                    && com.pockyl.diegesis.impl.EntityData.of(entity).diegesis$worker() == player;
            if (!keep) {
                releaseClientHold(player);
            }
        }
    }

    /** Whether the server holds {@code entity} still for {@code player}'s client-only station. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean holdsForClient(ServerPlayer player, net.minecraft.world.entity.Entity entity) {
        ClientHold hold = clientHolds.get(player.getUUID());
        return hold != null && hold.entity().equals(entity.getUUID());
    }

    /** Passes what a player's station showed at an entity on to the players around it who can play it. */
    private void relayCue(ServerPlayer player, Packets.EntityCue cue) {
        if (!effectLimits.computeIfAbsent(player.getUUID(), uuid -> new RateLimit(EFFECT_BUDGET_PER_SECOND)).take()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        net.minecraft.world.entity.Entity entity = level.getEntity(cue.entity());
        if (entity == null || player.distanceToSqr(entity) > CUE_FROM * CUE_FROM || Packets.EntityCue.sizeOf(cue.cue()) > Packets.EntityCue.MAX_BYTES) {
            return;
        }
        Packets.EntityCueRelay relay = new Packets.EntityCueRelay(cue.entity(), cue.cue());
        for (ServerPlayer other : level.players()) {
            if (other != player && other.distanceToSqr(entity) < CUE_TO * CUE_TO && Platform.INSTANCE.hasChannel(other)
                    && hasFeature(other, Packets.FEATURE_ENTITY)) {
                Platform.INSTANCE.send(other, relay);
            }
        }
    }

    /** Blocks from a player to the entity they show something at, at most, and from it to those who see it. */
    private static final double CUE_FROM = 16.0;
    private static final double CUE_TO = 64.0;

    /** Blocks from the entity's feet to the bottom middle of the cell its station is keyed at, at most. */
    private static final double ENTITY_KEY_REACH = 2.5;

    /**
     * Asks the player's client to open the entity station {@code typeId} (null: the first that takes it) at {@code entity}
     * ({@code Diegesis.openEntity}): it flies there and asks back, skipping the station's open condition. False when no such
     * station takes the entity, the entity has another station open, or the client lacks the library or entity stations.
     */
    public boolean offerEntity(ServerPlayer player, net.minecraft.world.entity.Entity entity, ResourceLocation typeId) {
        if (!Platform.INSTANCE.hasChannel(player) || !hasFeature(player, Packets.FEATURE_ENTITY) || player.isSpectator()
                || entity.level() != player.level()) {
            return false;
        }
        StationType type = null;
        for (StationType candidate : StationRegistry.entityStations()) {
            if ((typeId == null || candidate.id().equals(typeId)) && candidate.authority() == Authority.SERVER
                    && candidate.matchesEntity(entity)) {
                type = candidate;
                break;
            }
        }
        if (type == null) {
            return false;
        }
        ActiveStation busy = byEntity.get(entity.getUUID());
        if (busy != null && busy.type() != type) {
            return false;
        }
        double reach = type.reach();
        if (player.getEyePosition().distanceToSqr(entity.getBoundingBox().getCenter()) > reach * reach) {
            return false;
        }
        entityOffers.put(player.getUUID(), new EntityOffer(entity.getId(), type.id(), server.getTickCount()));
        Platform.INSTANCE.send(player, new Packets.OfferEntity(entity.getId(), type.id()));
        return true;
    }

    /** The inventory slot a player must not touch now: the held stack of the held station they use, or -1. */
    public int lockedSlot(net.minecraft.world.entity.player.Player player) {
        for (ActiveStation station : mine(player.getUUID())) {
            int slot = station.lockedSlot(player);
            if (slot >= 0) {
                return slot;
            }
        }
        return -1;
    }

    /** Ends the player's use of their stations, if any. {@code notify} tells their client (it did not ask itself). */
    public void close(ServerPlayer player, boolean notify) {
        List<ActiveStation> list = byPlayer.remove(player.getUUID());
        if (list == null) {
            return;
        }
        for (ActiveStation station : list) {
            removeFrom(station, player, notify);
        }
    }

    /** Ends the player's use of the station at {@code pos} only; the others they work at stay open. */
    public void leave(ServerPlayer player, BlockPos pos, boolean notify) {
        List<ActiveStation> list = byPlayer.get(player.getUUID());
        ActiveStation station = mineAt(player.getUUID(), pos);
        if (station == null) {
            return;
        }
        list.remove(station);
        if (list.isEmpty()) {
            byPlayer.remove(player.getUUID());
        }
        removeFrom(station, player, notify);
    }

    private void removeFrom(ActiveStation station, ServerPlayer player, boolean notify) {
        if (station.removeUser(player, notify)) {
            station.end();
            stations.values().remove(station);
            byEntity.values().remove(station);
        }
    }

    public void sendStationTypes(ServerPlayer player) {
        if (Platform.INSTANCE.hasChannel(player)) {
            Platform.INSTANCE.send(player, new Packets.Stations(StationRegistry.all().stream().map(StationType::id).toList()));
            Platform.INSTANCE.send(player, new Packets.Features(com.pockyl.diegesis.impl.network.BodyState.FEATURE | Packets.FEATURE_DROP
                    | com.pockyl.diegesis.impl.network.BodyState.FEATURE_HANDS | Packets.FEATURE_MANY | Packets.FEATURE_ENTITY
                    | Packets.FEATURE_ON_HAND));
        }
    }

    /** How far from the player (blocks) a thing they threw by hand may come to lie. */
    private static final double DROP_WITHIN = 10.0;

    /** Items thrown by a tracked hand came to lie: they leave the player's stack and lie there as a dropped item. */
    private void dropAt(ServerPlayer player, Packets.DropAt drop) {
        Vec3 at = new Vec3(drop.x(), drop.y(), drop.z());
        if (player.isSpectator() || !player.isAlive() || drop.slot() < 0 || drop.slot() >= Inventory.INVENTORY_SIZE || drop.count() <= 0
                || !(at.distanceToSqr(player.position()) <= DROP_WITHIN * DROP_WITHIN) || !player.level().isLoaded(BlockPos.containing(at))) {
            return;
        }
        ItemStack taken = player.getInventory().removeItem(drop.slot(), drop.count());
        if (taken.isEmpty()) {
            return;
        }
        ItemEntity entity = new ItemEntity(player.level(), at.x, at.y, at.z, taken, 0.0, 0.0, 0.0);
        // As what a player drops themselves: theirs, and not back in their inventory at once.
        entity.setPickUpDelay(40);
        entity.setThrower(player);
        player.level().addFreshEntity(entity);
        player.containerMenu.broadcastChanges();
    }

    public void onLogout(ServerPlayer player) {
        close(player, false);
        actionLimits.remove(player.getUUID());
        effectLimits.remove(player.getUUID());
        presenceLimits.remove(player.getUUID());
        bodyLimits.remove(player.getUUID());
        OwnBody working = ownBodies.remove(player.getUUID());
        if (working != null) {
            working.end();
        }
        features.remove(player.getUUID());
        pourBudgets.remove(player.getUUID());
        offers.remove(player.getUUID());
        entityOffers.remove(player.getUUID());
        releaseClientHold(player);
    }

    public void tick() {
        // The budgets are a second's whatever is open: refilled only while a station of the server's own was in use, a player
        // at a block's own menu ran out of them for good, and their model's leave was dropped with the rest.
        long second = server.getTickCount() / 20L;
        actionLimits.values().forEach(limit -> limit.reset(second));
        effectLimits.values().forEach(limit -> limit.reset(second));
        presenceLimits.values().forEach(limit -> limit.reset(second));
        bodyLimits.values().forEach(limit -> limit.reset(second));
        tickOwnBodies();
        tickClientHolds();
        for (ActiveStation station : stations.isEmpty() ? List.<ActiveStation>of() : List.copyOf(stations.values())) {
            for (ServerPlayer player : station.invalidUsers()) {
                leave(player, station.pos(), true);
            }
            if (stations.containsValue(station)) {
                try {
                    station.tick();
                } catch (RuntimeException e) {
                    // A broken station logic must not take the server down: end the station and say why.
                    DiegesisMod.LOGGER.error("Station {} failed and was closed", station, e);
                    for (ServerPlayer player : new ArrayList<>(station.users())) {
                        leave(player, station.pos(), true);
                    }
                }
            }
        }
    }

    /**
     * The models at stations the server runs nothing of: one whose player can no longer be working there (dead, gone from the
     * level, carried off, the block gone, at a station of the server's own now) goes back without waiting for a word of
     * their client, and one still at work is shown to those who have come to see its block since it last changed.
     */
    private void tickOwnBodies() {
        if (ownBodies.isEmpty()) {
            return;
        }
        boolean look = server.getTickCount() % OWN_BODY_WATCH_TICKS == 0;
        java.util.Iterator<Map.Entry<UUID, OwnBody>> iterator = ownBodies.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, OwnBody> entry = iterator.next();
            OwnBody body = entry.getValue();
            if (!body.holds() || !mine(entry.getKey()).isEmpty()) {
                iterator.remove();
                body.end();
            } else if (look) {
                body.show(body.seeing());
            }
        }
    }

    /** What the model of a player at a station does, as their client last said, for tests and diagnostics. */
    public Optional<com.pockyl.diegesis.impl.network.BodyState> bodyOf(ServerPlayer player) {
        ActiveStation station = latest(player.getUUID());
        return station == null ? Optional.empty() : Optional.ofNullable(station.bodies().get(player.getUUID()));
    }

    /** Number of stations in use, for tests and diagnostics. */
    public int activeCount() {
        return stations.size();
    }

    private void handleAction(ServerPlayer player, Packets.Action packet) {
        ActiveStation station = mineAt(player.getUUID(), packet.pos());
        if (station == null) {
            return;
        }
        // The block may have gone in this tick, before the station's own check: an action would act on a block entity that is gone.
        if (!station.canStay(player)) {
            return;
        }
        if (!actionLimits.computeIfAbsent(player.getUUID(), uuid -> new RateLimit(ACTION_BUDGET_PER_SECOND)).take()) {
            return;
        }
        StationAction action = packet.action();
        if (action instanceof StationAction.Effect effect) {
            // Only the look, passed on to the others; dropped without a word over the budget or when too big.
            if (effectLimits.computeIfAbsent(player.getUUID(), uuid -> new RateLimit(EFFECT_BUDGET_PER_SECOND)).take() && effect.isSmall()) {
                station.relayEffect(player, effect.effect(), effect.node(), effect.data());
            }
            return;
        }
        if (action instanceof StationAction.Pour pour) {
            // Pouring is paced: at most the tanks' pour rate, with up to a second's worth saved up.
            int allowed = pourBudget(player, station, pour);
            if (allowed <= 0) {
                return;
            }
            action = new StationAction.Pour(pour.from(), pour.to(), Math.min(pour.amount(), allowed));
        }
        boolean accepted;
        try {
            accepted = ActionHandler.apply(station, station.logic(), player, action);
            if (accepted && action instanceof StationAction.Pour pour) {
                spendPour(player, pour.amount());
            }
        } catch (RuntimeException e) {
            DiegesisMod.LOGGER.error("Action {} at station {} failed", action, station, e);
            accepted = false;
        }
        if (!accepted) {
            // The client predicted it; send it the truth (station and inventory) so it snaps back.
            station.state().markAllDirty();
            station.flush();
            player.inventoryMenu.sendAllDataToRemote();
        } else {
            station.flush();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private void handlePresence(ServerPlayer player, Packets.PresenceUpdate update) {
        ActiveStation station = mineAt(player.getUUID(), update.pos());
        Presence presence = update.presence();
        if (station == null || !presence.isPlausible()) {
            return;
        }
        if (!presenceLimits.computeIfAbsent(player.getUUID(), uuid -> new RateLimit(PRESENCE_BUDGET_PER_SECOND)).take()) {
            return;
        }
        Presence relayed = presence;
        int slot = presence.inventorySlot();
        if (slot >= 0) {
            // Only what the player really holds is shown to the others.
            net.minecraft.world.item.ItemStack held = slot == Presence.CARRIED_SLOT ? player.inventoryMenu.getCarried()
                    : slot < net.minecraft.world.entity.player.Inventory.INVENTORY_SIZE ? player.getInventory().getItem(slot)
                    : net.minecraft.world.item.ItemStack.EMPTY;
            relayed = presence.withCarried(held.isEmpty() ? held : held.copyWithCount(1));
        }
        station.relayPresence(player, relayed);
    }

    /** What a user's model does, passed on to the others at the station and around it as it is: only the look. */
    private void handleBody(ServerPlayer player, Packets.BodyUpdate update) {
        UUID id = player.getUUID();
        ActiveStation station = mineAt(id, update.pos());
        if (!update.body().active()) {
            // A model going back is passed on whatever the budget holds and whatever its player has opened since: one that
            // nobody sent back would stand at its station for good.
            OwnBody own = ownBodies.get(id);
            if (own != null && own.pos.equals(update.pos())) {
                ownBodies.remove(id);
                own.end();
            }
            if (station != null && station.bodies().containsKey(id)) {
                station.relayBody(player, BodyState.NONE);
            }
            return;
        }
        // A model at a block the player does not work at, while they work at another, is not theirs to show.
        if (station == null && !mine(id).isEmpty() || !update.body().isPlausible()) {
            return;
        }
        if (!bodyLimits.computeIfAbsent(id, uuid -> new RateLimit(BODY_BUDGET_PER_SECOND)).take()) {
            return;
        }
        if (station != null) {
            OwnBody before = ownBodies.remove(id);
            if (before != null) {
                before.end();
            }
            station.relayBody(player, update.body());
        } else {
            relayOwnBody(player, update);
        }
    }

    /**
     * A model at a station the server runs nothing of: one over a block's own menu, or one that lives on the client. All the
     * server knows is that the player stands by that block; it passes the look on to those who see the block.
     */
    private void relayOwnBody(ServerPlayer player, Packets.BodyUpdate update) {
        BlockPos pos = update.pos();
        if (!(player.level() instanceof ServerLevel level) || Math.abs(update.turn()) > 45 || !OwnBody.inPlace(player, level, pos)) {
            return;
        }
        OwnBody known = ownBodies.get(player.getUUID());
        if (known != null && !known.isAt(player, level, pos)) {
            known.end();
            known = null;
        }
        if (known == null) {
            known = new OwnBody(player, level, pos.immutable());
            ownBodies.put(player.getUUID(), known);
        }
        known.last = new Packets.BodyRelay(pos, player.getUUID(), update.facing(), update.turn(), update.body());
        known.shown.clear();
        known.show(known.seeing());
    }

    /**
     * Shows the model of {@code worker} at a station the server runs nothing of to those of {@code seeing} who have not been
     * shown it as it is now, as the server does by itself for those who see its block; returns how many were told, -1 when
     * there is no such model. For tests and diagnostics.
     */
    public int showOwnBody(ServerPlayer worker, java.util.Collection<ServerPlayer> seeing) {
        OwnBody body = ownBodies.get(worker.getUUID());
        return body == null ? -1 : body.show(seeing);
    }

    /** Where the model of a player works at a station the server runs nothing of, or empty: for tests and diagnostics. */
    public Optional<BlockPos> ownBody(ServerPlayer player) {
        OwnBody body = ownBodies.get(player.getUUID());
        return body == null ? Optional.empty() : Optional.of(body.pos);
    }

    private int pourBudget(ServerPlayer player, ActiveStation station, StationAction.Pour pour) {
        TankSpec from = station.type().schema().tanks().get(pour.from());
        TankSpec to = station.type().schema().tanks().get(pour.to());
        if (from == null || to == null) {
            return 0;
        }
        int rate = Math.min(from.pourRate(), to.pourRate());
        PourBudget budget = pourBudgets.computeIfAbsent(player.getUUID(), uuid -> new PourBudget());
        long now = server.getTickCount();
        budget.millibuckets = Math.min(rate, budget.millibuckets + (now - budget.tick) * rate / 20.0);
        budget.tick = now;
        return (int) budget.millibuckets;
    }

    private void spendPour(ServerPlayer player, int amount) {
        PourBudget budget = pourBudgets.get(player.getUUID());
        if (budget != null) {
            budget.millibuckets -= amount;
        }
    }

    private record Key(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private record EntityOffer(int entity, ResourceLocation type, int tick) {
    }

    private record Offer(net.minecraft.world.InteractionHand hand, int tick) {
    }

    /** Millibuckets a player may still pour, refilled at the tanks' pour rate. */
    private static final class PourBudget {
        private double millibuckets = 0.0;
        private long tick;
    }

    /** A per-second budget of messages. */
    /**
     * The model of a player at a station the server runs nothing of: where it works, what was last passed on of it, and who
     * was shown that. The server is not told why such a station is left; it knows when its player cannot be working there.
     */
    private final class OwnBody {
        private final ServerPlayer worker;
        private final ServerLevel level;
        private final BlockPos pos;
        private final net.minecraft.world.level.block.Block block;
        /** Who was shown {@link #last}, and still sees the block. */
        private final Map<UUID, ServerPlayer> shown = new HashMap<>();
        private Packets.BodyRelay last;

        OwnBody(ServerPlayer worker, ServerLevel level, BlockPos pos) {
            this.worker = worker;
            this.level = level;
            this.pos = pos;
            this.block = level.getBlockState(pos).getBlock();
        }

        static boolean inPlace(ServerPlayer player, ServerLevel level, BlockPos pos) {
            return level.isLoaded(pos)
                    && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= OWN_BODY_RANGE * OWN_BODY_RANGE;
        }

        boolean isAt(ServerPlayer player, ServerLevel where, BlockPos at) {
            return worker == player && level == where && pos.equals(at);
        }

        /** Whether its player can still be working there: alive, in that level, by the block, and the block still the same. */
        boolean holds() {
            return worker.isAlive() && !worker.hasDisconnected() && worker.level() == level && inPlace(worker, level, pos)
                    && level.getBlockState(pos).is(block);
        }

        /** Those whose clients have the block now. */
        List<ServerPlayer> seeing() {
            return level.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false);
        }

        /**
         * Tells those of {@code seeing} who were not yet shown the model as it is; one who stopped seeing the block is told
         * again when they are back (their client has dropped it with the block). Returns how many were told.
         */
        int show(java.util.Collection<ServerPlayer> seeing) {
            shown.values().removeIf(player -> !seeing.contains(player));
            int told = 0;
            for (ServerPlayer other : seeing) {
                if (other != worker && !shown.containsKey(other.getUUID()) && hasFeature(other, BodyState.FEATURE)) {
                    shown.put(other.getUUID(), other);
                    Platform.INSTANCE.send(other, forViewer(other, last));
                    told++;
                }
            }
            return told;
        }

        /** Sends the model back for everyone who was shown it or sees the block. */
        void end() {
            Packets.BodyRelay gone = new Packets.BodyRelay(pos, worker.getUUID(), BodyState.NONE);
            java.util.Set<ServerPlayer> all = new java.util.HashSet<>(shown.values());
            all.addAll(seeing());
            for (ServerPlayer other : all) {
                if (other != worker && !other.hasDisconnected() && hasFeature(other, BodyState.FEATURE)) {
                    Platform.INSTANCE.send(other, gone);
                }
            }
            shown.clear();
        }
    }

    private static final class RateLimit {
        private final int budget;
        private int left;
        private long second = -1;

        RateLimit(int budget) {
            this.budget = budget;
            this.left = budget;
        }

        boolean take() {
            if (left <= 0) {
                return false;
            }
            left--;
            return true;
        }

        void reset(long now) {
            if (now != second) {
                second = now;
                left = budget;
            }
        }
    }
}
