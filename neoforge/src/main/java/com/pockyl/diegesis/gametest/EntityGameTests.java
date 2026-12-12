package com.pockyl.diegesis.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.joml.Vector3f;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.scene.entity.EntityGesture;
import com.pockyl.diegesis.api.scene.entity.EntityOptions;
import com.pockyl.diegesis.api.scene.fx.EffectStep;
import com.pockyl.diegesis.api.state.EntityStations;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.Seat;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.EntityData;
import com.pockyl.diegesis.impl.EntityFrame;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.action.StationAction.ClickKind;
import com.pockyl.diegesis.impl.action.StationAction.Target;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.server.StationManager;

import java.util.UUID;

/**
 * Entity stations (bound to kinds of entities): opening at an animal, the state kept on the entity and saved with it, the mob
 * held still, the ends of a session, the open condition and keys, the items of a gone entity, building rules, frame maths and
 * messages.
 */
public final class EntityGameTests {
    private static final String BAGS = "bags";
    private static final String TROUGH = "trough";

    private static StationType bags;
    private static StationType pet;

    private EntityGameTests() {
    }

    /**
     * An entity station on grown cows, opened with an empty hand or a bucket: two kept bag slots and one session trough slot.
     * Cows of the devtools or other tests are left alone: only these tests open it.
     */
    static synchronized StationType bags() {
        if (bags == null) {
            bags = Diegesis.station(DiegesisMod.id("test_entity_bags"))
                    .entities(EntityType.COW)
                    .whenEntity(entity -> entity instanceof Cow cow && !cow.isBaby())
                    .openWhenEntity((player, entity) -> player.getMainHandItem().isEmpty() || player.getMainHandItem().is(Items.BUCKET))
                    .schema(StationSchema.builder()
                            .slots(BAGS, 2, SlotRules.DEFAULT.kept())
                            .slots(TROUGH, 1)
                            .build())
                    .register();
        }
        return bags;
    }

