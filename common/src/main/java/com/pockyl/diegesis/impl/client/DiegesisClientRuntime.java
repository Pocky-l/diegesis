package com.pockyl.diegesis.impl.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.OpenReach;
import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.impl.SubLevels;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.menu.MenuSession;
import com.pockyl.diegesis.impl.network.DiegesisNetwork;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The client half of the library: wiring called by the loaders, and the hook that turns a block use into a station. */
public final class DiegesisClientRuntime {
    /** Station types whose open condition threw, each logged once. */
    private static final Set<Identifier> FAILED_CONDITIONS = ConcurrentHashMap.newKeySet();
    /** The use being sent is the menu of a station gone over to: {@link #onUseBlock} lets it through. */
    private static boolean usingForMenu;
    /** A station opened from the use-block event: the use's packet, sent after the event, stays on the client. */
    private static boolean dropUsePacket;
    /** The use being made reached {@link #onUseBlock}: no mod took the click in the loader's use-block event before it. */
    private static boolean useReachedStations;
    /** The use being made was stopped by {@link #beforeUseBlock} or is already past {@link #afterUseBlock}. */
    private static boolean useOver = true;

    private DiegesisClientRuntime() {
    }

    public static void init() {
        DiegesisNetwork.setClientHandler(packet -> ClientStations.get().handle(packet));
        com.pockyl.diegesis.impl.client.vr.VrSupport.init();
        com.pockyl.diegesis.api.client.motion.FirstPersonHands.take(com.pockyl.diegesis.api.Diegesis.MOD_ID,
                hand -> com.pockyl.diegesis.impl.client.motion.Motions.get().takesHand(hand));
        com.pockyl.diegesis.impl.EntityKeep.clientHold = entity -> ClientStations.get().heldBody(entity);
    }

    /** End of every client tick. */
    public static void tick() {
        com.pockyl.diegesis.impl.client.motion.PunchyHands.register();
        com.pockyl.diegesis.impl.client.focus.CameraMods.firstPersonModel();
        // frame() runs only while a station is worked at: a stale focus screen given back later is closed here.
        FocusController.dropStaleScreen(Minecraft.getInstance());
        ClientStations.get().tick();
        com.pockyl.diegesis.impl.client.menu.MenuSession.get().tick();
        com.pockyl.diegesis.impl.client.hands.Hands.tickUses();
        com.pockyl.diegesis.impl.client.hands.HandsSession.tick();
        com.pockyl.diegesis.impl.client.hands.HandTray.tick();
        com.pockyl.diegesis.impl.client.hands.HandProps.tick();
        com.pockyl.diegesis.impl.client.hands.Hands.tick();
        com.pockyl.diegesis.impl.client.hands.HandTyping.tick();
        com.pockyl.diegesis.impl.client.motion.Motions.get().tick();
    }

