package com.pockyl.diegesis.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.scene.CameraBackdrop;
import com.pockyl.diegesis.api.scene.CameraOrbit;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.OnHand;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.state.HeldStations;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.HeldFrame;
import com.pockyl.diegesis.impl.HeldTrail;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.action.StationAction.ClickKind;
import com.pockyl.diegesis.impl.action.StationAction.Target;
import com.pockyl.diegesis.impl.book.BookMath;
import com.pockyl.diegesis.impl.client.hands.HandRide;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.server.StationManager;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Held stations (bound to items): opening from the hand, the state on the stack, the stack locked while open, the ends of a
 * session, the open condition, slots that are the item's own and the scene's {@code held} visual.
 */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HeldGameTests {
    private static final String PARTS = "parts";
    private static final String BENCH = "bench";
    private static final String TURN = "turn";
    /** Where the held rig puts the eyes, in station pixels. */
    private static final Vector3f EYES = new Vector3f(CameraRig.HELD.position());

    private static StationType rod;

    private HeldGameTests() {
    }

    /** A held station on carrots on a stick: two kept part slots, one session slot, a turning control and a custom action. */
    static synchronized StationType rod() {
        if (rod == null) {
            rod = Diegesis.station(DiegesisMod.id("test_held_rod"))
                    .heldItems(Items.CARROT_ON_A_STICK)
                    .schema(StationSchema.builder()
                            .slots(PARTS, 2, SlotRules.DEFAULT.kept())
                            .slots(BENCH, 1)
                            .control(TURN, ControlSpec.range(-180.0F, 180.0F, 0.0F))
                            .build())
                    .logic(station -> new StationLogic() {
                        @Override
                        public void onCustomAction(StationContext context, net.minecraft.world.entity.player.Player player, String action,
                                net.minecraft.nbt.CompoundTag data) {
                            if (action.equals("wind")) {
                                net.minecraft.nbt.CompoundTag own = context.state().data();
                                own.putInt("wound", own.getInt("wound") + 1);
                                context.state().setData(own);
                            }
                        }
                    })
                    .register();
        }
        return rod;
    }

    @GameTest(template = "empty")
    public static void aHeldStationKeepsItsStateOnTheStack(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.CARROT_ON_A_STICK);
        player.getInventory().setItem(0, held);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 3));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player);
        StationContext station = Diegesis.activeStation(helper.getLevel(), key).orElseThrow();
        check(helper, station.heldHand().orElse(null) == InteractionHand.MAIN_HAND && station.heldStack() == held, "the rod is the station");
        check(helper, station.blockEntity() == null, "no block entity at a held station");
        // String onto the rod, through the server as a client sends it.
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(1), 0, ClickKind.PICKUP)));
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Station(SlotRef.of(PARTS, 0)), 0, ClickKind.PICKUP)));
        manager.handle(player, new Packets.Action(key, new StationAction.SetControl(TURN, 40.0F)));
        manager.handle(player, new Packets.Action(key, new StationAction.Custom("wind", new net.minecraft.nbt.CompoundTag())));
        StationState onStack = HeldStations.state(held, rod(), helper.getLevel().registryAccess());
        check(helper, onStack.getItem(SlotRef.of(PARTS, 0)).is(Items.STRING) && onStack.getItem(SlotRef.of(PARTS, 0)).getCount() == 3,
                "the string is on the stack at once");
        check(helper, onStack.getControl(TURN) == 40.0F && onStack.data().getInt("wound") == 1,
                "controls and data too: " + held.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
        manager.close(player, false);
        check(helper, Diegesis.activeStation(helper.getLevel(), key).isEmpty() && player.getInventory().getItem(0) == held,
                "closed, the rod still in the hand");
        // Opened again, the rod still has its string.
        key = open(helper, manager, player);
        station = Diegesis.activeStation(helper.getLevel(), key).orElseThrow();
        check(helper, station.state().getItem(SlotRef.of(PARTS, 0)).is(Items.STRING), "read back from the stack");
        manager.close(player, false);
        // A copy of the stack (a chest, another player) carries it along.
        check(helper, HeldStations.state(held.copy(), rod(), helper.getLevel().registryAccess()).getItem(SlotRef.of(PARTS, 0)).getCount() == 3, "the item carries it");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theHeldStackCannotBeTakenWhileOpen(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.CARROT_ON_A_STICK);
        player.getInventory().setItem(0, held);
        player.getInventory().setItem(2, new ItemStack(Items.CARROT_ON_A_STICK));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player);
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(0), 0, ClickKind.PICKUP)));
        check(helper, player.inventoryMenu.getCarried().isEmpty() && player.getInventory().getItem(0) == held, "its slot does not give it");
        // Nor can a gather on a double click or a stack from elsewhere go there.
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(2), 0, ClickKind.PICKUP)));
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(0), 0, ClickKind.PICKUP)));
        check(helper, player.getInventory().getItem(0) == held && player.inventoryMenu.getCarried().is(Items.CARROT_ON_A_STICK),
                "no swap onto the held slot");
        check(helper, manager.lockedSlot(player) == 0, "slot 0 is locked");
        manager.close(player, false);
        check(helper, player.inventoryMenu.getCarried().isEmpty() && count(player, Items.CARROT_ON_A_STICK) == 2, "both rods kept");
        check(helper, manager.lockedSlot(player) == -1, "nothing locked once closed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sessionItemsComeBackFromAHeldStation(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.CARROT_ON_A_STICK);
        player.getInventory().setItem(0, held);
        player.getInventory().setItem(3, new ItemStack(Items.COD, 2));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player);
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(3), 0, ClickKind.PICKUP)));
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Station(SlotRef.of(BENCH, 0)), 0, ClickKind.PICKUP)));
        check(helper, count(player, Items.COD) == 0, "the fish is on the bench");
        manager.close(player, false);
        check(helper, count(player, Items.COD) == 2, "back in the inventory");
        check(helper, HeldStations.state(held, rod(), helper.getLevel().registryAccess()).getItem(SlotRef.of(BENCH, 0)).isEmpty(), "nothing of it left on the stack");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHeldStationEndsWhenTheStackLeavesTheHand(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.CARROT_ON_A_STICK);
        player.getInventory().setItem(0, held);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player);
        // Another mod swaps in a rod that looks the same: it must not get this one's state.
        player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        manager.tick();
        check(helper, Diegesis.activeStation(helper.getLevel(), key).isEmpty(), "ended when the stack was swapped");
        player.getInventory().setItem(0, held);
        // One that tracked hands hung in the air stays there, and is left by going away from it.
        key = cellFor(player);
        check(helper, manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frameFor(player, key, Vec3.ZERO), false, false),
                "hung in the air");
        Vec3 away = player.position().add(3.0, 0.0, 0.0);
        player.teleportTo(away.x, away.y, away.z);
        manager.tick();
        check(helper, Diegesis.activeStation(helper.getLevel(), key).isEmpty(), "ended when pushed away");
        helper.succeed();
    }

    /** Blocks a tick, as the game moves a player: opened on the move, a held station stays open and works. */
    @GameTest(template = "empty")
    public static void aHeldStationStaysOpenOnTheMove(GameTestHelper helper) {
        rod();
        Map<String, Vec3> ways = Map.of(
                "walking", new Vec3(0.216, 0.0, 0.0),
                "sprinting", new Vec3(0.281, 0.0, 0.0),
                "falling", new Vec3(0.0, -3.9, 0.0),
                "flying in creative", new Vec3(1.09, 0.0, 0.0),
                "gliding with a rocket", new Vec3(1.6, -0.4, 0.0));
        ways.forEach((way, step) -> {
            ServerPlayer player = standingPlayer(helper);
            staysOpen(helper, player, way, Vec3.ZERO, () -> player.setPos(player.position().add(step)));
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aHeldStationOpensInAVehicle(GameTestHelper helper) {
        rod();
        for (EntityType<?> type : List.of(EntityType.BOAT, EntityType.MINECART, EntityType.HORSE)) {
            ServerPlayer player = standingPlayer(helper);
            Entity vehicle = type.create(helper.getLevel());
            vehicle.setPos(player.position());
            check(helper, player.startRiding(vehicle, true), "sits in " + vehicle);
            // The rider's own client has the vehicle where the server had it some ticks ago.
            check(helper, !tryOpen(helper, StationManager.get(helper.getLevel().getServer()), withRod(player), new Vec3(-40.0, 0.0, 0.0)),
                    "not a scene out of all reach of " + vehicle);
            staysOpen(helper, player, "riding " + vehicle, new Vec3(-4.0, 0.0, 0.0), () -> {
                vehicle.setPos(vehicle.position().add(0.7, 0.0, 0.0));
                vehicle.positionRider(player);
            });
            player.stopRiding();
        }
        helper.succeed();
    }

    private static ServerPlayer withRod(ServerPlayer player) {
        player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        return player;
    }

    /** Opens the rod on the way, goes on for a second, works at it there; with another stack in the hand it ends as ever. */
    private static void staysOpen(GameTestHelper helper, ServerPlayer player, String way, Vec3 lag, Runnable move) {
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        ItemStack held = withRod(player).getInventory().getItem(0);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 3));
        move.run();
        BlockPos key = cellFor(player);
        check(helper, tryOpen(helper, manager, player, lag), "opened " + way);
        for (int i = 0; i < 20; i++) {
            move.run();
            manager.tick();
            check(helper, manager.lockedSlot(player) == 0, "still open " + way + ", tick " + i);
        }
        click(manager, player, key, new Target.Inventory(1));
        click(manager, player, key, new Target.Station(SlotRef.of(PARTS, 0)));
        check(helper, HeldStations.state(held, rod(), helper.getLevel().registryAccess()).getItem(SlotRef.of(PARTS, 0)).is(Items.STRING),
                "works " + way);
        player.getInventory().setItem(0, held.copy());
        manager.tick();
        check(helper, manager.lockedSlot(player) == -1, "ended " + way + " with a copy of the stack in the hand");
    }

    /** Carried far from its key, a scene keeps its place before the eyes to a hundredth of a pixel, and glides for the others. */
    @GameTest(template = "empty")
    public static void aCarriedSceneStaysBeforeTheEyes(GameTestHelper helper) {
        BlockPos key = new BlockPos(100, 64, -200);
        Vec3 eye = new Vec3(100.3, 65.6, -199.2);
        HeldFrame frame = HeldFrame.placing(1, InteractionHand.MAIN_HAND, eye, 37.0F, new Vector3f(EYES), key);
        Vec3 moved = new Vec3(54321.37, 80.21, -12345.67);
        BlockPos near = BlockPos.containing(eye.add(moved));
        Vector3f point = frame.stationToBlock(key, moved, near, new Matrix4f()).transformPosition(new Vector3f(EYES));
        Vec3 seen = new Vec3((double) near.getX() + point.x, (double) near.getY() + point.y, (double) near.getZ() + point.z);
        check(helper, seen.distanceTo(eye.add(moved)) < 1.0e-2 / 16.0, "the eyes' point is at the eyes: " + seen);
        Vec3 step = new Vec3(3.0, 1.0, 0.0);
        check(helper, frame.moved(step).toWorld(key, new Vector3f(EYES)).distanceTo(eye.add(step)) < 1.0e-3, "and so for the others");
        HeldTrail trail = new HeldTrail();
        trail.towards(step);
        check(helper, trail.at(1.0F).equals(Vec3.ZERO), "no jump");
        trail.tick();
        check(helper, trail.at(0.0F).equals(Vec3.ZERO) && trail.at(1.0F).distanceTo(step.scale(1.0 / 3.0)) < 1.0e-6, "a third of the way");
        trail.tick();
        trail.tick();
        check(helper, trail.at(1.0F).distanceTo(step) < 1.0e-6, "there after three ticks");
        trail.towards(new Vec3(500.0, 0.0, 0.0));
        check(helper, trail.at(0.0F).x == 500.0, "far off it is there at once");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSceneOnTheHandGoesWithItsHolder(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.CARROT_ON_A_STICK);
        player.getInventory().setItem(0, held);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 3));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = cellFor(player);
        HeldFrame frame = frameFor(player, key, Vec3.ZERO);
        check(helper, !manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key,
                new HeldFrame(frame.holder(), frame.hand(), frame.x(), frame.y(), frame.z() + 8.0F, frame.yaw()), true, false),
                "opened no farther from the face than any other");
        check(helper, manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frame, true, false), "opened on the hand");
        // A walk far over what ends one hung in the air, and the work goes on there.
        Vec3 before = player.position();
        player.teleportTo(before.x + 5.0, before.y, before.z);
        manager.tick();
        StationContext station = Diegesis.activeStation(helper.getLevel(), key).orElse(null);
        check(helper, station != null, "still open 5 blocks on");
        click(manager, player, key, new Target.Inventory(1));
        click(manager, player, key, new Target.Station(SlotRef.of(PARTS, 0)));
        check(helper, HeldStations.state(held, rod(), helper.getLevel().registryAccess()).getItem(SlotRef.of(PARTS, 0)).is(Items.STRING), "a part goes onto it there");
        // Its own slot stays shut, as at any held station.
        click(manager, player, key, new Target.Inventory(0));
        check(helper, manager.lockedSlot(player) == 0 && player.getInventory().getItem(0) == held
                && player.inventoryMenu.getCarried().isEmpty(), "the rod's slot does not give it");
        // The stack must stay in the hand all the same.
        player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        manager.tick();
        check(helper, Diegesis.activeStation(helper.getLevel(), key).isEmpty() && manager.lockedSlot(player) == -1,
                "ended with another stack in the hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCellOfASceneCarriedOffIsFree(GameTestHelper helper) {
        rod();
        ServerPlayer walker = standingPlayer(helper);
        ServerPlayer other = standingPlayer(helper);
        for (ServerPlayer player : new ServerPlayer[]{walker, other}) {
            player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        }
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = cellFor(walker);
        check(helper, manager.openHeldWithoutChannelCheck(walker, InteractionHand.MAIN_HAND, key, frameFor(walker, key, Vec3.ZERO), true, false),
                "opened on the hand");
        check(helper, !tryOpen(helper, manager, other, Vec3.ZERO), "its cell is taken while its holder stands there");
        walker.teleportTo(walker.getX() + 5.0, walker.getY(), walker.getZ());
        manager.tick();
        check(helper, manager.lockedSlot(walker) == 0, "open on the hand that carried it off");
        check(helper, tryOpen(helper, manager, other, Vec3.ZERO), "the cell it left is another player's to open in");
        check(helper, manager.lockedSlot(walker) == -1 && manager.lockedSlot(other) == 0, "and the first scene is closed");
        manager.close(other, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aGestureOpensWhatASneakingUseDoes(GameTestHelper helper) {
        Diegesis.station(DiegesisMod.id("test_held_sneak")).heldItems(Items.FLINT_AND_STEEL)
                .openWhenHeld((player, hand, stack) -> player.isShiftKeyDown() && !stack.isDamaged()).register();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.FLINT_AND_STEEL);
        player.getInventory().setItem(0, held);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = cellFor(player);
        HeldFrame frame = frameFor(player, key, Vec3.ZERO);
        check(helper, !manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frame, true, false), "no use without sneaking");
        held.setDamageValue(1);
        check(helper, !manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frame, true, true),
                "whatever else the condition asks holds for a gesture");
        held.setDamageValue(0);
        check(helper, manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frame, true, true) && !player.isShiftKeyDown(),
                "the gesture opens it, and nobody sneaks after");
        manager.close(player, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theOnHandOptionParses(GameTestHelper helper) {
        OnHand plain = parse(OnHand.CODEC, "{}").result().orElseThrow();
        check(helper, plain.size() == 1.0F && plain.ease() == 0.0F && near(plain.matrix().transformPosition(new Vector3f(8.0F, 8.0F, 8.0F)), 0, 0, 0),
                "the middle of the scene in the palm, life-size, rigid");
        OnHand own = parse(OnHand.CODEC, "{\"at\": [8, 2, 4], \"rotation\": [0, 90, 0], \"size\": 0.5, \"ease\": 0.1}").result().orElseThrow();
        Vector3f nose = own.matrix().transformPosition(new Vector3f(8.0F, 2.0F, 4.0F - 16.0F));
        check(helper, near(own.matrix().transformPosition(new Vector3f(8.0F, 2.0F, 4.0F)), 0, 0, 0) && near(nose, -0.5F, 0, 0),
                "its point in the palm, a block of it half as long and turned a quarter to the left: " + nose);
        check(helper, parse(OnHand.CODEC, "{\"size\": 0}").error().isPresent() && parse(OnHand.CODEC, "{\"ease\": -1}").error().isPresent()
                && parse(OnHand.CODEC, "{\"turn\": [0, 0, 0]}").error().isPresent(), "bounds and names are checked");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSceneRidesOnTheHand(GameTestHelper helper) {
        BlockPos key = new BlockPos(100, 64, -30);
        OnHand option = OnHand.of(new Vector3f(8.0F, 4.0F, 8.0F), new Vector3f(), 1.0F, 0.0F);
        HandRide.Room room = new HandRide.Room(new Vec3(100.0, 64.0, -30.0), new Quaternionf());
        HandRide ride = new HandRide();
        // The hand points east, tipped 30 degrees up: what lies north in the scene goes that way.
        Quaternionf hand = new Quaternionf().rotationYXZ((float) Math.toRadians(-90.0), (float) Math.toRadians(30.0), 0.0F);
        Vec3 palm = new Vec3(101.5, 65.25, -29.5);
        ride.settle(palm, hand, room, option, 1.0F, 0.0F);
        Matrix4f toKey = ride.stationToKey(key, new Matrix4f());
        check(helper, near(toKey.transformPosition(new Vector3f(8.0F, 4.0F, 8.0F)), 1.5F, 1.25F, 0.5F), "the point lies in the palm");
        Vector3f ahead = toKey.transformPosition(new Vector3f(8.0F, 4.0F, -8.0F));
        check(helper, near(ahead, 1.5F + 0.8660F, 1.25F + 0.5F, 0.5F), "its north along the hand: " + ahead);
        // In that tilted scene the hand itself is not turned; another hand is by as much as the two differ, in the scene's axes.
        check(helper, sameTurn(HandRide.turnIn(toKey, hand), new Quaternionf()), "the holder's turn is none there");
        Quaternionf other = new Quaternionf(hand).rotateZ(0.7F);
        check(helper, sameTurn(HandRide.turnIn(toKey, other), new Quaternionf().rotationZ(0.7F)), "a roll is a roll in the scene");
        // At a block turned about the vertical only, as before: the scene's yaw taken off.
        Matrix4f block = new Matrix4f().translate(0.5F, 0.0F, 0.5F).rotateY(1.1F).scale(1.0F / 16.0F).translate(-8.0F, 0.0F, -8.0F);
        check(helper, sameTurn(HandRide.turnIn(block, hand), new Quaternionf().rotationY(-1.1F).mul(hand)), "unchanged at a block");
        for (int quarter = 0; quarter < 4; quarter++) {
            float yaw = (float) Math.toRadians(quarter * 90.0);
            Matrix4f turned = new Matrix4f().rotateY(yaw).scale(1.0F / 16.0F);
            check(helper, sameTurn(HandRide.turnIn(turned, hand), new Quaternionf().rotationY(-yaw).mul(hand)), "at a block facing any way: " + quarter);
        }
        // A big player's scene is as big as they are.
        ride.settle(palm, hand, room, option, 4.0F, 0.0F);
        check(helper, Math.abs(ride.pixel() - 0.25F) < 1.0E-5F, "four times the pixel");
        // Eased, it comes after the hand but is never left behind by the player's walk.
        OnHand soft = OnHand.of(new Vector3f(8.0F, 4.0F, 8.0F), new Vector3f(), 1.0F, 0.1F);
        HandRide book = new HandRide();
        book.settle(palm, hand, room, soft, 1.0F, 0.0F);
        HandRide.Room walked = new HandRide.Room(room.origin().add(7.0, 0.0, 0.0), new Quaternionf());
        book.settle(palm.add(7.0, 0.0, 0.0), hand, walked, soft, 1.0F, 0.0F);
        check(helper, book.origin().distanceTo(palm.add(7.0, 0.0, 0.0)) < 1.0E-4, "carried along by the walk at once");
        book.settle(palm.add(7.0, 1.0, 0.0), hand, walked, soft, 1.0F, 0.1F);
        double risen = book.origin().y - palm.y;
        check(helper, risen > 0.5 && risen < 0.75, "about two thirds of the way after its ease time: " + risen);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPageGoesOverWithTheHand(GameTestHelper helper) {
        check(helper, BookMath.over(-4.0F, 4.0F) == 0.0F && Math.abs(BookMath.over(0.0F, 4.0F) - 0.5F) < 1.0E-5F
                && Math.abs(BookMath.over(9.0F, 4.0F) - 1.0F) < 1.0E-5F, "flat, upright over the spine, flat on the other side");
        for (float over = 0.0F; over <= 1.0F; over += 0.125F) {
            float flip = BookMath.flipAt(over);
            check(helper, Math.abs(flip * flip * (3.0F - 2.0F * flip) - over) < 1.0E-4F, "goes on from where the hand had it: " + over);
        }
        helper.succeed();
    }

    private static boolean near(Vector3f at, float x, float y, float z) {
        return at.distance(x, y, z) < 1.0E-3F;
    }

    private static boolean sameTurn(Quaternionf one, Quaternionf other) {
        // Both of unit length first: a turn read wrongly out of a scaled matrix is longer, and passed any bound.
        return Math.abs(one.lengthSquared() - 1.0F) < 1.0E-4F && Math.abs(new Quaternionf(one).normalize().dot(new Quaternionf(other).normalize())) > 0.99999F;
    }

    @GameTest(template = "empty")
    public static void aHurtHolderLeavesOnlyWhenTheStationSaysSo(GameTestHelper helper) {
        rod();
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        ServerPlayer player = standingPlayer(helper);
        player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        BlockPos rodKey = open(helper, manager, player);
        // What a hit leaves behind: the damage cooldown.
        player.invulnerableTime = 20;
        manager.tick();
        check(helper, Diegesis.activeStation(helper.getLevel(), rodKey).isPresent(), "the rod station stays when hurt");
        manager.close(player, false);
        player.invulnerableTime = 0;
        bowl();
        player.getInventory().setItem(0, new ItemStack(Items.BOWL));
        BlockPos key = cellFor(player);
        check(helper, manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frameFor(player, key, Vec3.ZERO)),
                "the bowl opens");
        player.invulnerableTime = 20;
        manager.tick();
        check(helper, Diegesis.activeStation(helper.getLevel(), key).isEmpty(), "the bowl station is left when hurt");
        helper.succeed();
    }

    private static StationType bowl;

    /** A held station on bowls that the holder leaves when hurt. */
    static synchronized StationType bowl() {
        if (bowl == null) {
            bowl = Diegesis.station(DiegesisMod.id("test_held_bowl")).heldItems(Items.BOWL).leaveWhenHurt().register();
        }
        return bowl;
    }

    @GameTest(template = "empty")
    public static void aHeldStationOpensOnlyAsAllowed(GameTestHelper helper) {
        rod();
        ServerPlayer player = standingPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        player.getInventory().setItem(0, new ItemStack(Items.STICK));
        check(helper, !tryOpen(helper, manager, player, Vec3.ZERO), "a stick is no rod");
        player.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
        check(helper, !tryOpen(helper, manager, player, new Vec3(0.0, 0.0, 8.0)), "not a scene far from the face");
        player.setShiftKeyDown(true);
        check(helper, !tryOpen(helper, manager, player, Vec3.ZERO), "sneaking uses the rod itself");
        player.setShiftKeyDown(false);
        BlockPos key = cellFor(player);
        helper.getLevel().setBlockAndUpdate(key, Blocks.LODESTONE.defaultBlockState());
        ModGameTests.testStation();
        check(helper, !tryOpen(helper, manager, player, Vec3.ZERO), "never keyed at a station block");
        helper.getLevel().setBlockAndUpdate(key, Blocks.AIR.defaultBlockState());
        check(helper, tryOpen(helper, manager, player, Vec3.ZERO), "opens in the air");
        manager.close(player, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void heldStationsAreBuiltApart(GameTestHelper helper) {
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_block")).heldItems(Items.BOWL).blocks(Blocks.STONE)),
                "held and blocks together");
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_seat")).heldItems(Items.BOWL)
                .seat(com.pockyl.diegesis.api.station.Seat.at("front", 8.0F, 0.0F, -8.0F))), "a held station has no seats");
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_hide")).heldItems(Items.BOWL).hidesBlock()),
                "a held station hides no block");
        StationType built = Diegesis.station(DiegesisMod.id("good_held")).heldItems(Items.BOWL)
                .whenHeld(stack -> stack.getCount() == 1).build();
        check(helper, built.isHeld() && built.matchesHeld(new ItemStack(Items.BOWL)) && !built.matchesHeld(new ItemStack(Items.BOWL, 2))
                && !built.matches(Blocks.STONE.defaultBlockState()) && !built.shared(), "a held station matches its items only");
        check(helper, !rod().matches(Blocks.AIR.defaultBlockState()) && Diegesis.stationFor(Blocks.AIR.defaultBlockState()).isEmpty(),
                "held stations are never found by block");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theHeldVisualAndRigParse(GameTestHelper helper) {
        DataResult<Visual> held = parse(Visual.CODEC, "{\"held\": true}");
        check(helper, held.result().map(Visual::held).orElse(false), "held alone");
        check(helper, parse(Visual.CODEC, "{\"held\": true, \"item\": \"minecraft:stick\"}").error().isPresent(), "held or an item");
        check(helper, !parse(Visual.CODEC, "{\"item\": \"minecraft:stick\"}").result().orElseThrow().held(), "an item is not the held one");
        check(helper, CameraRig.DEFAULT.forHeld().position().equals(CameraRig.HELD.position()), "the block shot becomes the held one");
        CameraRig own = CameraRig.of(new Vector3f(8.0F, 12.0F, -2.0F), new Vector3f(8.0F, 4.0F, 8.0F));
        check(helper, own.forHeld() == own, "a scene's own shot stays");
        // The frame puts the rig's position at the eyes, at any angle.
        Vec3 eyes = new Vec3(10.3, 70.62, -4.8);
        HeldFrame frame = HeldFrame.placing(1, InteractionHand.MAIN_HAND, eyes, 33.0F, new Vector3f(EYES), BlockPos.ZERO)
                .rekeyed(BlockPos.ZERO, new BlockPos(10, 70, -4));
        check(helper, frame.toWorld(new BlockPos(10, 70, -4), new Vector3f(EYES)).distanceTo(eyes) < 1.0E-4, "the rig lands on the eyes");
        check(helper, Math.abs(frame.turn()) <= 45.0F && frame.facing() == net.minecraft.core.Direction.NORTH, "facing and turn");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTurnAndTheBackdropParse(GameTestHelper helper) {
        CameraRig plain = parse(CameraRig.CODEC, "{}").result().orElseThrow();
        check(helper, plain.heldFrom() == CameraRig.HeldFrom.HAND && plain.orbit().isEmpty() && plain.backdrop().isEmpty(),
                "from the hand, nothing turned, nothing darkened by default");
        CameraRig rig = parse(CameraRig.CODEC, "{\"held_from\": \"below\", \"orbit\": {\"node\": \"rod\", \"zoom\": [0.6, 2]},"
                + " \"backdrop\": {\"middle\": 0.4}}").result().orElseThrow();
        check(helper, rig.heldFrom() == CameraRig.HeldFrom.BELOW, "rises from below");
        check(helper, rig.orbit().flatMap(orbit -> orbit.node()).orElse("").equals("rod") && rig.orbit().get().zoom()[1] == 2.0F,
                "the node turns, sized up to twice");
        check(helper, rig.backdrop().get().middle() == 0.4F && rig.backdrop().get().edge() == CameraBackdrop.DEFAULT.edge(),
                "the backdrop's own and default values");
        check(helper, rig.forHeld().orbit().isPresent() && rig.withKeepWidth(1.0F).backdrop().isPresent(), "kept by the copies");
        check(helper, parse(CameraOrbit.CODEC, "{\"pitch\": [-95, 80]}").error().isPresent(), "never straight under");
        check(helper, parse(CameraOrbit.CODEC, "{\"zoom\": [2, 1]}").error().isPresent(), "a range is [min, max]");
        check(helper, parse(CameraRig.CODEC, "{\"held_from\": \"above\"}").error().isPresent(), "hand or below");
        helper.succeed();
    }

    private static final String TACKLE = "tackle";
    private static StationType pouch;

    /**
     * A held station whose tackle slots are the item's own, kept in its tag as another mod's item keeps its inventory: the first
     * takes up to four string, the second one of anything.
     */
    static synchronized StationType pouch() {
        if (pouch == null) {
            pouch = Diegesis.station(DiegesisMod.id("test_held_pouch"))
                    .heldItems(Items.WARPED_FUNGUS_ON_A_STICK)
                    .schema(StationSchema.builder().slots(TACKLE, 2, SlotRules.DEFAULT.kept()).slots(BENCH, 1).build())
                    .heldSlots(TACKLE, PouchSlots::new)
                    .register();
        }
        return pouch;
    }

    /** The item's own slots, in its custom data under "Pouch" (item id and count: no components needed here). */
    private record PouchSlots(ItemStack stack) implements SlotStorage {
        @Override
        public int size() {
            return 2;
        }

        @Override
        public ItemStack get(int index) {
            ListTag list = tag().getList("Pouch", Tag.TAG_COMPOUND);
            if (index >= list.size() || !list.getCompound(index).contains("id")) {
                return ItemStack.EMPTY;
            }
            CompoundTag item = list.getCompound(index);
            return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.parse(item.getString("id"))), item.getInt("count"));
        }

        private CompoundTag tag() {
            return stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        }

        @Override
        public void set(int index, ItemStack item) {
            ListTag list = tag().getList("Pouch", Tag.TAG_COMPOUND);
            while (list.size() < size()) {
                list.add(new CompoundTag());
            }
            CompoundTag saved = new CompoundTag();
            if (!item.isEmpty()) {
                saved.putString("id", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
                saved.putInt("count", item.getCount());
            }
            list.set(index, saved);
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack,
                    tag -> tag.put("Pouch", list));
        }

        @Override
        public boolean mayPlace(int index, ItemStack item) {
            return index != 0 || item.is(Items.STRING);
        }

        @Override
        public int limit(int index, ItemStack item) {
            return index == 0 ? 4 : 1;
        }
    }

    @GameTest(template = "empty")
    public static void aHeldStationsSlotsCanBeTheItemsOwn(GameTestHelper helper) {
        pouch();
        ServerPlayer player = standingPlayer(helper);
        ItemStack held = new ItemStack(Items.WARPED_FUNGUS_ON_A_STICK);
        player.getInventory().setItem(0, held);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 8));
        player.getInventory().setItem(2, new ItemStack(Items.COD, 3));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player);
        StationContext station = Diegesis.activeStation(helper.getLevel(), key).orElseThrow();
        check(helper, station.state().isBound(TACKLE) && !station.state().isBound(BENCH), "the tackle slots are the item's own");
        // String into the first slot: the item takes four of the eight.
        click(manager, player, key, new Target.Inventory(1));
        click(manager, player, key, new Target.Station(SlotRef.of(TACKLE, 0)));
        check(helper, new PouchSlots(held).get(0).is(Items.STRING) && new PouchSlots(held).get(0).getCount() == 4,
                "four string in the item's own slot: " + held.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
        check(helper, player.inventoryMenu.getCarried().getCount() == 4, "four left on the cursor");
        click(manager, player, key, new Target.Inventory(1));
        // A fish: refused by the first slot, one of it into the second.
        click(manager, player, key, new Target.Inventory(2));
        click(manager, player, key, new Target.Station(SlotRef.of(TACKLE, 0)));
        check(helper, new PouchSlots(held).get(0).is(Items.STRING) && player.inventoryMenu.getCarried().getCount() == 3,
                "the item refuses a fish where string goes");
        click(manager, player, key, new Target.Station(SlotRef.of(TACKLE, 1)));
        check(helper, new PouchSlots(held).get(1).is(Items.COD) && new PouchSlots(held).get(1).getCount() == 1
                && player.inventoryMenu.getCarried().getCount() == 2, "one fish where the item takes one");
        click(manager, player, key, new Target.Inventory(2));
        // The item's own screen changes it behind the station's back: the station shows it.
        new PouchSlots(held).set(1, ItemStack.EMPTY);
        check(helper, station.state().getItem(SlotRef.of(TACKLE, 1)).isEmpty(), "a change in the item shows at the station");
        new PouchSlots(held).set(1, new ItemStack(Items.COD));
        manager.close(player, false);
        check(helper, count(player, Items.STRING) == 4 && count(player, Items.COD) == 2, "leaving gives nothing of the item's own back");
        check(helper, new PouchSlots(held).get(0).getCount() == 4 && new PouchSlots(held).get(1).is(Items.COD), "it stays in the item");
        CompoundTag saved = held.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getCompound(HeldStations.KEY).getCompound("slots");
        check(helper, !saved.contains(TACKLE), "the station's state on the stack keeps no copy of them: " + saved);
        key = open(helper, manager, player);
        station = Diegesis.activeStation(helper.getLevel(), key).orElseThrow();
        check(helper, station.state().getItem(SlotRef.of(TACKLE, 0)).getCount() == 4, "opened again, read from the item");
        manager.close(player, false);
        // Only a held station binds slots to its item, only groups it has, and only groups that keep their items.
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_slots_block")).blocks(Blocks.STONE)
                .schema(StationSchema.builder().slots(TACKLE, 2, SlotRules.DEFAULT.kept()).build()).heldSlots(TACKLE, PouchSlots::new)),
                "a block station cannot");
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_slots_group")).heldItems(Items.BOWL)
                .heldSlots(TACKLE, PouchSlots::new)), "nor a group it does not have");
        check(helper, throwsOnBuild(() -> Diegesis.station(DiegesisMod.id("bad_held_slots_return")).heldItems(Items.BOWL)
                .schema(StationSchema.builder().slots(TACKLE, 2).build()).heldSlots(TACKLE, PouchSlots::new)),
                "nor a group that gives its items back on leaving");
        helper.succeed();
    }

    private static void click(StationManager manager, ServerPlayer player, BlockPos key, Target target) {
        manager.handle(player, new Packets.Action(key, new StationAction.Click(target, 0, ClickKind.PICKUP)));
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Opens the held rod station for the player as their client would; fails the test when it does not open. */
    private static BlockPos open(GameTestHelper helper, StationManager manager, ServerPlayer player) {
        BlockPos key = cellFor(player);
        check(helper, manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frameFor(player, key, Vec3.ZERO)), "opened");
        return key;
    }

    private static boolean tryOpen(GameTestHelper helper, StationManager manager, ServerPlayer player, Vec3 shift) {
        BlockPos key = cellFor(player);
        return manager.openHeldWithoutChannelCheck(player, InteractionHand.MAIN_HAND, key, frameFor(player, key, shift));
    }

    /** The cell of the held rig's target in front of the player's face, as the client keys it. */
    private static BlockPos cellFor(ServerPlayer player) {
        HeldFrame frame = HeldFrame.placing(player.getId(), InteractionHand.MAIN_HAND, player.getEyePosition(), player.getYRot(),
                new Vector3f(EYES), BlockPos.ZERO);
        return BlockPos.containing(frame.toWorld(BlockPos.ZERO, new Vector3f(CameraRig.HELD.target())));
    }

    private static HeldFrame frameFor(ServerPlayer player, BlockPos key, Vec3 shift) {
        HeldFrame frame = HeldFrame.placing(player.getId(), InteractionHand.MAIN_HAND, player.getEyePosition(), player.getYRot(),
                new Vector3f(EYES), BlockPos.ZERO).rekeyed(BlockPos.ZERO, key);
        return new HeldFrame(frame.holder(), frame.hand(), frame.x() + (float) shift.x, frame.y() + (float) shift.y,
                frame.z() + (float) shift.z, frame.yaw());
    }

    /** A player standing in the middle of the test area, looking south, holding slot 0. */
    private static ServerPlayer standingPlayer(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "diegesis-test");
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile,
                net.minecraft.server.level.ClientInformation.createDefault()) {
            @Override
            public boolean isSpectator() {
                return false;
            }
        };
        new ServerGamePacketListenerImpl(helper.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1)));
        player.teleportTo(at.x, at.y, at.z);
        player.setYRot(0.0F);
        player.getInventory().selected = 0;
        return player;
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        int total = player.inventoryMenu.getCarried().is(item) ? player.inventoryMenu.getCarried().getCount() : 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(item)) {
                total += player.getInventory().getItem(i).getCount();
            }
        }
        return total;
    }

    private static boolean throwsOnBuild(java.util.function.Supplier<StationType.Builder> builder) {
        try {
            builder.get().build();
            return false;
        } catch (IllegalStateException expected) {
            return true;
        }
    }

    private static <T> DataResult<T> parse(Codec<T> codec, String json) {
        return codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
