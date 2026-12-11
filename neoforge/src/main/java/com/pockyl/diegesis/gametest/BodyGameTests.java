package com.pockyl.diegesis.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import com.pockyl.diegesis.api.scene.player.PlayerGesture;
import com.pockyl.diegesis.api.scene.player.PlayerGrip;
import com.pockyl.diegesis.api.scene.player.PlayerOptions;
import com.pockyl.diegesis.api.scene.player.PlayerPose;
import com.pockyl.diegesis.impl.body.BodyMath;
import com.pockyl.diegesis.impl.body.StandWay;
import com.pockyl.diegesis.impl.network.BodyState;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.server.StationManager;

import java.util.List;
import java.util.UUID;

/**
 * The player's model at a station: the reach's geometry, the scene's {@code player} options, and what the server passes on
 * of a working player's model to the others.
 */
@GameTestHolder(Diegesis.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BodyGameTests {
    private static final Vector3f HIP = new Vector3f(0.0F, BodyMath.HIP_HEIGHT, 0.0F);
    private static final float MAX_LEAN = (float) Math.toRadians(35.0);
    private static final float MAX_TWIST = (float) Math.toRadians(25.0);

    private BodyGameTests() {
    }

    private static BodyMath.Reach solve(float x, float y, float z, int side) {
        return BodyMath.solve(new Vector3f(x, y, z), side, HIP, 0.0F, 0.0F, 0.0F, MAX_LEAN, MAX_TWIST, 0.75F, 1.3F, new BodyMath.Reach());
    }

    /** Where the palm ends up for a solved reach, body space. */
    private static Vector3f palm(BodyMath.Reach reach) {
        return new Vector3f(reach.direction).mul(BodyMath.ARM_LENGTH * reach.stretch).add(reach.shoulder);
    }

    /** The torso leans only as far as the arm needs, the arm stretches only within its limits, and nothing snaps. */
    @GameTest(template = "empty")
    public static void theHandReachesByLeaningThenStretching(GameTestHelper helper) {
        // Within the arm's own length from the upright shoulder: no lean, the palm on the point.
        BodyMath.Reach near = solve(-6.0F, 15.0F, 6.0F, -1);
        check(helper, Math.abs(near.lean) < 1.0e-4F, "a thing within reach asks no lean: " + near.lean);
        check(helper, palm(near).distance(-6.0F, 15.0F, 6.0F) < 0.8F, "the palm is on it: " + palm(near));
        // A table top ahead, further than the arm: the torso leans, the arm keeps about its own length.
        BodyMath.Reach table = solve(-6.0F, 18.0F, 15.0F, -1);
        check(helper, table.lean > 0.05F && table.lean <= MAX_LEAN + 1.0e-4F, "it leans over the table: " + table.lean);
        check(helper, Math.abs(table.stretch - 1.0F) < 0.06F, "and the arm is its own length: " + table.stretch);
        check(helper, palm(table).distance(-6.0F, 18.0F, 15.0F) < 0.8F, "the palm is on it: " + palm(table));
        // Far out of reach: all the lean, the longest arm, the hand points at it.
        BodyMath.Reach far = solve(-6.0F, 18.0F, 60.0F, -1);
        check(helper, Math.abs(far.lean - MAX_LEAN) < 1.0e-3F && far.stretch <= 1.3F && far.stretch > 1.25F && !far.reached,
                "out of reach it leans all the way and stretches to its limit: " + far.lean + " " + far.stretch);
        Vector3f aim = new Vector3f(-6.0F, 18.0F, 60.0F).sub(far.shoulder).normalize();
        check(helper, aim.dot(far.direction) > 0.999F, "and points at it");
        // Right at the chest: the arm shortens, never below its limit, and the torso backs off a little.
        BodyMath.Reach close = solve(-6.0F, 20.0F, 2.0F, -1);
        check(helper, close.stretch >= 0.75F - 1.0e-4F && close.stretch < 1.0F && close.lean < 0.0F,
                "too near it shortens and backs off: " + close.stretch + " " + close.lean);
        // Moving the thing a little moves the answer a little: no jump anywhere along the way out.
        float lastLean = solve(-6.0F, 18.0F, 2.0F, -1).lean;
        float lastStretch = solve(-6.0F, 18.0F, 2.0F, -1).stretch;
        for (float z = 2.0F; z <= 60.0F; z += 0.25F) {
            BodyMath.Reach step = solve(-6.0F, 18.0F, z, -1);
            check(helper, Float.isFinite(step.lean) && Float.isFinite(step.stretch) && Float.isFinite(step.direction.x),
                    "finite at " + z);
            check(helper, Math.abs(step.lean - lastLean) < 0.06F && Math.abs(step.stretch - lastStretch) < 0.05F,
                    "no jump at " + z + ": lean " + lastLean + " -> " + step.lean + ", stretch " + lastStretch + " -> " + step.stretch);
            lastLean = step.lean;
            lastStretch = step.stretch;
        }
        // The left arm mirrors the right.
        BodyMath.Reach left = solve(6.0F, 18.0F, 15.0F, 1);
        check(helper, Math.abs(left.lean - table.lean) < 1.0e-4F && Math.abs(left.direction.x + table.direction.x) < 1.0e-4F,
                "the left arm mirrors the right");
        helper.succeed();
    }

    /** A direction given to an arm comes back from the model's own angles, also straight ahead and overhead. */
    @GameTest(template = "empty")
    public static void armAnglesPointWhereAsked(GameTestHelper helper) {
        List<Vector3f> directions = List.of(new Vector3f(0.0F, -1.0F, 0.0F), new Vector3f(0.0F, 0.0F, 1.0F),
                new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(-0.4F, -0.5F, 0.76F).normalize(), new Vector3f(0.7F, 0.1F, 0.7F).normalize(),
                new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.0F, -0.2F, -0.98F).normalize());
        for (Vector3f direction : directions) {
            Vector3f angles = BodyMath.modelAngles(BodyMath.armRotation(direction, new Quaternionf()), new Vector3f());
            Vector3f back = BodyMath.armDirection(angles.x, angles.y, angles.z, new Vector3f());
            check(helper, back.distance(direction) < 1.0e-3F, "an arm asked to point " + direction + " points " + back);
        }
        // A pose's raise of 90 points the arm ahead, an out of 90 to its own side.
        Vector3f ahead = BodyMath.poseArm(new Vector3f(90.0F, 0.0F, 0.0F), -1, new Vector3f());
        check(helper, BodyMath.armDirection(ahead.x, ahead.y, ahead.z, new Vector3f()).distance(0.0F, 0.0F, 1.0F) < 1.0e-3F,
                "raised 90 is straight ahead");
        Vector3f rightOut = BodyMath.poseArm(new Vector3f(0.0F, 90.0F, 0.0F), -1, new Vector3f());
        check(helper, BodyMath.armDirection(rightOut.x, rightOut.y, rightOut.z, new Vector3f()).distance(-1.0F, 0.0F, 0.0F) < 1.0e-3F,
                "the right arm spreads to the right");
        Vector3f leftOut = BodyMath.poseArm(new Vector3f(0.0F, 90.0F, 0.0F), 1, new Vector3f());
        check(helper, BodyMath.armDirection(leftOut.x, leftOut.y, leftOut.z, new Vector3f()).distance(1.0F, 0.0F, 0.0F) < 1.0e-3F,
                "the left arm spreads to the left");
        // A thing too high for the arm: the body rises for it, as on tiptoe, and not for a thing within reach.
        BodyMath.Reach high = BodyMath.solve(new Vector3f(-6.0F, 36.0F, 4.0F), -1, HIP, 0.0F, 0.0F, 0.0F, MAX_LEAN, MAX_TWIST, 0.75F,
                1.3F, 6.0F, null, new BodyMath.Reach());
        check(helper, high.rise > 3.0F && high.rise <= 6.0F, "it rises for a thing overhead: " + high.rise);
        BodyMath.Reach low = BodyMath.solve(new Vector3f(-6.0F, 15.0F, 6.0F), -1, HIP, 0.0F, 0.0F, 0.0F, MAX_LEAN, MAX_TWIST, 0.75F,
                1.3F, 6.0F, null, new BodyMath.Reach());
        check(helper, low.rise == 0.0F, "and stays down for one within reach: " + low.rise);
        // A pot ahead whose rim is at the shoulders' height, the hand in it: the body rises so that less of the arm goes through
        // the pot's wall.
        BodyMath.Obstacle pot = (from, to) -> BodyMath.insideBox(from.x(), from.y(), from.z(), to.x(), to.y(), to.z(), -12.0, 14.0,
                7.0, 12.0, 23.0, 19.0);
        Vector3f inPot = new Vector3f(-6.0F, 22.0F, 13.0F);
        BodyMath.Reach walled = BodyMath.solve(inPot, -1, HIP, 0.0F, 0.0F, 0.0F, MAX_LEAN, MAX_TWIST, 0.75F, 1.3F, 0.0F, pot,
                new BodyMath.Reach());
        BodyMath.Reach over = BodyMath.solve(inPot, -1, HIP, 0.0F, 0.0F, 0.0F, MAX_LEAN, MAX_TWIST, 0.75F, 1.3F, 6.0F, pot,
                new BodyMath.Reach());
        float through = pot.inside(walled.shoulder, BodyMath.wrist(walled.shoulder, inPot, new Vector3f()));
        float cleared = pot.inside(over.shoulder, BodyMath.wrist(over.shoulder, inPot, new Vector3f()));
        check(helper, over.rise > 0.5F && cleared < through - 0.5F,
                "it rises to come into a pot from above: rise " + over.rise + ", arm in the wall " + cleared + " against " + through);
        check(helper, Math.abs(BodyMath.insideBox(0.0, 0.0, -2.0, 0.0, 0.0, 4.0, -1.0, -1.0, 0.0, 1.0, 1.0, 1.0) - 1.0F) < 1.0e-4F,
                "a line through a box is in it for the box's depth");
        // One play of a gesture starts and ends at rest and has no jolt on the way.
        check(helper, BodyMath.strokeEnvelope(0.0F) == 0.0F && BodyMath.strokeEnvelope(1.0F) == 0.0F, "a gesture starts and ends at rest");
        float peak = 0.0F;
        for (float t = 0.0F; t <= 1.0F; t += 0.01F) {
            peak = Math.max(peak, BodyMath.strokeEnvelope(t));
        }
        check(helper, peak > 0.9F && peak <= 1.0F, "and gets to its far point without going past it: " + peak);
        helper.succeed();
    }

    /**
     * No arm goes through the torso or the head: arms crossed over the head go up beside it, hands together before the chest stay
     * together, and an arm that is clear is left as it is.
     */
    @GameTest(template = "empty")
    public static void armsStayOutOfTheTorsoAndHead(GameTestHelper helper) {
        Quaternionf upright = new Quaternionf();
        Vector3f origin = new Vector3f();
        Vector3f rightShoulder = new Vector3f(-5.0F, 2.0F, 0.0F);
        // [raise, out, twist] for the right arm, and whether it starts through the body.
        Object[][] poses = {
                {new Vector3f(6.0F, 8.0F, 0.0F), false}, // hanging a little out
                {new Vector3f(70.0F, 0.0F, -20.0F), false}, // held out before the chest
                {new Vector3f(160.0F, 30.0F, 0.0F), true}, // raised and turned in over the head
                {new Vector3f(172.0F, 38.0F, 0.0F), true},
                {new Vector3f(40.0F, 0.0F, -40.0F), true}, // hands together at the belly, the forearm in it
                {new Vector3f(10.0F, -40.0F, 0.0F), true}}; // swung in across the body
        for (Object[] pose : poses) {
            Vector3f angles = BodyMath.poseArm((Vector3f) pose[0], -1, new Vector3f());
            Quaternionf arm = BodyMath.modelRotation(angles.x, angles.y, angles.z, new Quaternionf());
            Quaternionf before = new Quaternionf(arm);
            boolean moved = BodyMath.clearArm(arm, rightShoulder, -1, BodyMath.ARM_LENGTH, upright, origin, upright, origin);
            check(helper, moved == (Boolean) pose[1], "the arm at " + pose[0] + (moved ? " was moved" : " was left"));
            check(helper, !BodyMath.clearArm(new Quaternionf(arm), rightShoulder, -1, BodyMath.ARM_LENGTH, upright, origin, upright, origin),
                    "the arm at " + pose[0] + " is clear afterwards");
            Vector3f was = before.transform(new Vector3f(0.0F, 1.0F, 0.0F));
            Vector3f now = arm.transform(new Vector3f(0.0F, 1.0F, 0.0F));
            check(helper, Math.signum(was.y) == Math.signum(now.y) || Math.abs(was.y) < 0.3F,
                    "the arm at " + pose[0] + " still points up or down as it did: " + was + " -> " + now);
        }
        // Hands together at the belly stay before the body, not out at the sides.
        Vector3f together = BodyMath.poseArm(new Vector3f(40.0F, 0.0F, -40.0F), -1, new Vector3f());
        Quaternionf arm = BodyMath.modelRotation(together.x, together.y, together.z, new Quaternionf());
        BodyMath.clearArm(arm, rightShoulder, -1, BodyMath.ARM_LENGTH, upright, origin, upright, origin);
        Vector3f hand = arm.transform(new Vector3f(-1.0F, BodyMath.ARM_LENGTH, 0.0F)).add(rightShoulder);
        check(helper, hand.x > -4.0F && hand.z < -4.0F, "hands together stay before the belly: " + hand);
        // An arm turned slowly into the body slides along it: the hand never jumps between two frames a little apart.
        Vector3f last = null;
        float jump = 0.0F;
        for (float in = -20.0F; in >= -45.0F; in -= 0.25F) {
            Vector3f sweep = BodyMath.poseArm(new Vector3f(40.0F, 0.0F, in), -1, new Vector3f());
            Quaternionf swept = BodyMath.modelRotation(sweep.x, sweep.y, sweep.z, new Quaternionf());
            BodyMath.clearArm(swept, rightShoulder, -1, BodyMath.ARM_LENGTH, upright, origin, upright, origin);
            Vector3f palm = swept.transform(new Vector3f(-1.0F, BodyMath.ARM_LENGTH, 0.0F)).add(rightShoulder);
            if (last != null) {
                jump = Math.max(jump, palm.distance(last));
            }
            last = palm;
        }
        // Sliding round the body's corner it goes a few times as fast as the turn: a jump from one face to the other is pixels.
        check(helper, jump < 0.5F, "an arm swept into the body slides along it, its hand jumped " + jump + " px");
        helper.succeed();
    }

    /** The scene's {@code player} block: defaults, a scene's own poses and gestures, and typos reported. */
    @GameTest(template = "empty")
    public static void playerOptionsAreData(GameTestHelper helper) {
        PlayerOptions plain = parse("{}").result().orElseThrow().player();
        check(helper, plain.walk().sit().isEmpty() && !plain.reach().tool().holdItems(), "no sitting and nothing held by default");
        PlayerOptions sits = parse("{\"player\": {\"walk\": {\"sit\": {\"poses\": \"sit_a*2,sit_b\", \"out\": 6, \"face\": 50}},"
                + " \"reach\": {\"tool\": {\"hold_items\": true}, \"strain\": {\"gesture\": \"high\"}}}}")
                .result().orElseThrow().player();
        check(helper, sits.walk().sit().map(sit -> sit.out() == 6.0F && sit.face() == 50.0F && sit.getUp().isEmpty()).orElse(false)
                && sits.reach().tool().holdItems() && sits.reach().strain().map(strain -> strain.gesture().equals("high")
                && strain.toes() == 0.9F).orElse(false) && plain.reach().strain().isEmpty(),
                "walk.sit, tool.hold_items and reach.strain are read");
        check(helper, plain.animation() && plain.self() == PlayerOptions.Self.HIDDEN && plain.walk().enabled(),
                "a scene without the block is animated, the player's own body hidden");
        check(helper, plain.fit() == PlayerOptions.Fit.REQUIRED
                && parse("{\"player\": {\"fit\": \"any\"}}").result().orElseThrow().player().fit() == PlayerOptions.Fit.ANY
                && PlayerOptions.builder().fit(PlayerOptions.Fit.ANY).build().fit() == PlayerOptions.Fit.ANY,
                "the model works only where the station fits it, unless the scene says everywhere");
        check(helper, plain.gestureFor(PlayerOptions.CLICK, "lid").filter("press"::equals).isPresent()
                && plain.gestureFor(PlayerOptions.POUR, null).filter("pour"::equals).isPresent(), "actions have default gestures");
        check(helper, plain.gesture("stir").filter(PlayerGesture::hold).isPresent() && plain.pose("work").isPresent(),
                "the built-in gestures and poses are there");
        PlayerOptions own = parse("""
                {"player": {"self": "hands", "idle": "bent", "hide_held": false,
                  "walk": {"max_distance": 2.5, "stand": [8, 0, 26]},
                  "reach": {"arm": "left", "max_stretch": 1.5, "rest_right": [4, 16, 2]},
                  "poses": {"bent": {"body": [20, 0, 0], "left_arm": [40, 10, 0]}},
                  "gestures": {"hammer": {"seconds": 0.5, "move": [0, -4, 0], "pose": "bent"},
                               "stir": {"hold": true, "circle": 5, "period": 1.2}},
                  "on": {"click": "none", "click@anvil": "hammer", "stroke": "stir"}}}
                """).result().orElseThrow().player();
        check(helper, plain.gestureFor(PlayerOptions.POCKET_OUT, null).flatMap(plain::gesture).filter(PlayerGesture::pocket).isPresent()
                && plain.gestureFor(PlayerOptions.POCKET_IN, null).flatMap(plain::gesture).filter(PlayerGesture::pocket).isPresent()
                && !plain.gesture("take").orElseThrow().pocket(), "what comes out of the inventory or goes into it passes the pocket");
        check(helper, parse("{\"player\": {\"gestures\": {\"belt\": {\"pocket\": true, \"seconds\": 1.2}}, \"on\": {\"pocket_in\": \"belt\","
                + " \"pocket_out\": \"none\"}}}").result().map(scene -> scene.player())
                .filter(read -> read.gesture("belt").orElseThrow().pocket() && read.gestureFor(PlayerOptions.POCKET_OUT, null).isEmpty())
                .isPresent(), "a scene's own pocket gesture, and none");
        check(helper, own.self() == PlayerOptions.Self.HANDS && !own.hideHeld() && own.walk().stand().isPresent()
                && own.walk().maxDistance() == 2.5F && own.reach().restRight().isPresent(), "the block is read");
        check(helper, own.pose("bent").map(PlayerPose::body).filter(body -> body.x() == 20.0F).isPresent(), "a scene's own pose");
        check(helper, own.gestureFor(PlayerOptions.CLICK, "lid").isEmpty(), "\"none\" plays nothing");
        check(helper, own.gestureFor(PlayerOptions.CLICK, "anvil").filter("hammer"::equals).isPresent(), "a gesture for one node");
        check(helper, own.gesture("stir").filter(stir -> stir.circle() == 5.0F).isPresent(), "a scene's gesture replaces the built-in one");
        check(helper, own.gestureFor(PlayerOptions.TAKE, null).filter("take"::equals).isPresent(), "what is not named keeps its default");
        check(helper, parse("{\"player\": {\"idle\": \"sleeping\"}}").error().isPresent(), "an idle pose that does not exist");
        check(helper, parse("{\"player\": {\"on\": {\"click\": \"hamer\"}}}").error().isPresent(), "a gesture that does not exist");
        check(helper, parse("{\"player\": {\"on\": {\"clack\": \"press\"}}}").error().isPresent(), "an action that does not exist");
        check(helper, parse("{\"player\": {\"gestures\": {\"a\": {\"pose\": \"nowhere\"}}}}").error().isPresent(),
                "a gesture's pose that does not exist");
        check(helper, parse("{\"player\": {\"reach\": {\"max_strech\": 2}}}").error().isPresent(), "a misspelt field");
        // A scene built in code says the same things.
        PlayerOptions built = PlayerOptions.builder().self(PlayerOptions.Self.BODY).on(PlayerOptions.CLICK, "anvil", "wave")
                .gesture("tap", PlayerGesture.once(0.2F, 0.0F, -1.0F, 0.0F)).on(PlayerOptions.PRESS, "tap").build();
        check(helper, built.gestureFor(PlayerOptions.CLICK, "anvil").filter("wave"::equals).isPresent()
                && built.gestureFor(PlayerOptions.PRESS, null).filter("tap"::equals).isPresent(), "the builder");
        boolean refused = false;
        try {
            PlayerOptions.builder().on(PlayerOptions.CLICK, "nothing_like_it").build();
        } catch (RuntimeException e) {
            refused = true;
        }
        check(helper, refused, "the builder refuses what a scene file would");
        helper.succeed();
    }

    /** A grip says where on a node the hand holds it: read short and long, and refused for a node the scene has not. */
    @GameTest(template = "empty")
    public static void gripsAreData(GameTestHelper helper) {
        PlayerOptions player = parse("""
                {"nodes": [{"id": "ladle"}, {"id": "hammer"}, {"id": "pin"}],
                 "player": {"grips": {"ladle": [4.5, 15.5, 0],
                                      "hammer": {"at": [0, 7, 12], "when": "shown"},
                                      "pin": {"at": [-6, 1, 0], "other": [6, 1, 0]}}}}
                """).result().orElseThrow().player();
        PlayerGrip ladle = player.grip("ladle").orElseThrow();
        check(helper, ladle.at().x() == 4.5F && ladle.at().y() == 15.5F && ladle.other().isEmpty() && ladle.when() == PlayerGrip.When.WORKED,
                "a grip written as a point: one hand, while the node is worked");
        check(helper, player.grip("hammer").filter(grip -> grip.when() == PlayerGrip.When.SHOWN && grip.at().z() == 12.0F).isPresent(),
                "a grip held whenever its node shows");
        check(helper, player.grip("pin").flatMap(PlayerGrip::other).filter(other -> other.x() == 6.0F).isPresent(), "a grip for both hands");
        check(helper, player.grip("pot").isEmpty() && player.grip(null).isEmpty(), "a node without a grip has none");
        check(helper, PlayerGrip.CODEC.encodeStart(JsonOps.INSTANCE, ladle).result().filter(JsonElement::isJsonArray).isPresent()
                && PlayerGrip.CODEC.encodeStart(JsonOps.INSTANCE, player.grip("pin").orElseThrow()).result()
                .filter(JsonElement::isJsonObject).isPresent(), "a grip is written back as it was read");
        check(helper, parse("{\"nodes\": [{\"id\": \"ladle\"}], \"player\": {\"grips\": {\"laddle\": [0, 1, 0]}}}").error()
                .isPresent(), "a grip for a node the scene has not");
        check(helper, parse("{\"nodes\": [{\"id\": \"ladle\"}], \"player\": {\"grips\": {\"ladle\": {\"att\": [0, 1, 0]}}}}")
                .error().isPresent(), "a misspelt field of a grip");
        PlayerOptions built = PlayerOptions.builder().grip("ladle", PlayerGrip.at(4.5F, 15.5F, 0.0F).withOther(0.0F, 12.0F, 0.0F)
                .when(PlayerGrip.When.SHOWN)).build();
        check(helper, built.grip("ladle").filter(grip -> grip.other().isPresent() && grip.when() == PlayerGrip.When.SHOWN).isPresent(),
                "the builder");
        helper.succeed();
    }

    /** A body that rose to its work stays up through one action and between two things; it comes down when less is asked for long. */
    @GameTest(template = "empty")
    public static void aRisenBodyStaysUp(GameTestHelper helper) {
        BodyMath.Standing standing = new BodyMath.Standing();
        check(helper, standing.reach(2.0F, false, 0.05F) == 0.0F, "a height too small to fetch a stool for is not taken");
        check(helper, standing.reach(8.0F, false, 0.05F) == 8.0F, "it goes up at once");
        for (int frame = 0; frame < 20; frame++) {
            standing.reach(2.0F, false, 0.05F);
        }
        check(helper, standing.height() == 8.0F, "a second of asking for less does not bring it down");
        check(helper, standing.reach(8.0F, false, 0.05F) == 8.0F, "and asking for it again starts the wait anew");
        for (int frame = 0; frame < 200; frame++) {
            standing.reach(2.0F, true, 0.05F);
        }
        check(helper, standing.height() == 8.0F, "nor does a whole action with a thing in the hand, however low the hand goes");
        float seconds = 0.0F;
        while (standing.reach(4.0F, false, 0.05F) > 4.0F && seconds < 10.0F) {
            seconds += 0.05F;
        }
        check(helper, Math.abs(seconds - BodyMath.RISE_HOLDS) < 0.11F, "less asked for long enough does: after " + seconds + " s");
        check(helper, standing.reach(6.0F, true, 0.05F) == 6.0F, "more is given at once, a thing in the hand or not");
        standing.reset();
        check(helper, standing.height() == 0.0F, "a body that may not rise stands on the ground");
        helper.succeed();
    }

    /** An arm is not held up before the face: the body goes up to a thing at the height of its head, and a hand keeps off it. */
    @GameTest(template = "empty")
    public static void theArmKeepsOutOfTheFace(GameTestHelper helper) {
        Vector3f hip = new Vector3f(0.0F, BodyMath.HIP_HEIGHT, 0.0F);
        BodyMath.Reach reach = new BodyMath.Reach();
        float lean = (float) Math.toRadians(28.0);
        float twist = (float) Math.toRadians(25.0);
        BodyMath.solve(new Vector3f(-3.0F, 31.0F, 8.0F), -1, hip, 0.0F, 0.0F, 0.0F, lean, twist, 0.75F, 1.35F, 10.0F, null, reach);
        check(helper, reach.rise >= 5.0F, "a thing before the face brings the body up: " + reach.rise);
        BodyMath.solve(new Vector3f(-5.0F, 17.0F, 9.0F), -1, hip, 0.0F, 0.0F, 0.0F, lean, twist, 0.75F, 1.35F, 10.0F, null, reach);
        check(helper, reach.rise < BodyMath.RISE_LEAST, "a thing on a table top does not: " + reach.rise);
        // A tool in the fist over a table top 2 px under the hand: tipped down only as far as its tip stays over the top.
        BodyMath.Obstacle table = (from, to) -> {
            float low = Math.min(from.y(), to.y());
            return low >= 16.0F ? 0.0F : Math.min(from.distance(to), (16.0F - low) / Math.max(Math.abs(to.y() - from.y()), 1.0e-3F) * from.distance(to));
        };
        Vector3f fist = new Vector3f(-5.0F, 18.0F, 9.0F);
        float tipped = BodyMath.toolPitch(35.0F, fist, BodyMath.TOOL_LENGTH, table);
        check(helper, BodyMath.toolPitch(35.0F, new Vector3f(-5.0F, 15.0F, 9.0F), BodyMath.TOOL_LENGTH, table) == -BodyMath.TOOL_HANGS,
                "a hand down on the board holds it level, not up");
        check(helper, tipped < 35.0F && fist.y - Math.sin(Math.toRadians(tipped + BodyMath.TOOL_HANGS)) * BodyMath.TOOL_LENGTH >= 15.7F,
                "a blade stays over the board: " + tipped);
        check(helper, BodyMath.toolPitch(35.0F, fist, BodyMath.TOOL_LENGTH, null) == 35.0F
                && BodyMath.toolPitch(-12.0F, fist, BodyMath.TOOL_LENGTH, table) == -12.0F, "and is left alone where nothing is in its way");
        Vector3f head = new Vector3f(0.0F, 28.0F, 0.0F);
        Vector3f hand = BodyMath.clearOfHead(new Vector3f(-1.0F, 27.0F, 4.0F), head, 9.5F);
        check(helper, Math.abs(hand.distance(head) - 9.5F) < 0.01F && hand.z > 4.0F, "a hand too near the head is moved out, the way it lay");
        Vector3f far = BodyMath.clearOfHead(new Vector3f(-5.0F, 17.0F, 9.0F), head, 9.5F);
        check(helper, far.equals(-5.0F, 17.0F, 9.0F), "one that is clear stays");
        check(helper, Math.abs(BodyMath.fromLine(new Vector3f(0.0F, 5.0F, 0.0F), new Vector3f(-3.0F, 0.0F, 0.0F), new Vector3f(3.0F, 0.0F, 0.0F))
                - 5.0F) < 1.0e-4F, "how far a point is from a stretch");
        helper.succeed();
    }

    /** A station fits the model when its work is neither too high nor too low for the arm: else the model is left alone. */
    @GameTest(template = "empty")
    public static void theModelWorksOnlyWhereItFits(GameTestHelper helper) {
        float standing = BodyMath.HIP_HEIGHT + BodyMath.SHOULDER_RISE;
        check(helper, BodyMath.inReach(17.0F, standing, 1.35F, 10.0F), "a table top fits");
        check(helper, BodyMath.inReach(24.0F, standing, 1.35F, 10.0F), "a pot on a stove fits");
        check(helper, BodyMath.inReach(6.4F, standing, 1.35F, 10.0F), "a low stand on the floor fits a body that bows");
        check(helper, !BodyMath.inReach(51.0F, standing, 1.35F, 10.0F), "work three blocks up does not");
        check(helper, !BodyMath.inReach(-8.0F, standing, 1.35F, 10.0F), "nor work under the feet");
        check(helper, BodyMath.inReach(1.0F, standing, 1.35F, 10.0F) && BodyMath.inReach(0.0F, standing, 1.0F, 0.0F),
                "a board laid on the floor the body stands on always fits");
        check(helper, !BodyMath.inReach(36.0F, standing, 1.35F, 0.0F) && BodyMath.inReach(36.0F, standing, 1.35F, 10.0F),
                "what a body that may rise gets to, one that may not does not");
        float sitting = standing - 10.0F;
        check(helper, BodyMath.inReach(2.7F, sitting, 1.35F, 10.0F) && BodyMath.inReach(24.5F, sitting, 1.35F, 10.0F),
                "a body that sits reaches the floor and a block higher");
        check(helper, !BodyMath.inReach(41.6F, sitting, 1.35F, 10.0F), "but not two blocks higher");
        helper.succeed();
    }

    /**
     * The way to the model's place: straight where it is free, round a corner of the station's block for a player beside or
     * behind it and round a post, over a step, and none over a pit or to a place walled in.
     */
    @GameTest(template = "box")
    public static void theModelFindsItsWayRound(GameTestHelper helper) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                helper.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
            }
        }
        BlockPos station = new BlockPos(3, 2, 3);
        helper.setBlock(station, Blocks.FURNACE);
        BlockPos absolute = helper.absolutePos(station);
        Vec3 centre = Vec3.atBottomCenterOf(absolute);
        // Before the south side, as a scene's camera on that side asks.
        double spotX = centre.x;
        double spotZ = centre.z + 0.5 + 0.14 + 2.0 / 16.0;
        net.minecraft.world.level.Level level = helper.getLevel();

        StandWay.Way front = StandWay.find(level, null, centre.add(0.3, 0.0, 2.2), spotX, spotZ, centre, 6.5);
        check(helper, front != null && front.corners().isEmpty(), "from before the block the way is straight");
        check(helper, front != null && Math.abs(front.end().y - centre.y) < 1.0e-6, "and ends on the floor");

        StandWay.Way beside = StandWay.find(level, null, centre.add(2.0, 0.0, 0.0), spotX, spotZ, centre, 6.5);
        check(helper, beside != null, "from beside the block there is a way");

        check(helper, StandWay.straight(level, null, centre.add(0.0, 0.0, -2.0), spotX, spotZ) == null, "not straight through the block");
        StandWay.Way behind = StandWay.find(level, null, centre.add(0.0, 0.0, -2.0), spotX, spotZ, centre, 6.5);
        check(helper, behind != null && behind.corners().size() == 2, "from behind the block the way goes round two corners");
        if (behind != null) {
            for (Vec3 corner : behind.corners()) {
                check(helper, Math.abs(corner.x - centre.x) > 0.7 && Math.abs(corner.z - centre.z) > 0.7, "clear of the block");
            }
        }
        check(helper, StandWay.find(level, null, centre.add(0.0, 0.0, -2.0), spotX, spotZ, centre, 3.0) == null,
                "but not when it would be longer than the model may walk");

        // A player in a jump: no ground under the first step from up there, but the way starts on the ground under them.
        Vec3 jumping = centre.add(0.3, 1.2, 2.2);
        check(helper, StandWay.find(level, null, jumping, spotX, spotZ, centre, 6.5) == null, "from the top of a jump there is no step");
        Vec3 landed = StandWay.onGround(level, null, jumping, 3.0);
        check(helper, Math.abs(landed.y - centre.y) < 1.0e-6 && StandWay.find(level, null, landed, spotX, spotZ, centre, 6.5) != null,
                "from the ground under the jump there is");

        // A post right in the way: round it by a corner.
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.OAK_FENCE);
        StandWay.Way post = StandWay.find(level, null, centre.add(2.2, 0.0, 1.7), spotX, spotZ, centre, 6.5);
        check(helper, StandWay.straight(level, null, centre.add(2.2, 0.0, 1.7), spotX, spotZ) == null, "a post stops the straight way");
        check(helper, post != null && !post.corners().isEmpty(), "and the model goes round it");
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.AIR);

        // A slab to step on and off.
        helper.setBlock(new BlockPos(3, 2, 5), Blocks.STONE_SLAB);
        StandWay.Way step = StandWay.find(level, null, centre.add(0.0, 0.0, 2.6), spotX, spotZ, centre, 6.5);
        check(helper, step != null && Math.abs(step.end().y - centre.y) < 1.0e-6, "a slab on the way is stepped over");
        helper.setBlock(new BlockPos(3, 2, 5), Blocks.AIR);

        // No ground before the block: no place there.
        for (int x = 2; x <= 4; x++) {
            for (int y = 0; y <= 1; y++) {
                helper.setBlock(new BlockPos(x, y, 4), Blocks.AIR);
            }
        }
        check(helper, StandWay.find(level, null, centre.add(0.3, 0.0, 2.2), spotX, spotZ, centre, 6.5) == null,
                "nobody stands over a pit");
        for (int x = 2; x <= 4; x++) {
            for (int y = 0; y <= 1; y++) {
                helper.setBlock(new BlockPos(x, y, 4), Blocks.STONE);
            }
        }

        // A wall before the block: no room there.
        helper.setBlock(new BlockPos(3, 2, 4), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
        check(helper, StandWay.find(level, null, centre.add(0.3, 0.0, 2.6), spotX, spotZ, centre, 6.5) == null, "nor in a wall");
        helper.succeed();
    }

    /** The messages: a model's state is small and comes back as sent; the features come beside the station types, not in them. */
    @GameTest(template = "empty")
    public static void bodyMessagesRoundTrip(GameTestHelper helper) {
        BodyState state = new BodyState(true, true, new Vector3f(7.25F, 16.5F, -3.0F), "stir", "press", 200);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        new Packets.BodyUpdate(new BlockPos(1, 2, 3), state).write(buf);
        check(helper, buf.readableBytes() <= 32, "a model's state is small: " + buf.readableBytes() + " bytes");
        check(helper, Packets.readClient(buf) instanceof Packets.BodyUpdate update && update.body().isNear(state, 0.05F)
                && buf.readableBytes() == 0, "an update round trip");
        // A thing held by its grip: the node's name goes along, and how the scene stands for those the server tells nothing of.
        BodyState holding = state.withGrip("ladle");
        new Packets.BodyUpdate(new BlockPos(1, 2, 3), Direction.EAST, -30, holding).write(buf);
        check(helper, buf.readableBytes() <= 40, "a model's state with a grip is small: " + buf.readableBytes() + " bytes");
        check(helper, Packets.readClient(buf) instanceof Packets.BodyUpdate update && update.body().grip().equals("ladle")
                && update.body().holds() && update.facing() == Direction.EAST && update.turn() == -30 && buf.readableBytes() == 0,
                "a grip round trip");
        new Packets.BodyRelay(BlockPos.ZERO, UUID.randomUUID(), Direction.WEST, 45, holding).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.BodyRelay relay && relay.body().isNear(holding, 0.05F)
                && relay.facing() == Direction.WEST && relay.turn() == 45 && buf.readableBytes() == 0, "a relayed grip round trip");
        check(helper, !holding.isNear(state, 0.05F) && !holding.isNear(state.withGrip("spoon"), 0.05F),
                "a hand that holds another thing, or none, is another state");
        check(helper, !new BodyState(true, false, new Vector3f(), "", "", 0).withGrip("ladle").holds(), "a resting hand holds nothing");
        check(helper, !state.withGrip("x".repeat(80)).isPlausible(), "a name too long dropped");
        new Packets.BodyRelay(BlockPos.ZERO, UUID.randomUUID(), BodyState.NONE).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.BodyRelay relay && !relay.body().active() && buf.readableBytes() == 0,
                "a model gone back round trip");
        new Packets.Hello(BodyState.FEATURE).write(buf);
        check(helper, Packets.readClient(buf) instanceof Packets.Hello hello && hello.features() == BodyState.FEATURE, "hello round trip");
        new Packets.Features(BodyState.FEATURE).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.Features named && named.features() == BodyState.FEATURE
                && buf.readableBytes() == 0, "the server names its features");
        // The station types go out as a client of before reads them: a byte more and the game drops its connection.
        new Packets.Stations(List.of(DiegesisMod.id("a"))).write(buf);
        RegistryFriendlyByteBuf before = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        before.writeByte(16);
        before.writeCollection(List.of(DiegesisMod.id("a")), FriendlyByteBuf::writeResourceLocation);
        check(helper, buf.equals(before), "the station types are sent as before");
        check(helper, Packets.readServer(buf) instanceof Packets.Stations stations && stations.types().size() == 1
                && buf.readableBytes() == 0, "the station types round trip");
        check(helper, !new BodyState(true, true, new Vector3f(Float.NaN), "", "", 0).isPlausible(), "NaN dropped");
        check(helper, !new BodyState(true, true, new Vector3f(5000.0F), "", "", 0).isPlausible(), "far away dropped");
        helper.succeed();
    }

    /** The server keeps what a working player's model does for those who come later, within a budget, and forgets it as they leave. */
    @GameTest(template = "box")
    public static void theServerPassesModelsOn(GameTestHelper helper) {
        ModGameTests.testStation();
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, Blocks.LODESTONE);
        BlockPos absolute = helper.absolutePos(pos);
        ServerPlayer worker = mockPlayer(helper);
        ServerPlayer watcher = mockPlayer(helper);
        try {
            StationManager manager = StationManager.get(helper.getLevel().getServer());
            Vec3 beside = Vec3.atBottomCenterOf(absolute.south(2));
            worker.teleportTo(beside.x, beside.y, beside.z);
            watcher.teleportTo(beside.x + 1.0, beside.y, beside.z);
            BodyState reaching = new BodyState(true, true, new Vector3f(8.0F, 16.0F, 8.0F), "", "", 0);
            manager.handle(worker, new Packets.BodyUpdate(absolute, reaching));
            check(helper, manager.bodyOf(worker).isEmpty(), "nothing is kept of a player who works nowhere");
            // A station the server runs nothing of (over a block's own menu): passed on from beside its block, and no further.
            check(helper, manager.ownBody(worker).filter(absolute::equals).isPresent(), "a model at a station of the client's own");
            manager.handle(worker, new Packets.BodyUpdate(absolute.north(40), reaching));
            check(helper, manager.ownBody(worker).filter(absolute::equals).isPresent(), "not at a block far from the player");
            manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
            check(helper, manager.ownBody(worker).isEmpty(), "gone when it goes back");
            manager.handle(worker, new Packets.BodyUpdate(absolute, Direction.NORTH, 90, reaching));
            check(helper, manager.ownBody(worker).isEmpty(), "not with a scene turned further than a scene turns");
            manager.handle(worker, new Packets.BodyUpdate(absolute, reaching));
            check(helper, manager.openWithoutChannelCheck(worker, absolute), "opened");
            check(helper, !manager.hasFeature(watcher, BodyState.FEATURE), "a client that never said so reads no models");
            manager.handle(watcher, new Packets.Hello(BodyState.FEATURE));
            check(helper, manager.hasFeature(watcher, BodyState.FEATURE), "one that said so does");
            manager.handle(worker, new Packets.BodyUpdate(absolute.above(5), reaching));
            check(helper, manager.bodyOf(worker).isEmpty(), "an update for another place is dropped");
            manager.handle(worker, new Packets.BodyUpdate(absolute, new BodyState(true, true, new Vector3f(Float.NaN), "", "", 0)));
            check(helper, manager.bodyOf(worker).isEmpty(), "an update that makes no sense is dropped");
            manager.handle(worker, new Packets.BodyUpdate(absolute, reaching));
            check(helper, manager.bodyOf(worker).filter(body -> body.isNear(reaching, 0.01F)).isPresent(), "the model's state is kept");
            check(helper, manager.ownBody(worker).isEmpty(), "the server's own station takes the model over");
            // A second's budget: what comes over it is dropped, the last one within it stays.
            for (int beat = 1; beat <= 60; beat++) {
                manager.handle(worker, new Packets.BodyUpdate(absolute, new BodyState(true, false, new Vector3f(), "", "press", beat)));
            }
            int kept = manager.bodyOf(worker).orElseThrow().beat();
            check(helper, kept > 0 && kept < 30, "updates over the budget are dropped: " + kept);
            manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
            manager.close(worker, false);
            check(helper, manager.bodyOf(worker).isEmpty(), "nothing is kept of one who left");
        } finally {
            DiegesisMod.onPlayerLogout(worker);
            DiegesisMod.onPlayerLogout(watcher);
        }
        helper.succeed();
    }

    /**
     * A model at a station the server runs nothing of goes back when its player's client says so, however much that client
     * said before: a leave is not counted against the second's budget, and the budget is a second's with no station of the
     * server's own open anywhere (it was refilled only while one was: at a block's own menu every message after the
     * twentieth was dropped, the leave with them, and the model stayed).
     */
    @GameTest(template = "box")
    public static void aModelSentBackGoesBack(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, Blocks.CRAFTING_TABLE);
        BlockPos absolute = helper.absolutePos(pos);
        ServerPlayer worker = mockPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        Vec3 beside = Vec3.atBottomCenterOf(absolute.south(2));
        worker.teleportTo(beside.x, beside.y, beside.z);
        for (int beat = 1; beat <= 60; beat++) {
            manager.handle(worker, new Packets.BodyUpdate(absolute, new BodyState(true, false, new Vector3f(), "", "press", beat)));
        }
        if (manager.ownBody(worker).isEmpty()) {
            DiegesisMod.onPlayerLogout(worker);
            helper.fail("a model at a block's own menu");
        }
        manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
        boolean left = manager.ownBody(worker).isEmpty();
        helper.runAfterDelay(45, () -> {
            try {
                check(helper, left, "a leave over the second's budget is passed on");
                manager.handle(worker, new Packets.BodyUpdate(absolute, new BodyState(true, false, new Vector3f(), "", "", 0)));
                check(helper, manager.ownBody(worker).isPresent(), "the budget is a second's");
                manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
                check(helper, manager.ownBody(worker).isEmpty(), "gone when it goes back");
            } finally {
                DiegesisMod.onPlayerLogout(worker);
            }
            helper.succeed();
        });
    }

    /**
     * The server sends such a model back itself once its player cannot be working there (dead, carried off, in another
     * level, the block gone, at a station of the server's own), shows one still at work to a player who comes to see its
     * block later, and again to one who went away and came back; and a client tells a leave at once.
     */
    @GameTest(template = "box", timeoutTicks = 200)
    public static void aModelWhosePlayerIsGoneGoesBack(GameTestHelper helper) {
        ModGameTests.testStation();
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, Blocks.CRAFTING_TABLE);
        helper.setBlock(pos.east(2), Blocks.LODESTONE);
        BlockPos absolute = helper.absolutePos(pos);
        ServerPlayer worker = mockPlayer(helper);
        ServerPlayer watcher = mockPlayer(helper);
        StationManager manager = StationManager.get(helper.getLevel().getServer());
        Vec3 beside = Vec3.atBottomCenterOf(absolute.south(2));
        BodyState working = new BodyState(true, false, new Vector3f(), "", "", 0);
        net.minecraft.server.level.ServerLevel nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        // Each step sees what the server's tick made of the one before, then sets up its own.
        Runnable start = () -> {
            worker.teleportTo(beside.x, beside.y, beside.z);
            manager.handle(worker, new Packets.BodyUpdate(absolute, working));
            check(helper, manager.ownBody(worker).isPresent(), "a model at a block's own menu");
        };
        List<Runnable> steps = List.of(start, () -> {
            check(helper, manager.ownBody(worker).isPresent(), "it stays while its player works");
            worker.setHealth(0.0F);
        }, () -> {
            check(helper, manager.ownBody(worker).isEmpty(), "a dead player's model goes back");
            worker.setHealth(20.0F);
            start.run();
            worker.teleportTo(beside.x + 30.0, beside.y, beside.z);
        }, () -> {
            check(helper, manager.ownBody(worker).isEmpty(), "the model of a player carried off goes back");
            start.run();
            helper.setBlock(pos, Blocks.AIR);
        }, () -> {
            check(helper, manager.ownBody(worker).isEmpty(), "the model at a block that is gone goes back");
            helper.setBlock(pos, Blocks.CRAFTING_TABLE);
            start.run();
            if (nether != null) {
                worker.setServerLevel(nether);
            } else {
                manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
            }
        }, () -> {
            check(helper, manager.ownBody(worker).isEmpty(), "the model of a player in another level goes back");
            worker.setServerLevel(helper.getLevel());
            start.run();
            check(helper, manager.openWithoutChannelCheck(worker, helper.absolutePos(pos.east(2))), "opened");
        }, () -> {
            check(helper, manager.ownBody(worker).isEmpty(), "the model of a player now at a station of the server's own goes back");
            manager.close(worker, false);
            start.run();
            manager.handle(watcher, new Packets.Hello(BodyState.FEATURE));
            check(helper, manager.showOwnBody(worker, List.of(watcher)) == 1, "shown to one who comes to see the block later");
            check(helper, manager.showOwnBody(worker, List.of(watcher)) == 0, "once");
            check(helper, manager.showOwnBody(worker, List.of()) == 0 && manager.showOwnBody(worker, List.of(watcher)) == 1,
                    "and again to one who went away and came back");
            manager.handle(worker, new Packets.BodyUpdate(absolute, BodyState.NONE));
            check(helper, manager.showOwnBody(worker, List.of(watcher)) == -1, "nothing is shown of one that went back");
            check(helper, BodyState.isDue(working, BodyState.NONE, 0L), "a client tells a leave at once");
            check(helper, !BodyState.isDue(BodyState.NONE, BodyState.NONE, 1000L), "and once");
            BodyState carrying = working.withCarried(net.minecraft.world.item.Items.CARROT);
            check(helper, !BodyState.isDue(working, carrying, 10L) && BodyState.isDue(working, carrying, 80L)
                    && !BodyState.isDue(carrying, carrying, 80L) && BodyState.isDue(carrying, carrying, 120L), "the rest is paced");
            DiegesisMod.onPlayerLogout(worker);
            DiegesisMod.onPlayerLogout(watcher);
            helper.succeed();
        });
        for (int step = 0; step < steps.size(); step++) {
            Runnable run = steps.get(step);
            helper.runAfterDelay(1L + 3L * step, () -> {
                try {
                    run.run();
                } catch (RuntimeException | Error failed) {
                    DiegesisMod.onPlayerLogout(worker);
                    DiegesisMod.onPlayerLogout(watcher);
                    throw failed;
                }
            });
        }
    }

    /**
     * Nothing of the model starts or stops at once: what follows a goal sets off gently and never goes past it, however far
     * the goal jumps; a turn goes the short way round; and a walk sets off and arrives with no pace, a short one slowly, a
     * long one no quicker than its speed.
     */
    @GameTest(template = "box")
    public static void theModelMovesSoftly(GameTestHelper helper) {
        BodyMath.Soft soft = new BodyMath.Soft();
        check(helper, soft.update(3.0F, 0.05F, 1.5F) == 3.0F, "the first goal is where it is");
        soft.snap(0.0F);
        float before = 0.0F;
        float first = 0.0F;
        float quickest = 0.0F;
        for (int frame = 0; frame < 300; frame++) {
            float now = soft.update(1.0F, 0.01F, 1.5F);
            first = frame == 0 ? now : first;
            check(helper, now >= before - 1.0e-5F && now <= 1.0F + 1.0e-4F, "it neither turns back nor goes past: " + now);
            quickest = Math.max(quickest, now - before);
            before = now;
        }
        check(helper, first < quickest * 0.25F, "it sets off gently: " + first + " against " + quickest);
        check(helper, before > 0.999F, "and arrives: " + before);
        // The goal jumps back in the middle of the way: no jump of the value, and it turns round in its own time.
        soft.snap(0.0F);
        for (int frame = 0; frame < 20; frame++) {
            soft.update(1.0F, 0.01F, 1.5F);
        }
        float at = soft.value();
        float after = soft.update(0.0F, 0.01F, 1.5F);
        check(helper, after > at && after - at < 0.05F, "a goal that jumps back does not jerk it: " + at + " to " + after);
        BodyMath.Soft turn = new BodyMath.Soft();
        turn.snap(170.0F);
        check(helper, turn.updateDegrees(-170.0F, 0.2F, 1.25F) > 170.0F, "a turn goes the short way round");

        float step = BodyMath.walkSeconds(1.0F, 3.4F);
        float way = BodyMath.walkSeconds(4.0F, 3.4F);
        check(helper, step >= 0.95F && step <= 1.2F, "a block's way takes about a second: " + step);
        check(helper, 4.0F / way * BodyMath.WALK_PEAK <= 3.4F + 1.0e-3F, "a long way is walked no quicker than its speed: " + way);
        check(helper, BodyMath.walkSeconds(0.02F, 3.4F) >= BodyMath.WALK_LEAST, "the least step is still a step");
        check(helper, BodyMath.walkEase(0.0F) == 0.0F && BodyMath.walkEase(1.0F) == 1.0F && BodyMath.walkEase(0.05F) < 0.002F
                && BodyMath.walkEase(0.95F) > 0.998F && Math.abs(BodyMath.walkEase(0.5F) - 0.5F) < 1.0e-5F,
                "it sets off and arrives with no pace");
        helper.succeed();
    }

    /** The model reads while its player looks into the station's book: which nodes are the book is data, and it goes over the wire. */
    @GameTest(template = "box")
    public static void readingIsData(GameTestHelper helper) {
        com.pockyl.diegesis.api.scene.player.PlayerBook plain = parse("{}").result().orElseThrow().player().book();
        check(helper, plain.enabled() && plain.isBook("book_open") && !plain.isBook("pot") && !plain.isBook(null),
                "a scene that says nothing reads at the node the library's own book is");
        com.pockyl.diegesis.api.scene.player.PlayerBook own = parse("""
                {"nodes": [{"id": "notes"}],
                 "player": {"poses": {"study": {"body": [6, 0, 0]}},
                            "book": {"nodes": ["notes"], "size": 1.5, "linger": 2, "pose": "study",
                                     "texture": "mymod:textures/entity/notes.png"}}}
                """).result().orElseThrow().player().book();
        check(helper, own.isBook("notes") && !own.isBook("book_open") && own.size() == 1.5F && own.linger() == 2.0F
                && own.pose().equals("study") && own.texture().getNamespace().equals("mymod"), "a scene names its own book");
        check(helper, !parse("{\"player\": {\"book\": {\"enabled\": false}}}").result().orElseThrow().player().book().isBook("book_open"),
                "a scene turns the reading off");
        check(helper, parse("{\"player\": {\"book\": {\"pose\": \"dozing\"}}}").error().isPresent(), "a reading pose that does not exist");
        check(helper, parse("{\"player\": {\"book\": {\"node\": \"notes\"}}}").error().isPresent(), "a misspelt field of the book");
        check(helper, !PlayerOptions.OFF.book().enabled() && PlayerOptions.builder()
                .book(com.pockyl.diegesis.api.scene.player.PlayerBook.DEFAULT.withNodes("ledger")).build().book().isBook("ledger"),
                "the same from code");
        check(helper, PlayerOptions.BUILT_IN_POSES.containsKey("read"), "the reading pose is built in");

        BodyState reading = new BodyState(true, false, new Vector3f(), "", "", 0).withReading(true);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        new Packets.BodyRelay(BlockPos.ZERO, UUID.randomUUID(), Direction.NORTH, 0, reading).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.BodyRelay relay && relay.body().reading() && buf.readableBytes() == 0,
                "reading goes over the wire");
        new Packets.BodyRelay(BlockPos.ZERO, UUID.randomUUID(), Direction.NORTH, 0, reading.withReading(false)).write(buf);
        check(helper, Packets.readServer(buf) instanceof Packets.BodyRelay relay && !relay.body().reading(), "and not reading");
        check(helper, !reading.isNear(reading.withReading(false), 1.0F) && BodyState.isDue(reading.withReading(false), reading, 70L),
                "taking the book out is told as a thing the model does");
        // A tool in the fist is one more bit, and only with something carried.
        BodyState knife = new BodyState(true, false, new Vector3f(), "", "", 0).withCarried(net.minecraft.world.item.Items.IRON_AXE)
                .withTool(true);
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        knife.write(buf);
        check(helper, BodyState.read(buf).tool() && buf.readableBytes() == 0, "a tool comes back a tool");
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        knife.withCarried(net.minecraft.world.item.Items.AIR).write(buf);
        check(helper, !BodyState.read(buf).tool() && !BodyState.isDue(knife, knife, 0L) && BodyState.isDue(knife, knife.withTool(false), 70L),
                "an empty hand holds none, and a change of it is told soon");
        PlayerOptions tools = parse("{\"player\": {\"reach\": {\"tool\": {\"scale\": 1.25, \"tilt\": 30}}}}").result().orElseThrow().player();
        check(helper, tools.reach().tool().enabled() && tools.reach().tool().scale() == 1.25F && tools.reach().tool().tilt() == 30.0F
                && PlayerOptions.DEFAULT.reach().tool().enabled() && PlayerOptions.DEFAULT.gesture("cut").isPresent(),
                "how a tool is held is data");
        check(helper, !BodyState.NONE.reading() && reading.withCarried(net.minecraft.world.item.Items.CARROT).reading()
                && reading.withGrip("ladle").reading(), "it is kept with the rest of the state");
        helper.succeed();
    }

    private static DataResult<SceneDefinition> parse(String json) {
        return SceneDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static ServerPlayer mockPlayer(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "diegesis-body");
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile,
                ClientInformation.createDefault()) {
            @Override
            public boolean isSpectator() {
                return false;
            }
        };
        new ServerGamePacketListenerImpl(helper.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false));
        return player;
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