    /**
     * Head of the game's block use, before the loader's use-block event. While the camera is at or flying back from a
     * station, a use must never reach a station block (its vanilla GUI would open): the same station opens again, another
     * one waits until the camera is back. A part of a multiblock whose main block is not whole is not used either.
     * Returns {@link InteractionResult#CONSUME} to stop the use there, or null to let it go on.
     */
    public static InteractionResult beforeUseBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        dropUsePacket = false;
        useReachedStations = false;
        useOver = false;
        if (!usingForMenu && com.pockyl.diegesis.impl.client.hands.HandsSession.takesUse()) {
            useOver = true;
            return InteractionResult.CONSUME;
        }
        if (usingForMenu || hand != InteractionHand.MAIN_HAND || StationRegistry.isEmpty()) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type == null) {
            return null;
        }
        BlockPos main = mainBlock(player, type, pos, state);
        if (main == null || !mayUseWhileFocused(main)) {
            useOver = true;
            return InteractionResult.CONSUME;
        }
        return null;
    }

    /**
     * The player used a block (right click), from the last listener of the loader's use-block event on the client: a mod
     * that takes the click in that event (a glue, a wrench, a selection tool) has it first, as on the server, which asks the
     * same event before it lets a station open. Returns {@link InteractionResult#SUCCESS} when it opened a station: the
     * caller cancels the event and the use is not sent to the server, so the block's own GUI does not open. Null lets the
     * use go on.
     */
    public static InteractionResult onUseBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        useReachedStations = true;
        com.pockyl.diegesis.impl.client.motion.Motions.get().using(hand, hit.getBlockPos());
        if (usingForMenu || hand != InteractionHand.MAIN_HAND || StationRegistry.isEmpty()) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type == null) {
            return null;
        }
        // A part of a multiblock opens the station of its main block.
        BlockPos main = mainBlock(player, type, pos, state);
        if (main == null || !mayUseWhileFocused(main)) {
            return null;
        }
        if (!main.equals(pos)) {
            pos = main;
            state = player.level().getBlockState(pos);
        }
        if (!mayOpen(player, type, pos, state, true)) {
            return null;
        }
        boolean server = type.authority() == Authority.SERVER;
        boolean menu = type.authority() == Authority.MENU;
        if (com.pockyl.diegesis.impl.client.hands.Hands.isActive()) {
            // Tracked hands: the station opens where it stands, the camera stays in the head.
            if (menu && com.pockyl.diegesis.impl.client.hands.HandsSession.station() != null
                    && com.pockyl.diegesis.impl.client.hands.HandsSession.station().pos().equals(pos)) {
                // Worked by hand already: its menu is open or on its way, a second use would only open it again.
                dropUsePacket = true;
                return InteractionResult.SUCCESS;
            }
            com.pockyl.diegesis.impl.client.hands.HandsSession.leaveFor(pos, type);
            if (com.pockyl.diegesis.impl.client.hands.HandsSession.workAt(pos)) {
                // Open beside the one worked at already: it is the one worked at now.
                dropUsePacket = true;
                return InteractionResult.SUCCESS;
            }
            ClientStation station = prepare(player, type, pos, state);
            if (server && com.pockyl.diegesis.impl.client.hands.HandsSession.station() != station) {
                ClientPlatform.INSTANCE.sendToServer(com.pockyl.diegesis.impl.client.hands.HandsSession.openMessage(pos));
            }
            if (menu) {
                // The use goes to the server as vanilla sends it; the menu it opens is taken without its screen.
                MenuSession.get().arm(station);
            }
            com.pockyl.diegesis.impl.client.hands.HandsSession.begin(station, server || menu);
            if (menu) {
                return null;
            }
            dropUsePacket = true;
            return InteractionResult.SUCCESS;
        }
        ClientStation station = prepare(player, type, pos, state);
        if (server) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Open(pos));
        }
        if (menu) {
            // The use goes to the server as vanilla sends it; the menu it opens is taken without its screen.
            com.pockyl.diegesis.impl.client.menu.MenuSession.get().arm(station);
        }
        FocusController.get().begin(station, server || menu);
        if (menu) {
            return null;
        }
        dropUsePacket = true;
        return InteractionResult.SUCCESS;
    }

    /** The type of the station a tracked hand opens now at {@code pos}, or null. */
    public static StationType handStationAt(LocalPlayer player, BlockPos pos) {
        return opensByHand(player, pos) ? StationRegistry.find(player.level().getBlockState(pos)).orElse(null) : null;
    }

    /** Whether the block at {@code pos} has a station that a tracked hand opens now. */
    public static boolean opensByHand(LocalPlayer player, BlockPos pos) {
        if (StationRegistry.isEmpty() || FocusController.get().isActive()) {
            return false;
        }
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        return type != null && pos.equals(mainBlock(player, type, pos, state)) && mayOpen(player, type, pos, state, true);
    }

    /**
     * A tracked hand came to the block at {@code pos}: its station opens for working by hand, as a use would open it. False
     * when there is no station there that opens so now (none, a part of a multiblock, not allowed). A menu station sends its
     * block's use, as a right click on it would, and is worked once its menu has come.
     */
    public static boolean openByHand(LocalPlayer player, BlockPos pos) {
        if (!opensByHand(player, pos)) {
            return false;
        }
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        boolean server = type.authority() == Authority.SERVER;
        boolean menu = type.authority() == Authority.MENU;
        com.pockyl.diegesis.impl.client.hands.HandsSession.leaveFor(pos, type);
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.workAt(pos)) {
            // Open beside the one worked at already: it is the one worked at now.
            return true;
        }
        ClientStation station = prepare(player, type, pos, state);
        if (server) {
            ClientPlatform.INSTANCE.sendToServer(com.pockyl.diegesis.impl.client.hands.HandsSession.openMessage(pos));
        }
        if (menu) {
            // A use of its own, as vanilla sends it, once no earlier use is still unanswered; the menu it opens is the station's.
            MenuSession.get().useNext(station, () -> useForMenu(player, pos));
        }
        com.pockyl.diegesis.impl.client.hands.HandsSession.begin(station, server || menu);
        return true;
    }

    /** A mod's code opens the station of the block at {@code pos} for the tracked hands ({@code WorldHands.openStation}). */
    public static boolean openForHands(BlockPos pos) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().gui.screen() != null || !com.pockyl.diegesis.impl.client.hands.Hands.isActive()) {
            return false;
        }
        BlockPos main = stationBlock(player, pos);
        return main != null && (com.pockyl.diegesis.impl.client.hands.HandsSession.isOpen(main) || openByHand(player, main));
    }

    /**
     * A station within reach of the tracked hands opens beside the one worked at, by itself: false when there is none at
     * {@code pos} that opens so now. Not a station with a menu (one menu at a time, and opening one sends the block's use).
     */
    public static boolean joinByHand(LocalPlayer player, BlockPos pos) {
        if (!opensByHand(player, pos)) {
            return false;
        }
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type.authority() == Authority.MENU
                || type.authority() == Authority.SERVER && !com.pockyl.diegesis.impl.client.hands.HandsSession.groups()) {
            return false;
        }
        boolean server = type.authority() == Authority.SERVER;
        ClientStation station = prepare(player, type, pos, state);
        if (server) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Join(pos));
        }
        com.pockyl.diegesis.impl.client.hands.HandsSession.join(station, server);
        return true;
    }

    /**
     * End of the game's block use: a later use packet is sent again. A use that never reached {@link #onUseBlock} and still
     * did something was taken by another mod in the loader's use-block event. When that mod only opens the block's menu from
     * there (Visual Workbench on 1.20.1 opens its crafting menu so and ends the event), a menu station's block would show
     * that menu's screen: the use is remembered, and the station opens when a menu it takes arrives ({@link #openClaimed}).
     * A mod that does something else with the click (a wrench, a glue) opens no such menu, and nothing happens here.
     */
    public static void afterUseBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit, InteractionResult result) {
        dropUsePacket = false;
        useOver = true;
        com.pockyl.diegesis.impl.client.motion.Motions.get().onUse(player, hand, hit, result, !useReachedStations);
        if (useReachedStations || usingForMenu || hand != InteractionHand.MAIN_HAND || result == null || !result.consumesAction()
                || StationRegistry.isEmpty()) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type == null || type.authority() != Authority.MENU) {
            return;
        }
        BlockPos main = mainBlock(player, type, pos, state);
        if (main == null || !mayUseWhileFocused(main)) {
            return;
        }
        if (!mayOpen(player, type, main, player.level().getBlockState(main), true)) {
            return;
        }
        com.pockyl.diegesis.impl.client.menu.MenuSession.get().claimed(type, main);
    }

    /**
     * The game's block use has returned, by whatever way. A loader whose use-block event ends the method from an injection of
     * its own (Fabric) passes no return of the game's then, so {@link #afterUseBlock} has not run for that use: it runs now.
     */
    public static void useReturned(LocalPlayer player, InteractionHand hand, BlockHitResult hit, InteractionResult result) {
        if (!useOver) {
            afterUseBlock(player, hand, hit, result);
        }
    }

    /**
     * The server answered a use another mod had taken with a menu {@code type}'s station takes: the station opens now, as it
     * would have at the click. Null when it cannot any more (the block changed, another station is in view).
     */
    public static ClientStation openClaimed(LocalPlayer player, StationType type, BlockPos pos) {
        BlockState state = player.level().getBlockState(pos);
        if (!type.matches(state) || !mayUseWhileFocused(pos) || !mayOpen(player, type, pos, state, true)) {
            return null;
        }
        ClientStation station = prepare(player, type, pos, state);
        FocusController.get().begin(station, true);
        return station;
    }

    /**
     * Whether the client keeps {@code packet} back: the use of a block that opened a station from the use-block event.
     * The game sends it once the event is over, whatever the event's result, from inside its own block prediction.
     */
    public static boolean dropsPacket(Packet<?> packet) {
        if (dropUsePacket && packet instanceof ServerboundUseItemOnPacket) {
            dropUsePacket = false;
            return true;
        }
        return false;
    }

    /** The main block of the station the block at {@code pos} is or belongs to (a multiblock's anchor); null for none. */
    public static BlockPos stationBlock(LocalPlayer player, BlockPos pos) {
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        return type == null ? null : mainBlock(player, type, pos, state);
    }

    /** The main block of the station whose block is at {@code pos}, or null when that part has no whole main block. */
    private static BlockPos mainBlock(LocalPlayer player, StationType type, BlockPos pos, BlockState state) {
        BlockPos main = type.anchor().resolve(player.level(), pos, state);
        if (main.equals(pos)) {
            return pos;
        }
        BlockState mainState = player.level().getBlockState(main);
        if (!type.matches(mainState) || !type.anchor().resolve(player.level(), main, mainState).equals(main)) {
            return null;
        }
        return main.immutable();
    }

    /** Whether a use may reach the station block at {@code pos} now: no station is in view, or it is that one flying back. */
    private static boolean mayUseWhileFocused(BlockPos pos) {
        FocusController focus = FocusController.get();
        return !focus.isActive() || focus.isExiting() && focus.station() != null && focus.station().pos().equals(pos);
    }

    /**
     * Whether the player may open {@code type}'s station at {@code pos} now: its condition, the reach from where they stand,
     * and a server that has the library (else the block keeps its vanilla behaviour).
     */
    public static boolean mayOpen(LocalPlayer player, StationType type, BlockPos pos, BlockState state) {
        return mayOpen(player, type, pos, state, false);
    }

    /**
     * {@code byUse}: the game has already let the player use the block from where they stand. A menu station then opens
     * whatever its reach: the game's reach is to the point of the block's face that was hit (and longer in creative), the
     * station's to the block's middle, and what the block would do instead is open its vanilla screen. So does, for tracked
     * hands, one with a display: it is worked from where the player stands, by pointing, and a screen of the block's own would
     * hang in the air before them. A block kept far from where it is seen opens none ({@link OpenReach#SAME_PLACE}).
     */
    private static boolean mayOpen(LocalPlayer player, StationType type, BlockPos pos, BlockState state, boolean byUse) {
        if (player.isSpectator() || com.pockyl.diegesis.api.station.StationTags.keepsStationsClosed(player)
                || com.pockyl.diegesis.api.station.StationTags.lightsBlock(player, state) || !opens(player, type, pos, state)) {
            return false;
        }
        boolean anyReach = byUse && (type.authority() == Authority.MENU || type.authority() == Authority.CLIENT
                && com.pockyl.diegesis.impl.client.hands.Hands.isActive() && com.pockyl.diegesis.impl.client.hands.HandScreens.hasDisplay(type));
        if (!OpenReach.opens(SubLevels.distanceSqr(player.level(), pos, player.getEyePosition()), type.reach(), anyReach)) {
            return false;
        }
        if (type.authority() == Authority.MENU) {
            if (com.pockyl.diegesis.impl.client.menu.MenuSession.get().answeredElsewhere(pos, state)) {
                // Another mod's menu answers this block: its use goes on as without the library.
                return false;
            }
            // Vanilla's rule: sneaking with anything in a hand uses the item, the block's menu never opens.
            return !(player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()));
        }
        return type.authority() != Authority.SERVER || ClientPlatform.INSTANCE.serverHasChannel() && ClientStations.get().serverHas(type);
    }

    /**
     * The station's own open condition. It runs on the use of a block, which the game does not guard, and reads other mods' blocks:
     * one that throws keeps the block's own use instead of crashing the game.
     */
    private static boolean opens(LocalPlayer player, StationType type, BlockPos pos, BlockState state) {
        try {
            return type.openCondition().test(player, pos, state);
        } catch (RuntimeException e) {
            if (FAILED_CONDITIONS.add(type.id())) {
                DiegesisMod.LOGGER.error("Open condition of station {} failed at {}", type.id(), pos, e);
            }
            return false;
        }
    }

    /** The client's station at {@code pos}, facing as it opens for the player, in the seat they would likely get. */
    private static ClientStation prepare(LocalPlayer player, StationType type, BlockPos pos, BlockState state) {
        return prepare(player, type, pos, state, null);
    }

    /**
     * As above; {@code left}: the station gone over from, or null. The next one is worked at from the same side: where the player
     * stands is beside a row, not in front of it, two blocks further on.
     */
    private static ClientStation prepare(LocalPlayer player, StationType type, BlockPos pos, BlockState state,
            @org.jetbrains.annotations.Nullable ClientStation left) {
        Vec3 from = SubLevels.toLevel(player.level(), pos, player.position(), true);
        Direction towardsPlayer = Direction.getApproximateNearest(from.x - pos.getX() - 0.5, 0.0, from.z - pos.getZ() - 0.5);
        if (!towardsPlayer.getAxis().isHorizontal()) {
            towardsPlayer = player.getDirection().getOpposite();
        }
        boolean sameSide = left != null && !left.isHeld() && left.entityFrame() == null && isOpen(player.level(), pos.relative(left.facing()));
        if (sameSide) {
            towardsPlayer = left.facing();
        }
        ClientStation station = ClientStations.get().getOrCreate(type, pos, type.orientation().resolve(state, towardsPlayer));
        float turn = 0.0F;
        double dx = player.getX() - pos.getX() - 0.5;
        double dz = player.getZ() - pos.getZ() - 0.5;
        if (type.orientation() == StationType.Orientation.PLAYER_FREE && sameSide) {
            turn = left.turn();
        } else if (type.orientation() == StationType.Orientation.PLAYER_FREE && dx * dx + dz * dz > 1.0e-4) {
            // The scene's front at the player's own angle round the block: past the nearest side by at most an eighth.
            float exact = (float) Math.toDegrees(Math.atan2(dx, -dz));
            turn = net.minecraft.util.Mth.wrapDegrees(exact - ClientStation.yaw(station.facing()));
        }
        station.setTurn(turn);
        // Fly towards the likely seat at once; the server's answer settles it.
        station.setSeat(type.nearestSeat(pos, station.facing(), from, seat -> true).map(seat -> seat.id()).orElse(null));
        return station;
    }

    /** No full block in the way of a player working from {@code cell}. */
    private static boolean isOpen(net.minecraft.world.level.Level level, BlockPos cell) {
        return !level.getBlockState(cell).isCollisionShapeFullBlock(level, cell);
    }

    /**
     * Goes over from the station worked at to the one at {@code pos} without leaving: the camera flies from one to the other
     * over {@code seconds}. False when that station cannot be opened now.
     */
    public static boolean goOver(BlockPos pos, float seconds) {
        LocalPlayer player = Minecraft.getInstance().player;
        FocusController focus = FocusController.get();
        if (player == null || !focus.isInteractive() && !focus.isGoingOver() || !focus.canGoOver()) {
            return false;
        }
        BlockState state = player.level().getBlockState(pos);
        StationType type = StationRegistry.find(state).orElse(null);
        if (type == null || !type.anchor().resolve(player.level(), pos, state).equals(pos) || !mayOpen(player, type, pos, state)
                || !joinsNeighbors(focus.station().type(), type)) {
            return false;
        }
        boolean server = type.authority() == Authority.SERVER;
        boolean menu = type.authority() == Authority.MENU;
        Authority leftAuthority = focus.station().type().authority();
        if (leftAuthority == Authority.SERVER && !server) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Close());
        }
        if (leftAuthority == Authority.MENU) {
            // Its menu closes on the server before the next use arrives there: a crafting grid gives its items back as on leaving.
            MenuSession.get().leave(focus.station());
        }
        ClientStation station = prepare(player, type, pos, state, focus.station());
        if (server) {
            // The server ends the use of the station left as it opens this one.
            ClientPlatform.INSTANCE.sendToServer(new Packets.Open(pos, station.facing()));
        }
        if (menu) {
            // A use of its own, as vanilla sends it, once no earlier use is still unanswered.
            MenuSession.get().useNext(station, () -> useForMenu(player, pos));
        }
        focus.goOver(station, server || menu, seconds);
        return true;
    }

    /**
     * Sends the use of a menu station's block the player goes over to, as a right click on its face towards them would, past
     * {@link #onUseBlock}: the station is already taken, only its menu is wanted.
     */
    private static void useForMenu(LocalPlayer player, BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode == null || minecraft.player != player) {
            return;
        }
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 center = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        Direction face = Direction.getApproximateNearest(eye.x - center.x, eye.y - center.y, eye.z - center.z);
        net.minecraft.world.phys.Vec3 at = center.add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        usingForMenu = true;
        try {
            minecraft.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(at, face, pos, false));
        } finally {
            usingForMenu = false;
        }
    }

    /**
     * Whether the player may go over between stations of these types. A menu station takes part with stations of every kind:
     * its menu is closed on leaving and a use of its own opens the next one's.
     */
    public static boolean joinsNeighbors(StationType from, StationType to) {
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Held stations
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Head of the game's item use (a right click in the air, or on a block that did nothing with the item), before anything is
     * sent: a held station's item opens its scene. Returns {@link InteractionResult#CONSUME} to stop the use there (the item's own
     * use does not run and no packet goes out), or null to let it go on.
     */
    public static InteractionResult onUseItem(LocalPlayer player, InteractionHand hand) {
        if (!StationRegistry.hasHeld()) {
            return null;
        }
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.takesUse()) {
            return InteractionResult.CONSUME;
        }
        net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
        StationType type = StationRegistry.findHeld(stack).orElse(null);
        if (type == null || !mayOpenHeld(player, type, hand, stack, false)) {
            return null;
        }
        if (FocusController.get().isActive()) {
            // The camera is still on its way back from a station: this use waits, as a block's does.
            return InteractionResult.CONSUME;
        }
        return openHeld(player, type, hand, false) ? InteractionResult.CONSUME : null;
    }

    /**
     * Opens the held station of the stack in {@code hand}, as a use would ({@code DiegesisClient.openHeld}); {@code offered}: the
     * server asked for it, so the station's open condition is not asked again. False when nothing opened.
     */
    public static boolean openHeld(LocalPlayer player, InteractionHand hand, boolean offered) {
        net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
        StationType type = StationRegistry.findHeld(stack).orElse(null);
        return type != null && !FocusController.get().isActive() && com.pockyl.diegesis.impl.client.hands.HandsSession.heldStation() == null
                && mayOpenHeld(player, type, hand, stack, offered)
                && openHeld(player, type, hand, false);
    }

    /**
     * As {@link #openHeld}, by a gesture that is no use of the item ({@code DiegesisClient.openHeldByGesture}): with the player
     * sneaking or not, whichever the station's open condition lets through. The server asks the same condition of a gesture; one
     * that does not know gestures is told the sneaking for that one message, as the game tells it.
     */
    public static boolean openHeldByGesture(LocalPlayer player, InteractionHand hand) {
        if (openHeld(player, hand, false)) {
            return true;
        }
        if (FocusController.get().isActive() || com.pockyl.diegesis.impl.client.hands.HandsSession.heldStation() != null) {
            return false;
        }
        net.minecraft.world.entity.player.Input keys = player.input.keyPresses;
        net.minecraft.world.entity.player.Input turned = new net.minecraft.world.entity.player.Input(keys.forward(), keys.backward(), keys.left(),
                keys.right(), keys.jump(), !keys.shift(), keys.sprint());
        player.input.keyPresses = turned;
        try {
            net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
            StationType type = StationRegistry.findHeld(stack).orElse(null);
            if (type == null || !mayOpenHeld(player, type, hand, stack, false)) {
                return false;
            }
            if (type.authority() != Authority.SERVER || ClientStations.get().serverHasFeature(Packets.FEATURE_ON_HAND)) {
                return openHeld(player, type, hand, true);
            }
            if (player.isPassenger()) {
                // A tick of the server between the messages would put them off their boat.
                return false;
            }
            tellKeys(player, turned);
            boolean opened = openHeld(player, type, hand, false);
            tellKeys(player, keys);
            return opened;
        } finally {
            player.input.keyPresses = keys;
        }
    }

    private static void tellKeys(LocalPlayer player, net.minecraft.world.entity.player.Input keys) {
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(keys));
    }

    private static boolean mayOpenHeld(LocalPlayer player, StationType type, InteractionHand hand, net.minecraft.world.item.ItemStack stack,
            boolean offered) {
        if (player.isSpectator() || type.authority() == Authority.MENU) {
            return false;
        }
        if (!offered) {
            try {
                if (!type.heldOpenCondition().test(player, hand, stack)) {
                    return false;
                }
            } catch (RuntimeException e) {
                if (FAILED_CONDITIONS.add(type.id())) {
                    DiegesisMod.LOGGER.error("Open condition of held station {} failed", type.id(), e);
                }
                return false;
            }
        }
        return type.authority() != Authority.SERVER || ClientPlatform.INSTANCE.serverHasChannel() && ClientStations.get().serverHas(type);
    }

    /**
     * Places the held scene in front of the player's face (the camera rig's position at the eyes, turned to the player's look) in
     * a cell no other station uses, and flies in; a server station asks the server at once. With tracked hands nothing flies: the
     * scene lies on the hand that holds the item, or hangs there, and the other hand works it. False when the scene is missing or
     * no cell is free. {@code gesture}: opened by a gesture and not by a use, for a server that knows the difference.
     */
    private static boolean openHeld(LocalPlayer player, StationType type, InteractionHand hand, boolean gesture) {
        com.pockyl.diegesis.api.scene.SceneDefinition scene = com.pockyl.diegesis.impl.client.scene.SceneLibrary.INSTANCE.scene(type.scene());
        if (scene == null) {
            DiegesisMod.LOGGER.warn("Held station {} has no scene {}", type.id(), type.scene());
            return false;
        }
        com.pockyl.diegesis.api.scene.CameraRig rig = scene.camera().forHeld();
        boolean byHand = com.pockyl.diegesis.impl.client.hands.Hands.isActive();
        // With tracked hands the scene hangs before the eyes too: before the headset, as the player's own turn follows a hand there.
        com.pockyl.diegesis.impl.client.vr.VrSupport.Head head = byHand ? com.pockyl.diegesis.impl.client.hands.Hands.head() : null;
        net.minecraft.world.phys.Vec3 eye = head == null ? player.getEyePosition() : head.position();
        float yaw = net.minecraft.util.Mth.wrapDegrees(head == null ? player.getYRot()
                : com.pockyl.diegesis.impl.HeldFrame.yawOf(head.forward(), head.up()));
        com.pockyl.diegesis.impl.HeldFrame frame = com.pockyl.diegesis.impl.HeldFrame.placing(player.getId(), hand, eye,
                yaw, new org.joml.Vector3f(rig.position()), BlockPos.ZERO);
        BlockPos middle = BlockPos.containing(frame.toWorld(BlockPos.ZERO, new org.joml.Vector3f(rig.target())));
        BlockPos key = freeCell(player, middle);
        if (key == null) {
            return false;
        }
        frame = frame.rekeyed(BlockPos.ZERO, key);
        boolean server = type.authority() == Authority.SERVER;
        if (byHand) {
            // Tracked hands: the camera stays in the head, nothing leaves the hand. Everything open is left first, so that the
            // server hears the leaving before the coming.
            com.pockyl.diegesis.impl.client.hands.HandsSession.leaveForHeld(hand);
            ClientStation station = ClientStations.get().getOrCreateHeld(type, key, frame);
            boolean rides = station.mountOnHand();
            if (server) {
                ClientPlatform.INSTANCE.sendToServer(ClientStations.get().serverHasFeature(Packets.FEATURE_ON_HAND)
                        ? new Packets.OpenOnHand(key, frame, rides, gesture) : new Packets.OpenHeld(key, frame));
            }
            com.pockyl.diegesis.impl.client.hands.HandsSession.begin(station, server);
            return true;
        }
        ClientStation station = ClientStations.get().getOrCreateHeld(type, key, frame);
        station.followHolder(player);
        if (server) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.OpenHeld(key, frame));
        }
        FocusController.get().begin(station, server);
        return true;
    }

    /** The cell nearest {@code middle} that keys no station of this client and holds no station block: the held station's key. */
    private static BlockPos freeCell(LocalPlayer player, BlockPos middle) {
        BlockPos[] tries = {middle, middle.above(), middle.below(), middle.north(), middle.south(), middle.east(), middle.west(),
                middle.above(2)};
        for (BlockPos cell : tries) {
            if (ClientStations.get().at(cell) == null && StationRegistry.find(player.level().getBlockState(cell)).isEmpty()) {
                return cell;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Entity stations
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Head of the game's entity use (a right click on an entity), before the loader's entity-use event and before anything is
     * sent: the first entity station that takes the entity and whose condition lets this use through opens. Returns
     * {@link InteractionResult#CONSUME} to stop the use there (the entity's own use does not happen and no packet goes out), or
     * null to let it go on.
     */
    public static InteractionResult onInteractEntity(LocalPlayer player, InteractionHand hand, net.minecraft.world.entity.Entity entity) {
        if (com.pockyl.diegesis.impl.client.hands.HandsSession.takesUse()) {
            return InteractionResult.CONSUME;
        }
        if (!StationRegistry.hasEntity() || hand != InteractionHand.MAIN_HAND || player.isSpectator() || entity == null
                || com.pockyl.diegesis.impl.client.entity.EntityUse.isUsing()) {
            return null;
        }
        StationType type = StationRegistry.findEntity(player, entity, (failed, e) -> {
            if (FAILED_CONDITIONS.add(failed.id())) {
                DiegesisMod.LOGGER.error("Open condition of entity station {} failed", failed.id(), e);
            }
        }).orElse(null);
        if (type == null || !mayOpenEntity(type)) {
            return null;
        }
        if (FocusController.get().isActive()) {
            // The camera is still on its way back from a station: this use waits, as a block's does.
            return InteractionResult.CONSUME;
        }
        return openEntity(player, entity, type) ? InteractionResult.CONSUME : null;
    }

    /**
     * Opens the entity station {@code typeId} at {@code entity} because the server asked ({@code Diegesis.openEntity}): its
     * condition is not asked again. False when nothing opened.
     */
    public static boolean openEntity(LocalPlayer player, net.minecraft.world.entity.Entity entity, Identifier typeId) {
        StationType type = StationRegistry.byId(typeId).orElse(null);
        return entity != null && type != null && type.matchesEntity(entity) && !FocusController.get().isActive() && mayOpenEntity(type)
                && openEntity(player, entity, type);
    }

    /**
     * Whether an entity station of {@code type} may open on this client: not with tracked hands (the camera stays in the head
     * there, entity stations wait for their own way), and a server station only on a server that has it and entity stations.
     */
    private static boolean mayOpenEntity(StationType type) {
        if (type.authority() == Authority.MENU || com.pockyl.diegesis.impl.client.hands.Hands.isActive()) {
            return false;
        }
        return type.authority() != Authority.SERVER || ClientPlatform.INSTANCE.serverHasChannel() && ClientStations.get().serverHas(type)
                && ClientStations.get().serverHasFeature(Packets.FEATURE_ENTITY);
    }

    /**
     * Places the entity's scene where it stands, keyed at its cell (or the nearest free one; the one its station already has when
     * another player works there), and flies in; a server station asks the server at once. False when out of reach, when the
     * entity has another station open, or when no cell is free.
     */
    private static boolean openEntity(LocalPlayer player, net.minecraft.world.entity.Entity entity, StationType type) {
        return openEntityStation(player, entity, type) != null;
    }

    /**
     * The server opened the inventory of {@code entity}, an animal the player rides or used with shift: the first station over a
     * mount's inventory that takes it opens round the animal, its camera flying in, and is returned; the menu is the caller's to
     * take. Null when none takes it, the camera is still busy with another station, or it is out of reach: vanilla's screen then.
     */
    public static ClientStation openMount(LocalPlayer player, net.minecraft.world.entity.Entity entity) {
        if (!StationRegistry.hasEntity() || entity == null || player.isSpectator() || FocusController.get().isActive()) {
            return null;
        }
        StationType type = StationRegistry.findMount(player, entity, (failed, e) -> {
            if (FAILED_CONDITIONS.add(failed.id())) {
                DiegesisMod.LOGGER.error("Open condition of entity station {} failed", failed.id(), e);
            }
        }).orElse(null);
        if (type == null) {
            return null;
        }
        if (com.pockyl.diegesis.impl.client.hands.Hands.isActive()) {
            // Tracked hands: the station opens round the animal where it stands, the camera stays in the head; the hands work
            // there as at a block's station.
            ClientStation station = placeEntityStation(player, entity, type);
            if (station != null) {
                com.pockyl.diegesis.impl.client.hands.HandsSession.begin(station, true);
            }
            return station;
        }
        return openEntityStation(player, entity, type);
    }

    /** How far round an animal's box a tracked hand that shuts takes hold of it. */
    private static final double HAND_ON_ANIMAL = 0.1;

    /**
     * The animal a tracked hand at {@code hand} takes hold of whose inventory a mount station opens over: one of a kind a
     * station takes ({@code matchesEntity}; its open condition is asked once the menu is there), not the player's own ride,
     * nobody else's, and one whose sneak-use the game answers with its inventory (a horse untamed would be mounted). Null
     * for none.
     */
    public static net.minecraft.world.entity.Entity mountAtHand(LocalPlayer player, net.minecraft.world.phys.Vec3 hand) {
        if (!StationRegistry.hasEntity() || player.isSpectator() || FocusController.get().isActive()) {
            return null;
        }
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(hand, hand).inflate(HAND_ON_ANIMAL);
        for (net.minecraft.world.entity.Entity entity : player.level().getEntities(player, around,
                candidate -> candidate instanceof net.minecraft.world.entity.HasCustomInventoryScreen)) {
            if (entity == player.getVehicle() || entity.isVehicle() || !entity.getBoundingBox().inflate(HAND_ON_ANIMAL).contains(hand)
                    || entity instanceof net.minecraft.world.entity.animal.equine.AbstractHorse horse && (!horse.isTamed() || horse.isBaby())
                    || ClientStations.get().atEntity(entity.getId()) != null && ClientStations.get().atEntity(entity.getId()).isInSession()
                    || entity.getBoundingBox().distanceToSqr(player.getEyePosition()) > MOUNT_BY_HAND_REACH * MOUNT_BY_HAND_REACH) {
                continue;
            }
            if (StationRegistry.hasMount(entity)) {
                return entity;
            }
        }
        return null;
    }

    /** How far from the eyes the box of an animal a hand takes hold of may be: the game's reach for a use. */
    private static final double MOUNT_BY_HAND_REACH = 3.0;

    /**
     * A tracked hand took hold of {@code entity} ({@link #mountAtHand}): the game's sneak-use goes to the server as vanilla sends
     * it, which opens the animal's inventory, and its menu opens the station ({@link #openMount}). The server keeps the sneak
     * of an interaction until the next one: unless the player crouches, it is let go at once.
     */
    public static void openMountByHand(LocalPlayer player, net.minecraft.world.entity.Entity entity) {
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundInteractPacket(entity.getId(),
                net.minecraft.world.InteractionHand.MAIN_HAND, entity.getBoundingBox().getCenter().subtract(entity.position()), true));
        if (!player.isShiftKeyDown()) {
            // The sneak comes back with the player's own keys as they are.
            player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(player.input.keyPresses));
        }
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
    }

    private static ClientStation openEntityStation(LocalPlayer player, net.minecraft.world.entity.Entity entity, StationType type) {
        ClientStation station = placeEntityStation(player, entity, type);
        if (station != null) {
            FocusController.get().begin(station, type.authority() == Authority.SERVER);
        }
        return station;
    }

    /**
     * Places the entity's scene where it stands ({@link #openEntity}) without flying in; a server station asks the server at
     * once. Null when out of reach, when the entity has another station open, or when no cell is free.
     */
    private static ClientStation placeEntityStation(LocalPlayer player, net.minecraft.world.entity.Entity entity, StationType type) {
        if (player.getEyePosition().distanceToSqr(entity.getBoundingBox().getCenter()) > type.reach() * type.reach()) {
            return null;
        }
        if (com.pockyl.diegesis.impl.client.scene.SceneLibrary.INSTANCE.scene(type.scene()) == null) {
            DiegesisMod.LOGGER.warn("Entity station {} has no scene {}", type.id(), type.scene());
            return null;
        }
        ClientStation open = ClientStations.get().atEntity(entity.getId());
        BlockPos key;
        com.pockyl.diegesis.impl.EntityFrame frame;
        if (open != null && open.isInSession()) {
            if (open.type() != type) {
                return null;
            }
            key = open.pos();
            frame = open.entityFrame();
        } else {
            key = freeCell(player, com.pockyl.diegesis.impl.EntityFrame.cellOf(entity));
            if (key == null) {
                return null;
            }
            frame = com.pockyl.diegesis.impl.EntityFrame.of(entity, key);
        }
        ClientStation station = ClientStations.get().getOrCreateEntity(type, key, frame);
        boolean server = type.authority() == Authority.SERVER;
        if (server) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.OpenEntity(key, type.id(), entity.getId()));
        }
        return station;
    }

    /** Whether the camera is taken over this frame; the camera hook asks first. */
    public static boolean isCameraActive() {
        return FocusController.get().isActive() && Minecraft.getInstance().player != null;
    }
}
