package com.pockyl.diegesis.impl.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.network.DiegesisNetwork;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.network.Presence;
import com.pockyl.diegesis.platform.Platform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A station in use on the server: its users, its state (a host block entity's, or one for this use only), its logic,
 * and the players around it who see it ("watchers"). Created when the first player opens the block, dropped when the
 * last one leaves.
 */
final class ActiveStation implements StationContext {
    /** Players this close (blocks) see the station's state and the objects being carried. */
    static final double WATCH_RANGE = 32.0;
    private static final int WATCH_REFRESH_TICKS = 10;

    private final StationType type;
    private final ServerLevel level;
    private final BlockPos pos;
    private final Direction facing;
    private final StationState state;
    private final boolean hosted;
    private final StationLogic logic;
    private final List<ServerPlayer> users = new ArrayList<>();
    private final Set<UUID> subscribers = new HashSet<>();
    private final List<ServerPlayer> watchers = new ArrayList<>();
    private final java.util.Map<UUID, String> seats = new java.util.HashMap<>();
    private final java.util.Map<UUID, SeatMount> mounts = new java.util.HashMap<>();
    /** What each user's model does, as their client last said: a player who comes near later is told it. */
    private final java.util.Map<UUID, com.pockyl.diegesis.impl.network.BodyState> bodies = new java.util.HashMap<>();
    private int age;
    /** Where a held station's scene is and who holds it; null at a block station. */
    private final com.pockyl.diegesis.impl.HeldFrame held;
    /** The stack that is the held station: the very object in the hand, whose tag keeps the state. */
    private final net.minecraft.world.item.ItemStack heldStack;
    /** The holder's eyes as the scene opened: farther than {@link #HELD_DRIFT} from there, one hung in the air ends. */
    private final net.minecraft.world.phys.Vec3 heldEyes;
    /** Where the holder stood as the scene opened, and where they were when the watchers were last told of its place. */
    private final net.minecraft.world.phys.Vec3 heldFrom;
    private net.minecraft.world.phys.Vec3 heldShownAt;
    /** What was last written onto the held stack, so that an unchanged state is not written again. */
    private CompoundTag heldSaved;
    /** Blocks the holder of a scene hung in the air may go from where they opened it before it ends. */
    static final double HELD_DRIFT = 1.5;
    /** Ticks between two words to the watchers about a scene that moves with its holder: as often as the game tells of a player. */
    private static final int MOVE_TICKS = 2;
    /** What a held station's scene does as its holder moves; null at a block or entity station. */
    private final Carry carry;

    /** What a held station's scene does as its holder moves. */
    enum Carry {
        /** It stays before their eyes, wherever they walk, fall, fly or ride. */
        BEFORE_EYES,
        /** It rides on their tracked hand, and only they see it. */
        ON_HAND,
        /** It hangs in the air where tracked hands opened it, and is left by going away from there. */
        HUNG
    }
    /** Who holds the item of a held station; null at a block or entity station. */
    private final ServerPlayer holder;
    /** Where an entity station's scene is and at which entity; null at a block or held station. */
    private final com.pockyl.diegesis.impl.EntityFrame entityFrame;
    /** The entity of an entity station; null at a block or held station. */
    private final net.minecraft.world.entity.Entity entity;
    /** What was last written onto the entity, so that an unchanged state is not written again. */
    private CompoundTag entitySaved;

    ActiveStation(StationType type, ServerLevel level, BlockPos pos, Direction facing) {
        this(type, level, pos, facing, null, null, null, null, null);
    }

    /** An entity station: its state comes from the entity ({@code StationHost} or its saved data) and goes back onto it. */
    ActiveStation(StationType type, ServerLevel level, BlockPos pos, com.pockyl.diegesis.impl.EntityFrame frame,
            net.minecraft.world.entity.Entity entity) {
        this(type, level, pos, frame.facing(), null, null, frame, entity, null);
    }

    /** A held station: its state comes from the holder's stack and goes back onto it. */
    ActiveStation(StationType type, ServerLevel level, BlockPos pos, com.pockyl.diegesis.impl.HeldFrame frame, ServerPlayer holder,
            Carry carry) {
        this(type, level, pos, frame.facing(), frame, holder, null, null, carry);
    }

    private ActiveStation(StationType type, ServerLevel level, BlockPos pos, Direction facing, com.pockyl.diegesis.impl.HeldFrame frame,
            ServerPlayer holder, com.pockyl.diegesis.impl.EntityFrame entityFrame, net.minecraft.world.entity.Entity entity,
            Carry carry) {
        this.carry = carry;
        this.holder = holder;
        this.type = type;
        this.level = level;
        this.pos = pos.immutable();
        this.facing = facing;
        this.held = frame;
        this.heldStack = holder != null ? holder.getItemInHand(frame.hand()) : null;
        this.heldEyes = holder != null ? holder.getEyePosition() : null;
        this.heldFrom = holder != null ? holder.position() : null;
        this.heldShownAt = heldFrom;
        this.entityFrame = entityFrame;
        this.entity = entity;
        StationState hostState = null;
        Object host = entity != null ? entity : held == null ? level.getBlockEntity(pos) : null;
        if (host instanceof StationHost stationHost) {
            hostState = stationHost.stationState();
            if (hostState.schema() != type.schema()) {
                DiegesisMod.LOGGER.warn("{} keeps a state of another schema than station {}; using a temporary one",
                        entity != null ? entity : "Block entity at " + pos, type.id());
                hostState = null;
            }
        }
        this.hosted = hostState != null;
        this.state = hosted ? hostState : new StationState(type.schema());
        if (heldStack != null) {
            com.pockyl.diegesis.api.state.HeldStations.load(heldStack, state, level.registryAccess());
            com.pockyl.diegesis.impl.HeldSlotStorage.bind(type, state, () -> heldStack);
            heldSaved = state.save(level.registryAccess());
        }
        if (entity != null && !hosted) {
            com.pockyl.diegesis.api.state.EntityStations.load(entity, type, state);
            entitySaved = state.save(level.registryAccess());
        }
        this.logic = com.pockyl.diegesis.impl.Listeners.wrap(type.id(), type.logic().create(this));
        if (!hosted && held == null && entity == null && keepsLooseItems()) {
            DiegesisMod.LOGGER.warn("Station {} keeps items but the block entity at {} is not a StationHost and no storage is bound:"
                    + " they are lost on close", type.id(), pos);
        }
    }

    /** Whether something is kept between uses that nothing here can keep: logic may bind kept slots to a storage. */
    private boolean keepsLooseItems() {
        return type.schema().slotGroups().values().stream().anyMatch(group -> !group.rules().returnOnClose() && !state.isBound(group.name()))
                || type.schema().tanks().values().stream().anyMatch(com.pockyl.diegesis.api.state.TankSpec::keep);
    }

    @Override
    public StationType type() {
        return type;
    }

    @Override
    public Level level() {
        return level;
    }

    ServerLevel serverLevel() {
        return level;
    }

    @Override
    public BlockPos pos() {
        return pos;
    }

    @Override
    public BlockState blockState() {
        return level.getBlockState(pos);
    }

    @Override
    public Direction facing() {
        return facing;
    }

    @Override
    public StationState state() {
        return state;
    }

    @Override
    public java.util.Optional<net.minecraft.world.InteractionHand> heldHand() {
        return held == null ? java.util.Optional.empty() : java.util.Optional.of(held.hand());
    }

    @Override
    public net.minecraft.world.item.ItemStack heldStack() {
        return heldStack == null ? net.minecraft.world.item.ItemStack.EMPTY : heldStack;
    }

    /** Who holds the item of a held station; null at a block or entity station. */
    ServerPlayer holder() {
        return holder;
    }

    /** Whether the scene goes with its holder and they have taken it away from the cell it was opened in. */
    boolean isCarriedOff() {
        return held != null && carry != Carry.HUNG && (holder.level() != level || holder.getEyePosition().distanceToSqr(heldEyes) > HELD_DRIFT * HELD_DRIFT);
    }

    /** Where the held station's scene is now; null at a block station. */
    com.pockyl.diegesis.impl.HeldFrame heldFrame() {
        return carry == Carry.BEFORE_EYES ? held.moved(holder.position().subtract(heldFrom)) : held;
    }

    /** Tells the watchers where the scene is as its holder takes it along. */
    private void showMove() {
        if (carry != Carry.BEFORE_EYES || age % MOVE_TICKS != 0 || holder.position().equals(heldShownAt)) {
            return;
        }
        heldShownAt = holder.position();
        for (ServerPlayer watcher : watchers) {
            if (subscribers.contains(watcher.getUUID()) && !watcher.hasDisconnected()) {
                sendPlace(watcher);
            }
        }
    }

    /** The inventory slot the user must not touch while this is open: the held stack's, or -1. */
    int lockedSlot(Player player) {
        return held == null ? -1 : com.pockyl.diegesis.impl.HeldFrame.inventorySlot(player, held.hand());
    }

    @Override
    public java.util.Optional<net.minecraft.world.entity.Entity> entity() {
        return java.util.Optional.ofNullable(entity);
    }

    /** Where the entity station's scene is; null at a block or held station. */
    com.pockyl.diegesis.impl.EntityFrame entityFrame() {
        return entityFrame;
    }

    /** Writes the state onto the entity when it changed since the last time; an entity that is its own host keeps it itself. */
    private void saveEntity() {
        if (entity == null || hosted) {
            return;
        }
        CompoundTag saved = state.save(level.registryAccess());
        if (!saved.equals(entitySaved)) {
            entitySaved = saved;
            com.pockyl.diegesis.api.state.EntityStations.save(entity, type, state);
        }
    }

    /**
     * Holds a mob still for the user who came first while it is worked at ({@code holdsEntityStill}), or lets it go: {@code null}
     * as the station ends.
     */
    private void holdEntity(Player worker) {
        if (entity instanceof net.minecraft.world.entity.Mob && type.holdsEntityStill()) {
            // The body as its scene was laid: the frame's turn is the body's yaw turned round (the scene's front is its head).
            com.pockyl.diegesis.impl.EntityData.of(entity).diegesis$setHoldYaw(entityFrame.yaw() - 180.0F);
            com.pockyl.diegesis.impl.EntityData.of(entity).diegesis$setWorker(worker);
        }
    }

    /** Writes the state onto the held stack when it changed since the last time. */
    private void saveHeld() {
        if (heldStack == null) {
            return;
        }
        CompoundTag saved = state.save(level.registryAccess());
        if (!saved.equals(heldSaved)) {
            heldSaved = saved;
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, heldStack,
                    tag -> tag.put(com.pockyl.diegesis.api.state.HeldStations.KEY, saved.copy()));
        }
    }

    /** Tells a player where the held station is, before its first state reaches them. */
    private void sendPlace(ServerPlayer player) {
        if (held != null) {
            Platform.INSTANCE.send(player, new Packets.HeldPlace(pos, type.id(), heldFrame()));
        }
        if (entityFrame != null) {
            Platform.INSTANCE.send(player, new Packets.EntityPlace(pos, type.id(), entityFrame));
        }
    }

    @Override
    public Collection<ServerPlayer> users() {
        return Collections.unmodifiableList(users);
    }

    @Override
    public java.util.Optional<String> seatOf(Player player) {
        return java.util.Optional.ofNullable(seats.get(player.getUUID()));
    }

    StationLogic logic() {
        return logic;
    }

    /** Gives a newcomer the free seat nearest to them, and sits them down there. */
    private void takeSeat(ServerPlayer player) {
        type.nearestSeat(pos, facing, player.position(), seat -> !seats.containsValue(seat.id())).ifPresent(seat -> {
            seats.put(player.getUUID(), seat.id());
            if (seat.sit()) {
                SeatMount mount = SeatMount.sit(level, player, seat.worldPosition(pos, facing));
                if (mount != null) {
                    mounts.put(player.getUUID(), mount);
                }
            }
        });
    }

    private void leaveSeat(ServerPlayer player) {
        seats.remove(player.getUUID());
        SeatMount mount = mounts.remove(player.getUUID());
        if (mount != null) {
            mount.leave(player);
        }
    }

    boolean isEmpty() {
        return users.isEmpty();
    }

    @Override
    public void effect(Identifier effect, String node, CompoundTag data) {
        Packets.Effect packet = new Packets.Effect(pos, effect, node == null ? "" : node, data);
        forEachRecipient(player -> Platform.INSTANCE.send(player, packet));
        com.pockyl.diegesis.impl.Listeners.effect(logic, this, effect, node == null || node.isEmpty() ? null : node, data);
    }

    /** An effect a user's client played and shares: the others near see it, the listeners hear of it. */
    void relayEffect(ServerPlayer from, Identifier effect, String node, CompoundTag data) {
        Packets.Effect packet = new Packets.Effect(pos, effect, node == null ? "" : node, data);
        forEachRecipient(player -> {
            if (player != from) {
                Platform.INSTANCE.send(player, packet);
            }
        });
        com.pockyl.diegesis.impl.Listeners.effect(logic, this, effect, node == null || node.isEmpty() ? null : node, data);
    }

    void addUser(ServerPlayer player) {
        boolean first = users.isEmpty();
        users.add(player);
        if (first) {
            holdEntity(player);
        }
        takeSeat(player);
        if (first) {
            logic.updateOutputs(this);
        }
        logic.onOpen(this, player);
        subscribers.add(player.getUUID());
        // What onOpen changed goes out first: the snapshot below forgets what is pending, and the others would never hear of it.
        flush();
        byte[] full = encodeState(player, true);
        sendPlace(player);
        Platform.INSTANCE.send(player, new Packets.Opened(pos, type.id(), facing, full, seats.getOrDefault(player.getUUID(), "")));
        sendBodies(player);
        refreshWatchers();
    }

    /** Removes a user; returns whether the station is now unused. */
    boolean removeUser(ServerPlayer player, boolean notify) {
        if (!users.remove(player)) {
            return users.isEmpty();
        }
        relayPresence(player, Presence.NONE);
        if (bodies.containsKey(player.getUUID())) {
            relayBody(player, com.pockyl.diegesis.impl.network.BodyState.NONE);
        }
        logic.onClose(this, player);
        leaveSeat(player);
        // The cursor stack always goes back. When the last user leaves, the slots that are not kept give their items back
        // and the tanks that are not kept start over - also on a block entity's station, which saves only the kept ones.
        com.pockyl.diegesis.impl.action.ActionHandler.returnItems(this, logic, player, users.isEmpty());
        player.inventoryMenu.broadcastChanges();
        flush();
        if (held != null) {
            // What the last moves left goes onto the stack, and the holder's client sees the stack as it is now.
            saveHeld();
            player.inventoryMenu.broadcastChanges();
        }
        saveEntity();
        if (entity != null) {
            // The mob looks at whoever still works here, or goes its own way again.
            holdEntity(users.isEmpty() ? null : users.get(0));
        }
        if (notify && Platform.INSTANCE.hasChannel(player)) {
            Platform.INSTANCE.send(player, new Packets.Closed(pos));
        }
        return users.isEmpty();
    }

    /** Called when the station ends: tells the watchers to forget its temporary state. */
    void end() {
        Packets.Closed closed = new Packets.Closed(pos);
        for (ServerPlayer watcher : watchers) {
            if (!users.contains(watcher)) {
                Platform.INSTANCE.send(watcher, closed);
            }
        }
        subscribers.clear();
        watchers.clear();
        holdEntity(null);
    }

    void tick() {
        age++;
        logic.tick(this);
        if (age % WATCH_REFRESH_TICKS == 0) {
            refreshWatchers();
        }
        showMove();
        flush();
    }

    /** Sends what changed to everyone subscribed; newcomers get everything. */
    void flush() {
        state.pollStorages();
        boolean dirty = state.isDirty();
        if (dirty) {
            List<ServerPlayer> subscribed = new ArrayList<>();
            forEachRecipient(player -> {
                if (subscribers.contains(player.getUUID())) {
                    subscribed.add(player);
                }
            });
            if (subscribed.isEmpty()) {
                // Nobody to tell: the changes are forgotten unwritten, as writing them would only throw them away.
                state.takeChanges();
            } else {
                Packets.StateSync packet = new Packets.StateSync(pos, type.id(), facing, false, encodeState(subscribed.get(0), false));
                for (ServerPlayer player : subscribed) {
                    Platform.INSTANCE.send(player, packet);
                }
            }
            saveHeld();
            saveEntity();
            if (hosted && entity == null) {
                BlockEntity blockEntity = level.getBlockEntity(pos);
                if (blockEntity != null) {
                    blockEntity.setChanged();
                    BlockState blockState = blockEntity.getBlockState();
                    level.sendBlockUpdated(pos, blockState, blockState, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                }
            }
        }
        List<ServerPlayer> newcomers = new ArrayList<>();
        forEachRecipient(player -> {
            if (!subscribers.contains(player.getUUID())) {
                newcomers.add(player);
            }
        });
        if (!newcomers.isEmpty()) {
            Packets.StateSync packet = new Packets.StateSync(pos, type.id(), facing, true, encodeState(newcomers.get(0), true));
            for (ServerPlayer player : newcomers) {
                subscribers.add(player.getUUID());
                sendPlace(player);
                Platform.INSTANCE.send(player, packet);
                sendBodies(player);
            }
        }
    }

    /**
     * The state's changes (all of it with {@code full}) as bytes for a message to {@code player}. They are written as that
     * player's connection would write them: mods that change items per connection (Polymer on Fabric) need to know whom
     * they go to, and throw without it. Bytes shared by several players are written for the first; they all have Diegesis.
     */
    private byte[] encodeState(ServerPlayer player, boolean full) {
        return Platform.INSTANCE.encodeFor(player,
                () -> DiegesisNetwork.toBytes(level.registryAccess(), buf -> state.writeChanges(buf, full)));
    }

    void relayPresence(ServerPlayer from, Presence presence) {
        Packets.PresenceRelay packet = new Packets.PresenceRelay(pos, from.getUUID(), presence);
        forEachRecipient(player -> {
            if (player != from) {
                Platform.INSTANCE.send(player, packet);
            }
        });
    }

    /** What a user's model does now, to everyone else here whose client can read it. */
    void relayBody(ServerPlayer from, com.pockyl.diegesis.impl.network.BodyState body) {
        if (body.active()) {
            bodies.put(from.getUUID(), body);
        } else {
            bodies.remove(from.getUUID());
        }
        StationManager manager = StationManager.get(level.getServer());
        Packets.BodyRelay packet = new Packets.BodyRelay(pos, from.getUUID(), body);
        forEachRecipient(player -> {
            if (player != from && manager.hasFeature(player, com.pockyl.diegesis.impl.network.BodyState.FEATURE)) {
                Platform.INSTANCE.send(player, manager.forViewer(player, packet));
            }
        });
    }

    /** Tells a player who starts to see this station what the models of those working here do. */
    private void sendBodies(ServerPlayer to) {
        if (bodies.isEmpty() || !StationManager.get(level.getServer()).hasFeature(to, com.pockyl.diegesis.impl.network.BodyState.FEATURE)) {
            return;
        }
        bodies.forEach((user, body) -> {
            if (!user.equals(to.getUUID())) {
                Platform.INSTANCE.send(to, StationManager.get(level.getServer()).forViewer(to, new Packets.BodyRelay(pos, user, body)));
            }
        });
    }

    /** What the users' models do, by player: for tests and diagnostics. */
    java.util.Map<UUID, com.pockyl.diegesis.impl.network.BodyState> bodies() {
        return java.util.Collections.unmodifiableMap(bodies);
    }

    /** Whether a user may still work here: alive, in the level, in reach, and the block is still this station. */
    boolean canStay(ServerPlayer player) {
        // Hurt: a successful hit sets the cooldown to 20 ticks; the first half of it is the hit itself.
        if (type.leavesWhenHurt() && player.damageCooldownTime > 10) {
            return false;
        }
        if (entity != null) {
            // The entity must still be there, where its scene is, and its station still take it (a sheep sheared bare).
            double reach = type.reach() + 1.5;
            return player.isAlive() && !player.hasDisconnected() && player.level() == level && !player.isSpectator()
                    && entity.level() == level && entityFrame.holds(entity, pos, type.followsEntity()) && type.matchesEntity(entity)
                    && player.getEyePosition().distanceToSqr(entity.getBoundingBox().getCenter()) <= reach * reach;
        }
        if (held != null) {
            // The stack itself must stay in the hand: another one there (swapped by a mod) would get this one's state. A scene
            // hung in the air is left by walking off from it; any other is wherever the player is, who may be flying or riding.
            return player.isAlive() && !player.hasDisconnected() && player.level() == level && !player.isSpectator()
                    && player.getItemInHand(held.hand()) == heldStack && !heldStack.isEmpty()
                    && (carry != Carry.HUNG || player.getEyePosition().distanceToSqr(heldEyes) <= HELD_DRIFT * HELD_DRIFT);
        }
        double reach = type.reach() + 1.5;
        return player.isAlive() && !player.hasDisconnected() && player.level() == level && !player.isSpectator()
                && SubLevels.distanceSqr(level, pos, player.getEyePosition()) <= reach * reach && type.matches(level.getBlockState(pos));
    }

    List<ServerPlayer> invalidUsers() {
        List<ServerPlayer> invalid = new ArrayList<>();
        for (ServerPlayer player : users) {
            if (!canStay(player)) {
                invalid.add(player);
            }
        }
        return invalid;
    }

    private void refreshWatchers() {
        watchers.clear();
        double rangeSq = WATCH_RANGE * WATCH_RANGE;
        Vec3 center = carry == Carry.BEFORE_EYES ? holder.position() : SubLevels.center(level, pos, false);
        for (ServerPlayer player : level.players()) {
            // A scene on its holder's hand is theirs alone: the others see the item in that hand, as it changes.
            if (carry != Carry.ON_HAND && !users.contains(player) && player.distanceToSqr(center) <= rangeSq && Platform.INSTANCE.hasChannel(player)
                    && (entity == null || StationManager.get(level.getServer()).hasFeature(player, Packets.FEATURE_ENTITY))) {
                watchers.add(player);
            }
        }
        subscribers.removeIf(uuid -> {
            boolean gone = users.stream().noneMatch(p -> p.getUUID().equals(uuid))
                    && watchers.stream().noneMatch(p -> p.getUUID().equals(uuid));
            if (gone) {
                forgetBodies(uuid);
                forgetCarried(uuid);
            }
            return gone;
        });
    }

    /**
     * Sends the models here back for a player who is told no more of this station (gone out of its range): what the models
     * do from now on would not reach that player, their leaving neither, and a client that still shows the station from
     * afar would keep them at it. They are told again with the station's state when the player is back.
     */
    private void forgetBodies(UUID watcher) {
        if (bodies.isEmpty()) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(watcher);
        if (player == null || player.hasDisconnected()
                || !StationManager.get(level.getServer()).hasFeature(player, com.pockyl.diegesis.impl.network.BodyState.FEATURE)) {
            return;
        }
        for (UUID user : bodies.keySet()) {
            Platform.INSTANCE.send(player, new Packets.BodyRelay(pos, user, com.pockyl.diegesis.impl.network.BodyState.NONE));
        }
    }

    /** A scene its holder has taken out of a watcher's sight is gone there: told of no more moves, it would hang in the air. */
    private void forgetCarried(UUID watcher) {
        ServerPlayer player = carry == Carry.BEFORE_EYES ? level.getServer().getPlayerList().getPlayer(watcher) : null;
        if (player != null && player.level() == level && !player.hasDisconnected()) {
            Platform.INSTANCE.send(player, new Packets.Closed(pos));
        }
    }

    private void forEachRecipient(java.util.function.Consumer<ServerPlayer> action) {
        for (ServerPlayer user : users) {
            action.accept(user);
        }
        for (ServerPlayer watcher : watchers) {
            if (!users.contains(watcher) && !watcher.hasDisconnected()) {
                action.accept(watcher);
            }
        }
    }

    @Override
    public String toString() {
        return "ActiveStation[" + type.id() + " at " + pos + ", " + users.size() + " users]";
    }

    static boolean isUser(ActiveStation station, Player player) {
        return station.users.contains(player);
    }
}
