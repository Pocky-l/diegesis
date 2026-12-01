package com.pockyl.diegesis.impl.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.action.ActionHandler;
import com.pockyl.diegesis.impl.action.StationAction;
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

    private static StationManager instance;

    private final MinecraftServer server;
    private final Map<Key, ActiveStation> stations = new HashMap<>();
    private final Map<UUID, ActiveStation> byPlayer = new HashMap<>();
    private final Map<UUID, RateLimit> actionLimits = new HashMap<>();
    private final Map<UUID, RateLimit> effectLimits = new HashMap<>();
    private final Map<UUID, RateLimit> presenceLimits = new HashMap<>();
    private final Map<UUID, PourBudget> pourBudgets = new HashMap<>();
    /** Held stations server code asked a client to open ({@code Diegesis.openHeld}), by player: the hand and the tick asked. */
    private final Map<UUID, Offer> offers = new HashMap<>();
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

    public void handle(ServerPlayer player, Packets.ClientPacket packet) {
        if (packet instanceof Packets.Open open) {
            if (!open(player, open.pos())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.OpenHeld open) {
            if (!openHeld(player, open.frame().hand(), open.pos(), open.frame())) {
                Platform.INSTANCE.send(player, new Packets.Denied(open.pos()));
            }
        } else if (packet instanceof Packets.Close) {
            close(player, false);
        } else if (packet instanceof Packets.Action action) {
            handleAction(player, action);
        } else if (packet instanceof Packets.PresenceUpdate update) {
            handlePresence(player, update);
        }
    }

    /** Opens the station at {@code pos} for the player; false when it cannot be opened. */
    public boolean open(ServerPlayer player, BlockPos pos) {
        return Platform.INSTANCE.hasChannel(player) && openWithoutChannelCheck(player, pos);
    }

    /** {@link #open} for players without the library's channel: game tests (mock players) and load tests only. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public boolean openWithoutChannelCheck(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos) || player.isSpectator()) {
            return false;
        }
        BlockState blockState = level.getBlockState(pos);
        StationType type = StationRegistry.find(blockState).orElse(null);
        if (type == null || type.authority() != Authority.SERVER || !type.openCondition().test(player, pos, blockState)
                || !type.anchor().resolve(level, pos, blockState).equals(pos)) {
            return false;
        }
        double reach = type.reach();
        if (SubLevels.distanceSqr(level, pos, player.getEyePosition()) > reach * reach) {
            return false;
        }
        Key key = new Key(level.dimension(), pos.immutable());
        ActiveStation station = stations.get(key);
        if (station != null && station == byPlayer.get(player.getUUID())) {
            return true;
        }
        // Opening stands in for the right-click the client cancelled: spawn protection, the world border and claim mods
        // (through the loader's block-use event) decide as they would for that click.
        if (!level.mayInteract(player, pos) || !Platform.INSTANCE.mayUseBlock(player, pos)) {
            return false;
        }
        if (station != null && (station.type() != type || !type.shared() && !station.isEmpty())) {
            return false;
        }
        close(player, true);
        if (station == null) {
            // On a moving structure, where the player stands as seen from the structure's own blocks.
            Vec3 from = SubLevels.toLevel(level, pos, player.position(), false);
            Direction towardsPlayer = Direction.getNearest(from.x - pos.getX() - 0.5, 0.0, from.z - pos.getZ() - 0.5);
            if (!towardsPlayer.getAxis().isHorizontal()) {
                towardsPlayer = player.getDirection().getOpposite();
            }
            station = new ActiveStation(type, level, key.pos(), type.orientation().resolve(blockState, towardsPlayer));
            stations.put(key, station);
        }
        byPlayer.put(player.getUUID(), station);
        station.addUser(player);
        return true;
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
        if (!offered && !type.heldOpenCondition().test(player, hand, stack)) {
            return false;
        }
        com.pockyl.diegesis.impl.HeldFrame placed = new com.pockyl.diegesis.impl.HeldFrame(player.getId(), hand, frame.x(), frame.y(),
                frame.z(), frame.yaw());
        // The scene must be in front of the holder's face: its cell no farther than an arm's length or so from the eyes.
        double far = com.pockyl.diegesis.impl.HeldFrame.MAX_DISTANCE;
        if (placed.toWorld(pos, new org.joml.Vector3f(8.0F, 8.0F, 8.0F)).distanceToSqr(player.getEyePosition()) > far * far) {
            return false;
        }
        Key key = new Key(level.dimension(), pos.immutable());
        ActiveStation mine = byPlayer.get(player.getUUID());
        if (mine != null && mine.heldFrame() != null && mine.heldStack() == stack) {
            return mine.pos().equals(pos);
        }
        // Its key must be free: no station in use there, and no station block a client would show an idle scene for.
        if (stations.containsKey(key) || StationRegistry.find(level.getBlockState(pos)).isPresent()) {
            return false;
        }
        close(player, true);
        ActiveStation station = new ActiveStation(type, level, key.pos(), placed, player);
        stations.put(key, station);
        byPlayer.put(player.getUUID(), station);
        station.addUser(player);
        return true;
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

    /** The inventory slot a player must not touch now: the held stack of the held station they use, or -1. */
    public int lockedSlot(net.minecraft.world.entity.player.Player player) {
        ActiveStation station = byPlayer.get(player.getUUID());
        return station == null ? -1 : station.lockedSlot(player);
    }

    /** Ends the player's use of their station, if any. {@code notify} tells their client (it did not ask itself). */
    public void close(ServerPlayer player, boolean notify) {
        ActiveStation station = byPlayer.remove(player.getUUID());
        if (station == null) {
            return;
        }
        if (station.removeUser(player, notify)) {
            station.end();
            stations.values().remove(station);
        }
    }

    public void sendStationTypes(ServerPlayer player) {
        if (Platform.INSTANCE.hasChannel(player)) {
            Platform.INSTANCE.send(player, new Packets.Stations(StationRegistry.all().stream().map(StationType::id).toList()));
        }
    }

    public void onLogout(ServerPlayer player) {
        close(player, false);
        actionLimits.remove(player.getUUID());
        effectLimits.remove(player.getUUID());
        presenceLimits.remove(player.getUUID());
        pourBudgets.remove(player.getUUID());
        offers.remove(player.getUUID());
    }

    public void tick() {
        if (stations.isEmpty()) {
            return;
        }
        for (ActiveStation station : List.copyOf(stations.values())) {
            for (ServerPlayer player : station.invalidUsers()) {
                close(player, true);
            }
            if (stations.containsValue(station)) {
                try {
                    station.tick();
                } catch (RuntimeException e) {
                    // A broken station logic must not take the server down: end the station and say why.
                    DiegesisMod.LOGGER.error("Station {} failed and was closed", station, e);
                    for (ServerPlayer player : new ArrayList<>(station.users())) {
                        close(player, true);
                    }
                }
            }
        }
        long second = server.getTickCount() / 20L;
        actionLimits.values().forEach(limit -> limit.reset(second));
        effectLimits.values().forEach(limit -> limit.reset(second));
        presenceLimits.values().forEach(limit -> limit.reset(second));
    }

    /** Number of stations in use, for tests and diagnostics. */
    public int activeCount() {
        return stations.size();
    }

    private void handleAction(ServerPlayer player, Packets.Action packet) {
        ActiveStation station = byPlayer.get(player.getUUID());
        if (station == null || !station.pos().equals(packet.pos())) {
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
        ActiveStation station = byPlayer.get(player.getUUID());
        Presence presence = update.presence();
        if (station == null || !station.pos().equals(update.pos()) || !presence.isPlausible()) {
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

    private record Offer(net.minecraft.world.InteractionHand hand, int tick) {
    }

    /** Millibuckets a player may still pour, refilled at the tanks' pour rate. */
    private static final class PourBudget {
        private double millibuckets = 0.0;
        private long tick;
    }

    /** A per-second budget of messages. */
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