    @GameTest(template = "box")
    public static void anEntityStationKeepsItsStateOnTheEntity(GameTestHelper helper) {
        bags();
        floor(helper);
        Cow cow = cow(helper);
        ServerPlayer player = standingPlayer(helper);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 3));
        player.getInventory().setItem(2, new ItemStack(Items.WHEAT, 2));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player, cow);
        StationContext station = Diegesis.activeStation(cow).orElseThrow();
        check(helper, station.entity().orElse(null) == cow && station.pos().equals(key), "the cow is the station");
        check(helper, Diegesis.activeStation(helper.getLevel(), key).orElse(null) == station, "found by its key too");
        // String into the bags, wheat into the trough, as a client sends it.
        put(manager, player, key, 1, SlotRef.of(BAGS, 0));
        put(manager, player, key, 2, SlotRef.of(TROUGH, 0));
        check(helper, EntityStations.state(cow, bags()).getItem(SlotRef.of(BAGS, 0)).getCount() == 3, "the string is on the cow at once");
        manager.close(player, false);
        check(helper, Diegesis.activeStation(cow).isEmpty(), "closed");
        check(helper, player.getInventory().countItem(Items.WHEAT) == 2, "the trough gave its wheat back");
        check(helper, EntityStations.state(cow, bags()).getItem(SlotRef.of(BAGS, 0)).is(Items.STRING), "the bags keep theirs");
        // Saved with the cow and read into another, as through a chunk or a restart.
        CompoundTag saved = save(helper, cow);
        check(helper, saved.contains(EntityStations.KEY), "saved with the entity: " + saved.keySet());
        Cow loaded = EntityType.COW.create(helper.getLevel(), EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
        check(helper, EntityStations.state(loaded, bags()).getItem(SlotRef.of(BAGS, 0)).getCount() == 3, "loaded with the entity");
        check(helper, !save(helper, new Cow(EntityType.COW, helper.getLevel())).contains(EntityStations.KEY),
                "nothing saved on an entity that has no state");
        // Opened again (with a bucket: the wheat came back into the hand), the bags still have the string.
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), new ItemStack(Items.BUCKET));
        open(helper, manager, player, cow);
        check(helper, Diegesis.activeStation(cow).orElseThrow().state().getItem(SlotRef.of(BAGS, 0)).is(Items.STRING), "read back");
        manager.close(player, false);
        loaded.discard();
        cow.discard();
        helper.succeed();
    }

    /** A client-only entity station on grown cows (as a client-side mod makes one): the server only holds the cow for it. */
    static synchronized StationType pet() {
        if (pet == null) {
            pet = Diegesis.station(DiegesisMod.id("test_entity_pet"))
                    .entities(EntityType.COW)
                    .whenEntity(entity -> entity instanceof Cow cow && !cow.isBaby())
                    .openWhenEntity((player, entity) -> false)
                    .clientOnly()
                    .register();
        }
        return pet;
    }

    @GameTest(template = "box")
    public static void theServerHoldsAMobForAClientOnlyStation(GameTestHelper helper) {
        bags();
        pet();
        floor(helper);
        Cow cow = cow(helper);
        ServerPlayer player = standingPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        check(helper, !manager.holdForClient(player, new Packets.HoldEntity(cow.getId(), bags().id(), 0.0F, true)),
                "never for a station of the server's own");
        check(helper, manager.holdForClient(player, new Packets.HoldEntity(cow.getId(), pet().id(), 90.0F, true)), "held");
        check(helper, EntityData.of(cow).diegesis$worker() == player && EntityData.of(cow).diegesis$holdYaw() == 90.0F
                && manager.holdsForClient(player, cow), "for the player, its body as the client placed the scene");
        ServerPlayer other = standingPlayer(helper);
        check(helper, !manager.holdForClient(other, new Packets.HoldEntity(cow.getId(), pet().id(), 0.0F, true)),
                "not taken over by a second player");
        manager.holdForClient(player, new Packets.HoldEntity(cow.getId(), pet().id(), 0.0F, false));
        check(helper, EntityData.of(cow).diegesis$worker() == null && !manager.holdsForClient(player, cow), "let go");
        Vec3 far = cow.position().add(9.0, 0.0, 0.0);
        player.teleportTo(far.x, far.y, far.z);
        check(helper, !manager.holdForClient(player, new Packets.HoldEntity(cow.getId(), pet().id(), 0.0F, true)), "not from afar");
        cow.setBaby(true);
        player.teleportTo(cow.getX(), cow.getY(), cow.getZ() + 1.5);
        check(helper, !manager.holdForClient(player, new Packets.HoldEntity(cow.getId(), pet().id(), 0.0F, true)),
                "not an entity the station does not take");
        cow.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void entityScenePartsAndCues(GameTestHelper helper) {
        JsonObject entity = JsonParser.parseString("{\"look\": \"player\", \"idle\": \"wag\", \"gestures\": {\"beg\": {\"seconds\": 2,"
                + " \"loop\": true, \"parts\": {\"head\": {\"rotate\": [[0, 0, 0, 0], [1, 0, 0, 20]],"
                + " \"move\": [[0, 0, 0, 0], [1, 0, 1, 0]]}}}}}").getAsJsonObject();
        EntityOptions options = EntityOptions.CODEC.parse(JsonOps.INSTANCE, entity).getOrThrow();
        check(helper, options.look() == EntityOptions.Look.PLAYER && options.idle().orElse("").equals("wag"), "look and idle read");
        EntityGesture beg = options.gesture("beg").orElseThrow();
        Vector3f half = EntityGesture.sample(beg.parts().get("head").rotate(), 0.5F, new Vector3f());
        check(helper, beg.loop() && Math.abs(half.z - 10.0F) < 1.0e-4, "a key eased halfway: " + half);
        check(helper, options.gesture("wag").isPresent() && options.gesture("tilt").isPresent() && options.gesture("none").isEmpty(),
                "the library's gestures are there by name");
        check(helper, EntityOptions.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"look\": \"player\", \"lok\": 1}"))
                .error().isPresent(), "a mistyped field is refused");
        EffectStep step = EffectStep.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"type\": \"entity_event\", \"event\": \"hearts\", \"count\": 3}")).getOrThrow();
        check(helper, step instanceof EffectStep.EntityEvent event && event.count() == 3, "an entity event read");
        check(helper, EffectStep.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\": \"entity_event\", \"event\": \"hug\"}"))
                .error().isPresent(), "an unknown event refused");
        check(helper, EffectStep.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"type\": \"entity_sound\", \"voice\": \"hurt\", \"pitch\": 1.5}")).result()
                .filter(read -> read instanceof EffectStep.EntitySound sound && sound.voice() == EffectStep.Voice.HURT).isPresent(),
                "an entity sound read");
        CompoundTag cue = new CompoundTag();
        cue.put("step", EffectStep.CODEC.encodeStart(NbtOps.INSTANCE, new EffectStep.Gesture("tilt")).result().orElseThrow());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        new Packets.EntityCue(5, cue).write(buf);
        check(helper, Packets.readClient(buf) instanceof Packets.EntityCue read && read.entity() == 5 && read.cue().equals(cue)
                && buf.readableBytes() == 0, "cue round trip");
        new Packets.EntityCueRelay(5, cue).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.EntityCueRelay read && read.cue().equals(cue)
                && buf.readableBytes() == 0, "cue relay round trip");
        new Packets.HoldEntity(9, pet().id(), 45.0F, true).write(buf);
        check(helper, Packets.readClient(buf) instanceof Packets.HoldEntity read && read.entity() == 9 && read.bodyYaw() == 45.0F
                && read.hold() && buf.readableBytes() == 0, "hold round trip");
        helper.succeed();
    }

    @GameTest(template = "box", timeoutTicks = 100)
    public static void aMobStandsStillWhileWorkedAt(GameTestHelper helper) {
        bags();
        floor(helper);
        Cow cow = cow(helper);
        ServerPlayer player = standingPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        open(helper, manager, player, cow);
        Vec3 start = cow.position();
        check(helper, EntityData.of(cow).diegesis$worker() == player, "held for the player");
        float body = cow.yBodyRot;
        // Its own way would take it off: it stays. The player behind it: its head turns, its body never.
        cow.getNavigation().moveTo(start.x + 4.0, start.y, start.z + 4.0, 1.5);
        player.teleportTo(start.x, start.y, start.z + 2.5);
        helper.runAfterDelay(30, () -> {
            check(helper, cow.position().distanceTo(start) < 0.2, "the cow stood still: moved " + cow.position().distanceTo(start));
            check(helper, Math.abs(net.minecraft.util.Mth.wrapDegrees(cow.yBodyRot - body)) < 1.0F, "its body kept its turn: " + body
                    + " -> " + cow.yBodyRot);
            float head = Math.abs(net.minecraft.util.Mth.wrapDegrees(cow.getYHeadRot() - body));
            check(helper, head > 30.0F && head <= 50.5F, "its head turned towards the player, no farther than a head turns: " + head);
            check(helper, Diegesis.activeStation(cow).isPresent(), "and its station is still open");
            manager.close(player, false);
            check(helper, EntityData.of(cow).diegesis$worker() == null, "let go on leaving");
            cow.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "box", timeoutTicks = 100)
    public static void anEntityStationEndsWhenItsEntityGoes(GameTestHelper helper) {
        bags();
        floor(helper);
        Cow cow = cow(helper);
        ServerPlayer player = standingPlayer(helper);
        player.getInventory().setItem(1, new ItemStack(Items.STRING, 3));
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        BlockPos key = open(helper, manager, player, cow);
        put(manager, player, key, 1, SlotRef.of(BAGS, 1));
        // Carried off: more than a block from where its scene is.
        cow.teleportTo(cow.getX() + 2.5, cow.getY(), cow.getZ());
        helper.runAfterDelay(3, () -> {
            check(helper, Diegesis.activeStation(cow).isEmpty() && Diegesis.activeStation(helper.getLevel(), key).isEmpty(),
                    "the station ended with the cow moved away");
            check(helper, EntityData.of(cow).diegesis$worker() == null, "and the cow goes its own way");
            // Gone for good: what the bags kept falls where it was.
            Vec3 at = cow.position();
            cow.discard();
            check(helper, !helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(2.0),
                    item -> item.getItem().is(Items.STRING) && item.getItem().getCount() == 3).isEmpty(), "the string fell from the cow");
            helper.succeed();
        });
    }

    @GameTest(template = "box")
    public static void entityStationConditionsAndKeys(GameTestHelper helper) {
        bags();
        floor(helper);
        Cow cow = cow(helper);
        Cow calf = cow(helper);
        calf.setAge(-24000);
        ServerPlayer player = standingPlayer(helper);
        ServerPlayer other = standingPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        net.minecraft.resources.Identifier id = bags().id();
        player.getInventory().setItem(0, new ItemStack(Items.STICK));
        check(helper, !manager.openEntityWithoutChannelCheck(player, id, cow.getId(), cow.blockPosition()), "a stick opens nothing");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        check(helper, !manager.openEntityWithoutChannelCheck(player, id, calf.getId(), calf.blockPosition()), "calves are not taken");
        check(helper, !manager.openEntityWithoutChannelCheck(player, id, cow.getId(), cow.blockPosition().offset(4, 0, 0)),
                "a key far from the cow is refused");
        check(helper, !manager.openEntityWithoutChannelCheck(player, DiegesisMod.id("test_none"), cow.getId(), cow.blockPosition()),
                "an unknown station is refused");
        BlockPos key = open(helper, manager, player, cow);
        // Shared: another player joins at the same key, never at another.
        check(helper, !manager.openEntityWithoutChannelCheck(other, id, cow.getId(), key.above()), "joined only at its key");
        check(helper, manager.openEntityWithoutChannelCheck(other, id, cow.getId(), key), "joined");
        check(helper, Diegesis.activeStation(cow).orElseThrow().users().size() == 2, "two at the cow");
        manager.close(player, false);
        check(helper, EntityData.of(cow).diegesis$worker() == other, "the cow looks at the one who stays");
        manager.close(other, false);
        check(helper, Diegesis.activeStation(cow).isEmpty(), "ended with the last");
        // Away from the cow's reach.
        player.teleportTo(cow.getX() + 9.0, cow.getY(), cow.getZ());
        check(helper, !manager.openEntityWithoutChannelCheck(player, id, cow.getId(), cow.blockPosition()), "out of reach");
        cow.discard();
        calf.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void entityStationsBuildingRules(GameTestHelper helper) {
        check(helper, bags().isEntity() && !bags().isHeld() && bags().blocks().isEmpty(), "an entity station");
        check(helper, bags().orientation() == StationType.Orientation.FIXED && bags().holdsEntityStill(), "turned by the body, held still");
        check(helper, fails(() -> Diegesis.station(DiegesisMod.id("test_bad_entity_block")).entities(EntityType.PIG)
                .blocks(Blocks.STONE).build()), "not with blocks");
        check(helper, fails(() -> Diegesis.station(DiegesisMod.id("test_bad_entity_held")).entities(EntityType.PIG)
                .heldItems(Items.STICK).build()), "not with held items");
        check(helper, fails(() -> Diegesis.station(DiegesisMod.id("test_bad_entity_seat")).entities(EntityType.PIG)
                .seat(Seat.at("left", 0, 0, 0)).build()), "not with seats");
        check(helper, fails(() -> Diegesis.station(DiegesisMod.id("test_bad_entity_menu")).entities(EntityType.HORSE)
                .menu(com.pockyl.diegesis.api.station.MenuBinding.of(net.minecraft.world.inventory.MenuType.GENERIC_9x3).build()).build()),
                "no block menu at an entity");
        check(helper, fails(() -> Diegesis.station(DiegesisMod.id("test_bad_mount_block")).blocks(Blocks.STONE)
                .menu(com.pockyl.diegesis.api.station.MenuBinding.mount().build()).build()), "a mount's menu only at an entity");
        StationType mount = Diegesis.station(DiegesisMod.id("test_entity_mount")).entities(EntityType.HORSE)
                .schema(com.pockyl.diegesis.api.state.StationSchema.builder().slots("saddle", 1).slots("chest", 15).build())
                .menu(com.pockyl.diegesis.api.station.MenuBinding.mount().slots("saddle", 0, 1).slots("chest", 2, 15).build()).build();
        check(helper, mount.authority() == com.pockyl.diegesis.api.station.Authority.MENU && mount.menuBinding().acceptsMount(),
                "a mount's menu at an entity");
        // A horse without a chest: the menu's slots past its saddle and armour are the player's, never the station's chest.
        net.minecraft.world.entity.animal.equine.Horse horse = helper.spawn(EntityType.HORSE, new Vec3(3.5, 2.0, 3.5));
        horse.setTamed(true);
        ServerPlayer rider = standingPlayer(helper);
        net.minecraft.world.inventory.HorseInventoryMenu menu = new net.minecraft.world.inventory.HorseInventoryMenu(1, rider.getInventory(),
                new net.minecraft.world.SimpleContainer(2), horse, 0);
        check(helper, com.pockyl.diegesis.impl.menu.MenuClicks.isStationSlot(menu, 0), "the saddle is the station's");
        check(helper, !com.pockyl.diegesis.impl.menu.MenuClicks.isStationSlot(menu, 2), "no chest on a horse");
        StationType moving = Diegesis.station(DiegesisMod.id("test_entity_moving")).entities(EntityType.PIG).letEntityMove().build();
        check(helper, !moving.holdsEntityStill(), "let move");
        check(helper, !bags().matchesEntity(new Cow(EntityType.COW, helper.getLevel()) {
            @Override
            public boolean isAlive() {
                return false;
            }
        }), "no dead cow");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void entityFrameMathsAndMessages(GameTestHelper helper) {
        Cow cow = new Cow(EntityType.COW, helper.getLevel());
        cow.setPos(10.25, 64.0, -3.75);
        // Facing east (+X): its head is where the scene's front (-Z) goes.
        cow.setYBodyRot(270.0F);
        BlockPos key = new BlockPos(10, 64, -4);
        EntityFrame frame = EntityFrame.of(cow, key);
        Vec3 feet = frame.toWorld(key, new Vector3f(8.0F, 0.0F, 8.0F));
        check(helper, feet.distanceTo(cow.position()) < 1.0e-4, "the cell's middle is at the feet: " + feet);
        Vec3 front = frame.toWorld(key, new Vector3f(8.0F, 0.0F, 0.0F));
        check(helper, front.subtract(feet).distanceTo(new Vec3(0.5, 0.0, 0.0)) < 1.0e-4, "the front is the head's side: " + front);
        check(helper, frame.facing() == net.minecraft.core.Direction.EAST && Math.abs(frame.turn()) < 1.0e-4, "facing east");
        check(helper, frame.holds(cow, key) && !frame.holds(cow, key.east(2)), "holds where it is only");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        new Packets.OpenEntity(key, bags().id(), 42).write(buf);
        check(helper, Packets.readClient(buf) instanceof Packets.OpenEntity open && open.pos().equals(key) && open.entity() == 42
                && open.type().equals(bags().id()) && buf.readableBytes() == 0, "open round trip");
        new Packets.EntityPlace(key, bags().id(), frame).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.EntityPlace place && place.frame().equals(frame)
                && buf.readableBytes() == 0, "place round trip");
        new Packets.OfferEntity(7, bags().id()).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.OfferEntity offer && offer.entity() == 7 && buf.readableBytes() == 0,
                "offer round trip");
        helper.succeed();
    }

    private static BlockPos open(GameTestHelper helper, StationManager manager, ServerPlayer player, Cow cow) {
        BlockPos key = cow.blockPosition();
        check(helper, manager.openEntityWithoutChannelCheck(player, bags().id(), cow.getId(), key), "opened at " + key + ", "
                + player.getMainHandItem() + " in the hand");
        return key;
    }

    /** Moves the stack of inventory slot {@code from} into a station slot, as a client's two clicks do. */
    private static void put(StationManager manager, ServerPlayer player, BlockPos key, int from, SlotRef to) {
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Inventory(from), 0, ClickKind.PICKUP)));
        manager.handle(player, new Packets.Action(key, new StationAction.Click(new Target.Station(to), 0, ClickKind.PICKUP)));
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                helper.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
            }
        }
    }

    private static Cow cow(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new Vec3(3.5, 2.0, 3.5));
        cow.setYBodyRot(180.0F);
        return cow;
    }

    /** The entity's saved data, as a chunk saves it. */
    private static CompoundTag save(GameTestHelper helper, net.minecraft.world.entity.Entity entity) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        entity.saveWithoutId(output);
        return output.buildResult();
    }

    private static boolean fails(Runnable build) {
        try {
            build.run();
            return false;
        } catch (IllegalStateException expected) {
            return true;
        }
    }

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
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        player.teleportTo(at.x, at.y, at.z);
        player.getInventory().setSelectedSlot(0);
        return player;
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
