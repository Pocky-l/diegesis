package com.pockyl.diegesis.impl.client.body;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.scene.player.PlayerBook;
import com.pockyl.diegesis.api.scene.player.PlayerGesture;
import com.pockyl.diegesis.api.scene.player.PlayerGrip;
import com.pockyl.diegesis.api.scene.player.PlayerOptions;
import com.pockyl.diegesis.api.scene.player.PlayerPose;
import com.pockyl.diegesis.api.scene.player.PlayerReach;
import com.pockyl.diegesis.api.scene.player.PlayerTool;
import com.pockyl.diegesis.impl.body.BodyMath;
import com.pockyl.diegesis.impl.body.StandWay;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.network.BodyState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One player's model at one station: it walks up, stands in the scene's pose, looks at and reaches for what the player works
 * on, plays the scene's gestures, and goes back. Driven by a {@link BodyState} (the local player's own, or one the server
 * passed on) and the scene's {@link PlayerOptions}; everything it does is worked out here each frame, on every client alike.
 *
 * <p>Only the drawn model moves. The frame's result is the model's place ({@link #offset}, {@link #yaw}) and the parts' angles
 * ({@link #apply}), blended over whatever the game and other mods gave the model by {@link #weight}.
 */
public final class BodyAnimation {
    private static final int RIGHT = 0;
    private static final int LEFT = 1;
    private static final Vector3fc ZERO = new Vector3f();
    /** How far the legs swing per block walked, as the game's own walk. */
    private static final float STRIDE = 4.0F;
    /** The share of the walk after which the model turns to the station and its hands come up. */
    private static final float ARRIVE_FROM = 0.5F;
    private static final float MAX_HEAD_YAW = (float) Math.toRadians(50.0);
    private static final float MAX_HEAD_PITCH = (float) Math.toRadians(28.0);
    /** With nothing in hand the head only inclines to the work: a head bowed all the way down reads as sad. */
    private static final float IDLE_LOOK = 0.45F;
    /** How far (pixels) from the middle of the station's work the model looks at most: its eyes stay on the station. */
    private static final float LOOK_WITHIN = 9.0F;
    /** How far (pixels) the hips go back under a torso leant all the way, as a body keeps its balance. */
    private static final float HIPS_BACK = 1.5F;
    private static final float FULL_LEAN = (float) Math.toRadians(35.0);
    /** How far apart (pixels) two hands work at one thing. */
    private static final float HANDS_APART = 3.5F;
    /** The hand: swings a second and damping of its spring. Fully damped: it eases in and settles without going past. */
    private static final float HAND_FREQUENCY = 2.0F;
    private static final float HAND_DAMPING = 1.0F;
    /**
     * The quickest (pixels a second) the place a hand's spring is drawn to travels: over a long way the hand goes there, it
     * is not flung. A hand closed on a thing is not held to it: it is where the thing is.
     */
    private static final float HAND_TRAVEL = 70.0F;
    /**
     * How quick the parts of the stance follow what is asked of them ({@link BodyMath.Soft}): taking the stance and leaving
     * it, an arm going to work and back, the torso's lean and turn, the rise and the way down, a lasting gesture, the head's
     * interest, stepping aside, turning round.
     */
    private static final float STANCE_IN = 1.6F;
    private static final float STANCE_OUT = 1.0F;
    private static final float ARM_PACE = 1.4F;
    private static final float TORSO_PACE = 1.5F;
    private static final float RISE_UP = 1.0F;
    private static final float RISE_DOWN = 0.45F;
    private static final float RISE_AWAY = 1.3F;
    /** How much quicker than it came the model walks back to a player who has left: it catches up, still at a walk. */
    private static final float WALK_BACK = 1.35F;
    /** A pose set this far (pixels) down or more sits or crouches: such a model stays down at its work. */
    private static final float SITS = 2.0F;
    /** How long (seconds) a player who opened a station in the air is waited for to land before their model goes anyway. */
    private static final float LANDS_WITHIN = 0.8F;
    private static final float GESTURE_PACE = 1.2F;
    private static final float INTENT_PACE = 1.3F;
    private static final float ASIDE_PACE = 0.9F;
    private static final float TURN_PACE = 1.25F;
    /** The walk's own pace changes over this long (seconds): turned back half way, the model slows down before it goes back. */
    private static final float WALK_TURNS = 0.14F;
    /** A way shorter than the first is stepped as the model stands; from the second on it turns the way it walks (blocks). */
    private static final float STEP_ASIDE = 0.7F;
    private static final float WALK_ALONG = 1.8F;
    /** The pose the body holds changes at this rate (a second): a gesture begun in the middle of another does not jerk it. */
    private static final float POSE_PACE = 9.0F;
    /** A thing carried over the scene is held this far (pixels) under its middle. */
    private static final float CARRY_UNDER = 1.2F;
    /** How far (pixels) a thing let go slips out of the fist as it goes. */
    private static final float LET_GO_DROP = 3.0F;
    /** Taking the book out and opening it, and shutting and putting it away, seconds; the last when work waits for the hand. */
    private static final float READ_OUT = 1.3F;
    private static final float READ_AWAY = 1.05F;
    private static final float READ_AWAY_QUICK = 0.55F;
    /** The share of that time after which the book is in the hand, the second hand takes it, and it opens. */
    private static final float BOOK_TAKEN = 0.34F;
    private static final float BOOK_SHARED = 0.5F;
    private static final float BOOK_OPENS = 0.76F;
    /** Where the hands hold the open book: to either side of the middle, over the hips and before them, pixels. */
    private static final float READ_APART = 2.9F;
    private static final float READ_HIGH = 5.0F;
    private static final float READ_AHEAD = 8.4F;
    /** How near (pixels) to the middle of the head a hand that reaches or carries may come: nothing is held into the face. */
    private static final float HEAD_ROOM = 9.5F;
    /** How far into a gesture to the pocket (0 to 1) the hand is at the hip: a thing appears in it, or is gone from it, there. */
    private static final float POCKET_HAS = 0.42F;
    /** A reader's head goes further down than a worker's: into the book. */
    private static final float MAX_READ_PITCH = (float) Math.toRadians(40.0);
    /** How much the hand lifts per pixel it still has to go, up to the reach's {@code arc}. */
    private static final float ARC_PER_PIXEL = 0.5F;
    /** The solid blocks round the station are read again this often (seconds). */
    private static final float SOLIDS_EVERY = 0.5F;
    /** The arm's half thickness (blocks): solid things count as that much bigger. */
    private static final double ARM_GIRTH = 1.5 * BodyMath.PIXEL;
    /** A hand this near (pixels) the grip it goes to closes on it, over this long (seconds). */
    private static final float GRIP_NEAR = 1.5F;
    private static final float GRIP_CLOSES = 0.12F;
    /**
     * And how long (seconds) it takes to catch a thing that keeps moving away from it, once it is within reach of the
     * fingers (pixels): a tool is never chased for good.
     */
    private static final float GRIP_CATCHES = 0.3F;
    private static final float GRIP_WITHIN = 6.0F;

    private final AbstractClientPlayer player;
    private final ClientStation station;
    private BodyState state = BodyState.NONE;
    private boolean started;
    private boolean gone;
    private boolean finished;

    // The walk.
    private boolean decided;
    /** The place and the fit were looked up; how long (seconds) the player has been off the ground since the work began. */
    private boolean placedAt;
    private float airFor;
    private Vec3 spot;
    /** The corners the walk goes round on its way to the spot; none on a straight way. */
    private List<Vec3> corners = List.of();
    /** The way the model heads on the stretch of the walk it is on, degrees. */
    private float legYaw;
    private Vec3 start = Vec3.ZERO;
    /** The share of the walk over which another mod's animation of the player leaves the model (and comes back). */
    private static final float OTHERS_OUT = 0.25F;
    private float walkLength;
    private float walk;
    private float walkRate;
    private float swing;
    private float stride;
    /** Where the model was drawn when it turned to this station from another: it walks on from there. */
    private Vec3 carried = Vec3.ZERO;
    /** The stance it had there, 0 to 1: one that stands where it stood goes on in it. */
    private float inherited;
    private boolean turnsToStation;
    /** Whether the station fits the model; decided with the walk. */
    private boolean fits = true;
    /** How far (blocks) to its left the model stands from its spot, making room for the others who work here. */
    private final BodyMath.Soft aside = new BodyMath.Soft();
    private float asideGoal;
    private float asideAsked = Float.NaN;
    private float faceYaw;
    private float turnedBackFor;

    // The frame's result.
    private float weight;
    private final BodyMath.Soft stance = new BodyMath.Soft();
    private Vec3 offset = Vec3.ZERO;
    private float yaw;
    private final BodyMath.Soft facing = new BodyMath.Soft();
    /** Whether the model is away from how its player stands: walked off, in the stance, or still turning back. */
    private boolean engaged;
    private float lean;
    private float twist;
    private float tilt;
    private final BodyMath.Soft leaning = new BodyMath.Soft();
    private final BodyMath.Soft twisting = new BodyMath.Soft();
    private final BodyMath.Soft tilting = new BodyMath.Soft();
    /** The pose asked for in this frame, and the one the body holds, which follows it. */
    private final Values asked = new Values();
    private final Values pose = new Values();
    private boolean posed;
    private final Values blend = new Values();
    private final BodySpring[] hands = {new BodySpring(), new BodySpring()};
    /** Where each hand's spring is drawn to now: on its way to the hand's goal at {@link #HAND_TRAVEL}. */
    private final Vector3f[] lead = {new Vector3f(), new Vector3f()};
    /** Where each palm is in this frame: its spring, or the grip it has closed on. */
    private final Vector3f[] palm = {new Vector3f(), new Vector3f()};
    /** How far each hand has closed on the grip it holds, 0 to 1. */
    private final float[] closed = new float[2];
    /** Where the working hand is going, without the lift of its way there. */
    private final Vector3f aimed = new Vector3f();
    private final float[] armWeight = new float[2];
    private final BodyMath.Soft[] armEase = {new BodyMath.Soft(), new BodyMath.Soft()};
    private final float[] armStretch = {1.0F, 1.0F};
    private final Quaternionf[] armTurn = {new Quaternionf(), new Quaternionf()};
    private final Vector3f[] armJoint = {new Vector3f(), new Vector3f()};
    private final Vector3f neck = new Vector3f();
    private final Vector3f headAt = new Vector3f();
    /** How far the working hand is on its way to the pocket and back (0 at its work, 1 at the hip), and how far the gesture is. */
    private float pocket;
    private float pocketTime;
    private final Vector3f pocketAt = new Vector3f();
    private final BodySpring look = new BodySpring();
    private float headYaw;
    private float headPitch;
    private float lookWeight;
    /** How fully the head turns to what it looks at: all the way to a thing worked on, part of it to the station at rest. */
    private final BodyMath.Soft intent = new BodyMath.Soft();
    private float hipsBack;
    /** How far (pixels) the model is off the ground now, as on tiptoe. */
    private float rise;
    private final BodyMath.Soft rising = new BodyMath.Soft();
    /** The height its work asks for, and it keeps. */
    private final BodyMath.Standing standing = new BodyMath.Standing();
    private final List<AABB> solids = new ArrayList<>();
    private float solidsAt = Float.NEGATIVE_INFINITY;
    private Item carriedItem = Items.AIR;
    private ItemStack carriedStack = ItemStack.EMPTY;
    /** How much of the carried thing is in the fist, 0 to 1: it comes into it and slips out of it, never pops. */
    private final BodyMath.Soft inFist = new BodyMath.Soft();
    /** Whether this client draws what the player carries in the station's own scene: the hand is on that, the fist empty. */
    private boolean carriedInScene;
    /** The carried thing is a tool held in the fist by its handle; how far (degrees) its tip is tipped down now. */
    private boolean carriedTool;
    private final BodyMath.Soft toolSwing = new BodyMath.Soft();
    /** How each arm was last turned on the model, model space. */
    private final Quaternionf[] applied = {new Quaternionf(), new Quaternionf()};

    // Reading.
    /** How far the book is out, 0 (put away) to 1 (open in both hands), in the time it takes. */
    private float read;
    private final Vector3f bookAt = new Vector3f();
    private float bookSize;
    private float bookOpen;
    private float bookTilt;

    // Gestures.
    private float clock;
    private String shotName = "";
    private float shotStart;
    private String heldName = "";
    private float heldWeight;
    private final BodyMath.Soft heldEase = new BodyMath.Soft();

    private final BodyMath.Reach reach = new BodyMath.Reach();
    private final Matrix3f torso = new Matrix3f();
    private final Vector3f hip = new Vector3f();
    private final Vector3f grounded = new Vector3f();

    BodyAnimation(AbstractClientPlayer player, ClientStation station) {
        this.player = player;
        this.station = station;
    }

    public AbstractClientPlayer player() {
        return player;
    }

    public ClientStation station() {
        return station;
    }

    /** How much of the station's stance the model has taken, 0 (as the game holds it) to 1. */
    public float weight() {
        return weight;
    }

    /** How far the model is drawn from where the player stands, blocks. */
    public Vec3 offset() {
        return offset;
    }

    /** The way the drawn model faces, degrees, when it {@link #turns}. */
    public float yaw() {
        return yaw;
    }

    /** Whether the model is turned to the station: not at a held station or on a seat, which face as the player does. */
    public boolean turns() {
        return turnsToStation && engaged;
    }

    /** Whether anything of the model is other than the game holds it: false once it is back, or where it never set off. */
    public boolean shows() {
        return engaged || weight > 0.001F || walk > 0.0F || stride > 0.01F;
    }

    /**
     * How much of another mod's animation of the player stays in the model: all of it where the model has not set off or is
     * back, none once it walks or stands at the station, and a soft way between at both ends.
     */
    float others() {
        return 1.0F - Math.max(weight, BodyMath.smoothstep(0.0F, OTHERS_OUT, walk));
    }

    boolean isFinished() {
        return finished;
    }

    boolean isLeaving() {
        return gone || !state.active();
    }

    /** Sends the model back; it is {@link #isFinished} once it is where the player stands. */
    void leave() {
        gone = true;
    }

    /** Starts where another animation of this player has the model, so it walks on from there instead of jumping back. */
    void carryOn(BodyAnimation from) {
        carried = from.offset;
        rise = from.rise;
        rising.snap(from.rise);
        standing.reach(from.standing.height(), true, 0.0F);
        for (int arm = 0; arm < 2; arm++) {
            if (from.hands[arm].isPlaced()) {
                hands[arm].snap(from.hands[arm].value());
                lead[arm].set(from.lead[arm]);
                palm[arm].set(from.palm[arm]);
            }
            armWeight[arm] = from.armWeight[arm];
            armEase[arm].snap(from.armWeight[arm]);
        }
        // The body goes on as it is: its stance, the way it faces, its lean, its head, the book in its hands.
        weight = from.weight;
        stance.snap(from.weight);
        inherited = from.weight;
        if (from.engaged) {
            engaged = true;
            yaw = from.yaw;
            facing.snap(from.yaw);
        }
        if (from.posed) {
            posed = true;
            pose.copy(from.pose);
            lean = from.lean;
            twist = from.twist;
            tilt = from.tilt;
            leaning.snap(lean);
            twisting.snap(twist);
            tilting.snap(tilt);
        }
        intent.snap(from.intent.isSet() ? from.intent.value() : IDLE_LOOK);
        read = from.read;
        stride = from.stride;
        swing = from.swing;
    }

    void setState(BodyState next) {
        if (!started) {
            started = next.active();
        } else if (next.active() && next.beat() != state.beat() && !next.shot().isEmpty()) {
            shotName = next.shot();
            shotStart = clock;
        }
        if (next.active() && !next.held().isEmpty() && !next.held().equals(heldName)) {
            heldName = next.held();
        }
        state = next;
    }

    private PlayerReach reachOptions() {
        return options().reach();
    }

    private PlayerOptions options() {
        return station.scene() == null ? PlayerOptions.DEFAULT : station.scene().definition().player();
    }

    /** Whether the items in the model's hands are put away now. */
    public boolean hidesHeld() {
        return weight > 0.5F && !station.isHeld() && options().hideHeld();
    }

    /**
     * What the working hand carries to the station (the stack on the player's cursor), for the players around; empty for the
     * player's own model, whose carried thing is drawn in the scene itself.
     */
    public ItemStack carried() {
        if (weight <= 0.5F || player.isLocalPlayer() || inFist.value() < 0.03F) {
            return ItemStack.EMPTY;
        }
        return carriedStack;
    }

    /**
     * Before the carried thing is drawn in the fist: brings it to its size about the palm. It grows into the hand as it is
     * taken, and as it is let go it shrinks and slips down out of it.
     */
    public void holdCarried(com.mojang.blaze3d.vertex.PoseStack poseStack) {
        float held = Mth.clamp(inFist.value(), 0.0F, 1.0F);
        PlayerTool tool = reachOptions().tool();
        boolean asTool = carriedTool && tool.enabled();
        if (held >= 0.999F && !asTool) {
            return;
        }
        int working = workingArm(options());
        Vector3f at = BodyMath.toModel(palm[working], new Vector3f()).div(16.0F);
        poseStack.translate(at.x, at.y + (1.0F - held) * LET_GO_DROP / 16.0F, at.z);
        float size = held;
        if (asTool) {
            // Held as a hanging arm holds it, tipped down to the work, whatever the arm itself does: about the palm, the arm's
            // own turn is taken out and the tool's put in.
            Quaternionf want = BodyMath.modelRotation(toolSwing.value() * Mth.DEG_TO_RAD, 0.0F, 0.0F, new Quaternionf());
            poseStack.mulPose(want.mul(new Quaternionf(applied[working]).invert()));
            size *= tool.scale();
        }
        poseStack.scale(size, size, size);
        poseStack.translate(-at.x, -at.y, -at.z);
    }

    /** What the fist holds, step by step: the item the player carries, kept while it slips out. */
    private void carry(float dt, boolean stay) {
        Item item = stay && state.active() && !carriedInScene ? state.carried() : Items.AIR;
        if (pocket > 0.0F && stay) {
            if (item != Items.AIR && pocketTime < POCKET_HAS) {
                // Still in the pocket: it comes out with the hand.
                item = Items.AIR;
            } else if (item == Items.AIR && carriedItem != Items.AIR && pocketTime < POCKET_HAS) {
                // On its way there: it stays in the hand until the hand is at the hip.
                item = carriedItem;
            }
        }
        if (item != Items.AIR) {
            carriedTool = state.tool();
        }
        if (item != Items.AIR && item != carriedItem) {
            carriedItem = item;
            carriedStack = new ItemStack(item);
            if (inFist.value() > 0.5F) {
                // Another thing in the place of the first: it does not grow out of nothing in a full hand.
                inFist.snap(1.0F);
            }
        }
        inFist.update(item == Items.AIR ? 0.0F : 1.0F, dt, item == Items.AIR ? 2.2F : 3.0F);
        if (item == Items.AIR && inFist.value() < 0.03F) {
            carriedItem = Items.AIR;
            carriedStack = ItemStack.EMPTY;
        }
    }

    /** How big (1 is its own size) the book in the model's hands is now; 0 while it has none out. */
    public float bookSize() {
        return bookSize * Mth.clamp((weight - 0.4F) / 0.4F, 0.0F, 1.0F);
    }

    /** Where the book is, body space (pixels from the drawn model's feet). */
    public Vector3fc bookAt() {
        return bookAt;
    }

    /** How far the book is open, 0 to 1, and how far (degrees) its pages are tipped up from facing the reader's chest. */
    public float bookOpen() {
        return bookOpen;
    }

    public float bookTilt() {
        return bookTilt;
    }

    /** The texture the book is drawn in. */
    public net.minecraft.resources.ResourceLocation bookTexture() {
        return options().book().texture();
    }

    /** The frame's numbers on one line, for tools that look at how the model moves. */
    public String trace() {
        return String.format(java.util.Locale.ROOT, "w=%.3f walk=%.3f off=%.3f,%.3f,%.3f yaw=%.1f lean=%.1f twist=%.1f rise=%.2f "
                + "R=%.2f,%.2f,%.2f/%.2f L=%.2f,%.2f,%.2f/%.2f read=%.2f fist=%.2f stride=%.2f", weight, walk, offset.x, offset.y,
                offset.z, yaw, lean * Mth.RAD_TO_DEG, twist * Mth.RAD_TO_DEG, rise, palm[RIGHT].x, palm[RIGHT].y, palm[RIGHT].z,
                armWeight[RIGHT], palm[LEFT].x, palm[LEFT].y, palm[LEFT].z, armWeight[LEFT], read, inFist.value(), stride);
    }

    /** Seconds this animation has run: for the pages of the book. */
    public float clock() {
        return clock;
    }

    /** How high (model pixels) the stool under the risen model stands now; 0 for none. */
    public float stool() {
        return options().reach().stool() ? rise * weight : 0.0F;
    }

    /** How far (model pixels) the drawn model is off the ground it stands on, for what is drawn in its own space. */
    public float risen() {
        return rise * weight;
    }

    /**
     * How far (blocks, in the world) the model's head is from where the game has it over the drawn feet: risen, sunk or
     * leant with the body. The player's name goes with it.
     */
    public Vec3 headShift() {
        if (weight <= 0.001F) {
            return Vec3.ZERO;
        }
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);
        float x = neck.x * weight * BodyMath.PIXEL;
        float y = (neck.y - BodyMath.HIP_HEIGHT - BodyMath.NECK_RISE) * weight * BodyMath.PIXEL;
        float z = neck.z * weight * BodyMath.PIXEL;
        return new Vec3(x * cos - z * sin, y, x * sin + z * cos);
    }

    /**
     * How far (model pixels) the pose has set the model down from where it would stand (a pose that sits): the stool of a
     * risen model stands that much higher, on the ground instead of in it.
     */
    public float seated() {
        return Math.max(0.0F, -pose.offset.y) * weight;
    }

    /**
     * Whether the station fits the model: it has a place to stand at or the player already stands within reach of the work,
     * and the work is neither too high nor too low for its arm. True until that is known.
     */
    public boolean fits() {
        return fits;
    }

    private boolean fits(PlayerOptions options, Vec3 real) {
        Vector3fc looked = station.scene().definition().camera().target();
        Vec3 work = station.toWorldSteady(looked.x(), looked.y(), looked.z());
        if (spot == null && horizontal(work.subtract(real)) > BodyMath.NEAR * BodyMath.PIXEL) {
            return false;
        }
        Vec3 feet = spot != null ? spot : real;
        float shoulder = BodyMath.HIP_HEIGHT + BodyMath.SHOULDER_RISE + options.pose(options.idle()).orElse(PlayerPose.STAND).offset().y();
        return BodyMath.inReach((float) (work.y - feet.y) / BodyMath.PIXEL, shoulder, options.reach().maxStretch(), options.reach().rise());
    }

    /** The arm that works at the station. */
    public HumanoidArm workingSide() {
        return workingArm(options()) == RIGHT ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
    }

    /**
     * How much the arm ({@code right} or the left one) is at work in the scene, 0 (hanging as the pose has it) to 1; not
     * while it holds the book, which is the model's own and no part of the scene.
     */
    public float armAtWork(boolean right) {
        return armWeight[right ? RIGHT : LEFT] * (1.0F - BodyMath.smoothstep(0.0F, 0.25F, read));
    }

    /** 1 for the left arm, -1 for the right. */
    private static int side(int arm) {
        return arm == LEFT ? 1 : -1;
    }

    private int workingArm(PlayerOptions options) {
        if (station.isHeld()) {
            // The other hand holds the station itself.
            Optional<InteractionHand> holding = station.heldHand();
            boolean mainHolds = holding.isEmpty() || holding.get() == InteractionHand.MAIN_HAND;
            boolean rightHolds = (player.getMainArm() == HumanoidArm.RIGHT) == mainHolds;
            return rightHolds ? LEFT : RIGHT;
        }
        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        return switch (options.reach().arm()) {
            case MAIN -> mainRight ? RIGHT : LEFT;
            case OFF -> mainRight ? LEFT : RIGHT;
            case RIGHT -> RIGHT;
            case LEFT -> LEFT;
        };
    }

    /** Whether poses, written for a right-handed player, are mirrored for this one. */
    private boolean mirrored(PlayerOptions options) {
        PlayerReach.Arm arm = options.reach().arm();
        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        return arm == PlayerReach.Arm.MAIN && !mainRight || arm == PlayerReach.Arm.OFF && mainRight;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Per frame
    // ---------------------------------------------------------------------------------------------------------------

    void update(float dt, float partialTick) {
        clock += dt;
        PlayerOptions options = options();
        boolean seated = player.isPassenger();
        boolean upright = player.isAlive() && !player.isRemoved() && !player.isSleeping() && !player.isFallFlying()
                && !player.isSpectator() && (seated || player.getPose() == Pose.STANDING);
        // While another mod draws the player its own way (a battle stance) the model goes back as it does when the station
        // is left, and comes again afterwards: it is never taken from one to the other in a frame.
        boolean stay = started && state.active() && !gone && upright && options.animation() && station.scene() != null
                && !BodyCompat.yields(player);
        Vec3 real = player.getPosition(partialTick);
        boolean held = station.isHeld();
        turnsToStation = !held && !seated;
        // A player still in the jump they opened the station in is decided on once they have landed: from up there no
        // ground is under the first step. One who stays up (a flight) is not waited for.
        airFor = stay && !player.onGround() && !seated && !held ? airFor + dt : 0.0F;
        if (!decided && stay && airFor < LANDS_WITHIN) {
            decided = airFor <= 0.0F;
        } else if (!decided && stay) {
            decided = true;
        }
        if (decided && !placedAt && stay) {
            placedAt = true;
            start = real.add(carried);
            StandWay.Way way = !seated && !held && options.walk().enabled()
                    ? StandSpot.find(station, station.scene().definition().camera(), options, player, real, side(workingArm(options)))
                    : null;
            spot = way == null ? null : way.end();
            corners = way == null ? List.of() : way.corners();
            walkLength = spot == null ? 0.0F : corners.isEmpty() ? (float) horizontal(spot.subtract(start)) : (float) way.length();
            fits = options.fit() == PlayerOptions.Fit.ANY || seated || held || fits(options, real);
            if (inherited > 0.0F && (spot == null ? carried.lengthSqr() < 0.01 : walkLength < 0.1F)) {
                // Already where it stands here (the same station, known anew): no step, and the stance goes on.
                walk = 1.0F;
            }
        }
        // A station that does not fit the model leaves it as the game holds it; one not decided on yet waits.
        stay = stay && fits && decided;
        if (spot != null && horizontal(spot.subtract(real)) > options.walk().maxDistance() + 1.5) {
            // Carried off (a piston, a current): the model does not trail behind on a string.
            stay = false;
        }
        walk(dt, stay, real, options);

        float aim = stay ? BodyMath.smoothstep(ARRIVE_FROM, 1.0F, walk) : 0.0F;
        weight = Mth.clamp(stance.update(aim, dt, stay ? STANCE_IN : STANCE_OUT), 0.0F, 1.0F);
        face(dt, partialTick, stay, real);
        if (!stay && walk <= 0.0F && weight < 0.01F && !engaged) {
            // Back where the player stands and facing as they do. One whose player only ducked or sat up stays for when they
            // stand again.
            weight = 0.0F;
            stance.snap(0.0F);
            offset = Vec3.ZERO;
            stride = 0.0F;
            read = 0.0F;
            bookSize = 0.0F;
            finished = gone || !state.active();
            return;
        }
        makeRoom(dt, stay);

        boolean mirror = mirrored(options);
        asked.set(options.pose(options.idle()).orElse(PlayerPose.STAND), mirror);
        Vector3f gestureOffset = gestures(dt, stay, options, mirror);
        PlayerReach reachOptions = options.reach();
        int working = workingArm(options);

        // The book: out while the player reads, away when they turn back to their work, quicker when work waits for the hand.
        PlayerBook book = options.book();
        boolean reads = stay && state.reading() && weight > 0.5F && book.enabled() && !held;
        read = Mth.clamp(read + dt / (reads ? READ_OUT : stay && state.reaching() ? -READ_AWAY_QUICK : -READ_AWAY), 0.0F, 1.0F);
        // The hands are the book's from the reach for it until it is put away again.
        boolean atBook = reads || read > BOOK_TAKEN * 0.85F;
        if (read > 0.0F) {
            options.pose(book.pose())
                    .ifPresent(reading -> asked.lerp(blend.set(reading, mirror), BodyMath.smoothstep(0.15F, 0.8F, read)));
        }
        if (!posed) {
            posed = true;
            pose.copy(asked);
        } else {
            pose.follow(asked, 1.0F - (float) Math.exp(-dt * POSE_PACE));
        }

        // The pose's own shift moves the whole model, in the way it faces.
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);
        float shift = weight * BodyMath.PIXEL;
        Vec3 root = real.add(offset).add((-pose.offset.x * cos - pose.offset.z * sin) * shift, pose.offset.y * shift,
                (-pose.offset.x * sin + pose.offset.z * cos) * shift);
        offset = root.subtract(real);
        // From the lean of the frame before: the two would chase each other within one.
        hipsBack = HIPS_BACK * Mth.clamp(lean / FULL_LEAN, 0.0F, 1.0F) * weight;
        grounded.set(0.0F, BodyMath.HIP_HEIGHT, -hipsBack);
        hip.set(grounded).add(0.0F, rise, 0.0F);

        boolean live = ClientStations.get().isLive(station);
        // What the player carries over the scene is drawn there by this client: the hand is on that one thing, and the fist
        // gets no second one.
        ClientStation.RemoteHolding carriedThing = live && !player.isLocalPlayer() ? station.remoteHolding(player.getUUID()) : null;
        // A tool is in the fist, not over the cursor: the scene leaves it to the model.
        boolean toolInFist = state.tool() && reachOptions().tool().enabled() && stay && weight > 0.5F;
        if (carriedThing != null) {
            carriedThing.setInHand(toolInFist);
        }
        carriedInScene = carriedThing != null && !carriedThing.item().isEmpty() && !toolInFist;
        float toolWanted = reachOptions.tool().tilt() + Mth.clamp(-gestureOffset.y * reachOptions.tool().swing(), -50.0F, 50.0F);
        carry(dt, stay && weight > 0.5F);
        boolean reaching = stay && state.reaching() && weight > 0.5F && !atBook;
        // A thing held by a grip of the scene: the hand is on that point of it, where this client draws it.
        boolean holding = reaching && state.holds();
        NodeInstance gripped = holding && live ? station.scene().node(state.grip()) : null;
        PlayerGrip grip = gripped == null || !gripped.isVisible() ? null : options.grip(state.grip()).orElse(PlayerGrip.ORIGIN);
        Vector3f target = new Vector3f();
        // The same without what a gesture adds: the height the body stands at is asked of the work, not of each swing over it.
        Vector3f steady = null;
        Vector3f second = null;
        // Whether the working hand is on a thing this client shows: it then goes with the thing, not after it.
        boolean onThing = false;
        if (grip != null) {
            toBody(onNode(gripped, grip.at()), root, sin, cos, target);
            onThing = true;
            if (grip.other().isPresent()) {
                second = toBody(onNode(gripped, grip.other().get()), root, sin, cos, new Vector3f());
            }
        } else if (holding) {
            // Not shown here: where the player's own client has the hand, as it last said.
            toBody(station.toWorld(state.target().x(), state.target().y(), state.target().z()), root, sin, cos, target);
        } else if (reaching && carriedInScene) {
            Vector3fc at = carriedThing.position();
            toBody(station.toWorld(at.x(), at.y() - CARRY_UNDER, at.z()), root, sin, cos, target);
            onThing = true;
        } else if (reaching) {
            // A thing in the hand is held from under it; an empty hand stays a little above what it reaches for.
            float lift = state.carried() != Items.AIR ? -CARRY_UNDER : reachOptions.lift();
            toBody(station.toWorld(state.target().x() + gestureOffset.x, state.target().y() + lift + gestureOffset.y,
                    state.target().z() + gestureOffset.z), root, sin, cos, target);
            steady = toBody(station.toWorld(state.target().x(), state.target().y() + lift, state.target().z()), root, sin, cos,
                    new Vector3f());
        }
        BodyState.Hands tracked = state.hands();
        if (tracked.mainOn() && stay && weight > 0.5F && !atBook) {
            // A player in VR: the working arm goes to their main hand, the other arm to the other hand, wherever they are.
            toBody(station.toWorld(tracked.main().x(), tracked.main().y(), tracked.main().z()), root, sin, cos, target);
            steady = new Vector3f(target);
            reaching = true;
            holding = false;
            onThing = true;
            second = tracked.offOn() ? toBody(station.toWorld(tracked.off().x(), tracked.off().y(), tracked.off().z()), root, sin, cos,
                    new Vector3f()) : null;
        }
        boolean both = reaching && !holding && !onThing && bothHands(options);
        float baseLean = pose.body.x * Mth.DEG_TO_RAD;
        float baseTwist = pose.body.y * Mth.DEG_TO_RAD;
        float baseTilt = pose.body.z * Mth.DEG_TO_RAD;
        float pace = reachOptions.speed();
        Vector3f goal = new Vector3f();
        Vector3f rest = new Vector3f();
        for (int arm = 0; arm < 2; arm++) {
            int side = side(arm);
            restPoint(arm, baseLean, baseTwist, baseTilt, rest);
            Optional<Vector3fc> restAt = arm == RIGHT ? reachOptions.restRight() : reachOptions.restLeft();
            float wanted;
            boolean onGrip = false;
            if (atBook && arm == working) {
                // To the belt for the book, then up with it before the chest.
                if (read < BOOK_TAKEN) {
                    goal.set(side * 4.0F, hip.y + 1.5F, hip.z - 3.5F);
                } else {
                    goal.set(side * READ_APART, hip.y + READ_HIGH, hip.z + READ_AHEAD);
                }
                wanted = 1.0F;
            } else if (atBook && read >= BOOK_SHARED) {
                goal.set(side * READ_APART, hip.y + READ_HIGH, hip.z + READ_AHEAD);
                wanted = 1.0F;
            } else if (arm == working && pocket > 0.0F && !atBook) {
                // To the hip for what the pockets hold, or with what goes into them, and back to the work.
                goal.set(reaching ? target : rest).lerp(pocketAt.set(side * 4.6F, hip.y - 1.0F, hip.z - 0.5F), pocket);
                wanted = 1.0F;
            } else if (reaching && arm != working && second != null) {
                goal.set(second);
                onGrip = true;
                wanted = 1.0F;
            } else if (reaching && (arm == working || both)) {
                goal.set(target);
                onGrip = onThing && arm == working;
                if (!onGrip && neck.lengthSquared() > 0.0F) {
                    // A hand that is not on a thing shown where it is keeps what it carries out of the face.
                    BodyMath.clearOfHead(goal, headAt.set(neck).add(0.0F, BodyMath.HEAD_RISE, 0.0F), HEAD_ROOM);
                }
                if (both) {
                    // Side by side at the thing, each on its own side.
                    goal.x += side * HANDS_APART;
                    if (arm != working) {
                        // The second hand works in the other half of the beat.
                        goal.y -= 2.0F * (gestureOffset.y - heldMove(options).y);
                    }
                }
                wanted = 1.0F;
            } else if (restAt.isPresent() && stay && weight > 0.5F && !atBook) {
                toBody(station.toWorld(restAt.get().x(), restAt.get().y(), restAt.get().z()), root, sin, cos, goal);
                wanted = 1.0F;
            } else {
                goal.set(rest);
                wanted = 0.0F;
            }
            if (!hands[arm].isPlaced()) {
                hands[arm].snap(rest);
                palm[arm].set(rest);
                lead[arm].set(rest);
            }
            if (arm == working) {
                aimed.set(steady != null && !both ? steady : goal);
            }
            if (onGrip && closed[arm] >= 1.0F) {
                // Closed on it: the hand is where the thing is, with no spring between them.
                hands[arm].snap(goal);
                palm[arm].set(goal);
                lead[arm].set(goal);
            } else {
                if (!onGrip && closed[arm] > 0.0F) {
                    // Let go: on from where the palm is, at rest, not from where its spring was left.
                    hands[arm].snap(palm[arm]);
                    lead[arm].set(palm[arm]);
                    closed[arm] = 0.0F;
                }
                // On its way the hand lifts, the more the farther it has to go: it comes down onto a thing, and up out of it.
                Vector3fc now = hands[arm].value();
                float away = (float) Math.sqrt(Mth.square(goal.x - now.x()) + Mth.square(goal.z - now.z()));
                float lifted = Math.min(reachOptions.arc(), away * ARC_PER_PIXEL) * weight * (atBook ? 0.0F : 1.0F);
                goal.y += lifted;
                float gap = lead[arm].distance(goal);
                float step = HAND_TRAVEL * pace * dt;
                if (gap <= step) {
                    lead[arm].set(goal);
                } else {
                    lead[arm].lerp(goal, step / gap);
                }
                hands[arm].update(lead[arm], dt, HAND_FREQUENCY * pace, HAND_DAMPING);
                goal.y -= lifted;
                if (onGrip) {
                    // Near it the hand closes on it at once; a thing that moves as fast as the hand follows is caught anyway,
                    // so the hand and what it holds go as one instead of one trailing the other.
                    float off = hands[arm].value().distance(goal);
                    if (off < GRIP_NEAR) {
                        closed[arm] = Math.min(1.0F, closed[arm] + dt / GRIP_CLOSES);
                    } else if (off < GRIP_WITHIN || closed[arm] > 0.0F) {
                        closed[arm] = Math.min(1.0F, closed[arm] + dt / GRIP_CATCHES);
                    }
                }
                palm[arm].set(hands[arm].value()).lerp(goal, BodyMath.smoothstep(0.0F, 1.0F, closed[arm]));
            }
            armWeight[arm] = Mth.clamp(armEase[arm].update(wanted, dt, ARM_PACE * pace), 0.0F, 1.0F);
        }

        // The torso follows the working hand: only as far as that hand asks.
        float maxLean = held ? 0.0F : (seated ? Math.min(reachOptions.lean(), 18.0F) : reachOptions.lean()) * Mth.DEG_TO_RAD;
        float maxTwist = held ? 0.0F : reachOptions.twist() * Mth.DEG_TO_RAD;
        // A model that sits or crouches at its work stays down: a stool is for one that stood and still had to go up.
        float maxRise = held || seated || pose.offset.y <= -SITS ? 0.0F : reachOptions.rise();
        float works = armWeight[working];
        BodyMath.Obstacle obstacle = held || works < 0.02F ? null : solids(root, sin, cos);
        if (reaching && maxRise > 0.0F) {
            // How high this reach wants the body, asked of where the hand is going: the way there does not count.
            BodyMath.solve(aimed, side(working), grounded, baseLean, baseTwist, baseTilt, maxLean, maxTwist, reachOptions.minStretch(),
                    reachOptions.maxStretch(), maxRise, obstacle, reach);
            // A thing in the hand or a gesture that lasts is one action: the body does not come down in the middle of it.
            // Nor for a thing below its hips: whatever is in the arm's way down there, going up does not help.
            float over = aimed.y + pose.offset.y * weight;
            standing.reach(over < BodyMath.RISE_OVER ? 0.0F : reach.rise, holding || onThing || heldWeight > 0.5F, dt);
        } else if (maxRise <= 0.0F) {
            standing.reset();
        }
        // Up in its own time and down in a longer one; a resting hand leaves the body where its work put it.
        float height = standing.height() * weight;
        rise = Math.max(0.0F, rising.update(height, dt, height > rise ? RISE_UP : stay ? RISE_DOWN : RISE_AWAY));
        hip.set(grounded).add(0.0F, rise, 0.0F);
        // The lean for the height the body is at, not for the one it would pick anew each frame.
        BodyMath.solve(palm[working], side(working), hip, baseLean, baseTwist, baseTilt, maxLean, maxTwist, reachOptions.minStretch(),
                reachOptions.maxStretch(), 0.0F, obstacle, reach);
        // A tool in the fist is tipped down only as far as it stays out of the blocks round the station: a blade comes down
        // onto a board, not through it.
        toolSwing.update(carriedTool ? BodyMath.toolPitch(toolWanted, palm[working], BodyMath.TOOL_LENGTH * reachOptions.tool().scale(),
                obstacle) : toolWanted, dt, 6.0F);
        float breath = options.breath();
        float breathing = Mth.sin(clock * (float) (2.0 * Math.PI / 3.6)) * 0.7F * Mth.DEG_TO_RAD * breath;
        lean = leaning.update(Mth.lerp(works, baseLean, reach.lean), dt, TORSO_PACE);
        twist = twisting.update(Mth.lerp(works, baseTwist, reach.twist), dt, TORSO_PACE);
        tilt = tilting.update(baseTilt, dt, TORSO_PACE);
        float leanNow = lean + breathing;
        BodyMath.torso(leanNow, twist, tilt, torso);
        BodyMath.onTorso(torso, hip, 0.0F, BodyMath.NECK_RISE, neck);
        for (int arm = 0; arm < 2; arm++) {
            int side = side(arm);
            BodyMath.aim(palm[arm], side, hip, leanNow, twist, tilt, reachOptions.minStretch(), reachOptions.maxStretch(), reach);
            BodyMath.armRotation(reach.direction, armTurn[arm]);
            armStretch[arm] = Mth.lerp(armWeight[arm], 1.0F, reach.stretch);
            BodyMath.onTorso(torso, hip, side * BodyMath.SHOULDER_SIDE, BodyMath.SHOULDER_RISE, armJoint[arm]);
        }
        if (read > 0.0F) {
            // In one hand the book is held by its back; in both it lies between them.
            bookAt.set(palm[working]).add(-side(working) * 0.6F, 1.6F, 0.6F);
            Vector3f between = new Vector3f(palm[working]).add(palm[1 - working]).mul(0.5F).add(0.0F, 2.2F, 1.4F);
            bookAt.lerp(between, BodyMath.smoothstep(BOOK_SHARED, 0.92F, read));
            bookSize = BodyMath.smoothstep(BOOK_TAKEN - 0.06F, BOOK_TAKEN + 0.1F, read) * book.size();
            bookOpen = BodyMath.smoothstep(BOOK_OPENS, 1.0F, read);
            bookTilt = Mth.lerp(BodyMath.smoothstep(BOOK_TAKEN, 0.9F, read), 15.0F, 56.0F);
        } else {
            bookSize = 0.0F;
        }
        look(dt, reaching, target, root, sin, cos, options, breath);
    }

    /**
     * The solid blocks round the station as the reach sees them: how much of a line between two points of body space is
     * inside them. The blocks are read now and then, not every frame.
     */
    private BodyMath.Obstacle solids(Vec3 root, float sin, float cos) {
        if (clock - solidsAt > SOLIDS_EVERY) {
            solidsAt = clock;
            solids.clear();
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            BlockPos pos = station.pos();
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        BlockState blockState = station.level().getBlockState(at);
                        if (blockState.isAir()) {
                            continue;
                        }
                        for (AABB box : blockState.getCollisionShape(station.level(), at).toAabbs()) {
                            solids.add(box.move(at).inflate(ARM_GIRTH));
                        }
                    }
                }
            }
        }
        if (solids.isEmpty()) {
            return null;
        }
        return (from, to) -> {
            double fromX = root.x + (from.x() * cos - from.z() * sin) * BodyMath.PIXEL;
            double fromY = root.y + from.y() * BodyMath.PIXEL;
            double fromZ = root.z + (from.x() * sin + from.z() * cos) * BodyMath.PIXEL;
            double toX = root.x + (to.x() * cos - to.z() * sin) * BodyMath.PIXEL;
            double toY = root.y + to.y() * BodyMath.PIXEL;
            double toZ = root.z + (to.x() * sin + to.z() * cos) * BodyMath.PIXEL;
            float inside = 0.0F;
            for (AABB box : solids) {
                inside += BodyMath.insideBox(fromX, fromY, fromZ, toX, toY, toZ, box.minX, box.minY, box.minZ, box.maxX, box.maxY,
                        box.maxZ);
            }
            return inside / BodyMath.PIXEL;
        };
    }

    private void walk(float dt, boolean stay, Vec3 real, PlayerOptions options) {
        // The way back may be longer than the way here was: the player has gone on.
        float way = spot == null ? 0.0F : stay ? walkLength : Math.max(walkLength, (float) horizontal(spot.subtract(real)));
        float seconds = BodyMath.walkSeconds(way, options.walk().speed());
        // It steps down from what it stood on before it walks off.
        float pace = stay ? 1.0F : rise * weight > 0.75F ? 0.0F : -WALK_BACK;
        float before = BodyMath.walkEase(walk);
        walkRate += (pace / seconds - walkRate) * (1.0F - (float) Math.exp(-dt / WALK_TURNS));
        walk = Mth.clamp(walk + walkRate * dt, 0.0F, 1.0F);
        float eased = BodyMath.walkEase(walk);
        float travelled = Math.abs(eased - before) * way;
        swing += travelled * STRIDE;
        float speed = dt > 1.0e-5F ? travelled / dt : 0.0F;
        stride += (Mth.clamp(speed / 4.3F, 0.0F, 1.0F) - stride) * (1.0F - (float) Math.exp(-dt * 8.0F));
        // What is left of the place it was drawn at before this station goes as the walk goes on.
        offset = (spot == null ? Vec3.ZERO : along(real, eased)).add(carried.scale(1.0F - eased));
        if (walk >= 1.0F) {
            carried = Vec3.ZERO;
        }
    }

    /** Where the model is, from its player at {@code real}, at {@code share} of its way to the spot: round the corners of it. */
    private Vec3 along(Vec3 real, float share) {
        if (corners.isEmpty()) {
            legYaw = yawTo(start, spot);
            return spot.subtract(real).scale(share);
        }
        double total = 0.0;
        Vec3 from = real;
        for (int i = 0; i <= corners.size(); i++) {
            Vec3 to = i < corners.size() ? corners.get(i) : spot;
            total += horizontal(to.subtract(from));
            from = to;
        }
        double left = total * share;
        from = real;
        for (int i = 0; i <= corners.size(); i++) {
            Vec3 to = i < corners.size() ? corners.get(i) : spot;
            double leg = horizontal(to.subtract(from));
            if (left <= leg || i == corners.size()) {
                if (leg > 1.0e-3) {
                    legYaw = yawTo(from, to);
                }
                return from.add(to.subtract(from).scale(leg < 1.0e-6 ? 1.0 : Math.min(1.0, left / leg))).subtract(real);
            }
            left -= leg;
            from = to;
        }
        return spot.subtract(real);
    }

    /**
     * Several players at one station without places of their own stand side by side: each steps aside from the spot by its
     * turn among them, the same on every client, and steps back when it is alone again.
     */
    private void makeRoom(float dt, boolean stay) {
        float wanted = stay && spot != null && station.type().seats().isEmpty() ? BodyAnimator.get().aside(this) : 0.0F;
        if (wanted != asideAsked) {
            asideAsked = wanted;
            float yawRad = faceYaw * Mth.DEG_TO_RAD;
            // Only into free room: beside a station in a corner the models overlap instead of standing in the wall.
            asideGoal = wanted == 0.0F || spot != null && StandSpot.hasRoom(station.level(), player,
                    spot.x + Mth.cos(yawRad) * wanted, spot.y, spot.z + Mth.sin(yawRad) * wanted) ? wanted : 0.0F;
        }
        float stepped = aside.update(asideGoal, dt, ASIDE_PACE);
        if (Math.abs(stepped) > 1.0e-3F) {
            float yawRad = faceYaw * Mth.DEG_TO_RAD;
            float share = BodyMath.walkEase(walk);
            offset = offset.add(Mth.cos(yawRad) * stepped * share, 0.0, Mth.sin(yawRad) * stepped * share);
        }
    }

    /**
     * The way the drawn model faces. Over a long way to the station it turns the way it walks, walks, and turns to the
     * station; a step or two, and every way back, it takes as it stands, turning as it goes. The turn itself is soft: it has
     * its own pace, whatever the walk does, and the model is {@link #engaged} until it faces as its player does again.
     */
    private void face(float dt, float partialTick, boolean stay, Vec3 real) {
        float realYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        boolean away = walk > 0.0F || weight > 0.001F;
        if (!turnsToStation || !away && !engaged) {
            yaw = realYaw;
            facing.snap(realYaw);
            engaged = turnsToStation ? false : away;
            turnedBackFor = 0.0F;
            return;
        }
        Vector3fc looked = station.scene() == null ? new Vector3f(8.0F, 8.0F, 8.0F) : station.scene().definition().camera().target();
        Vec3 focus = station.toWorldSteady(looked.x(), looked.y(), looked.z());
        Vec3 standing = spot != null ? spot : real;
        faceYaw = horizontal(focus.subtract(standing)) < 0.15 ? realYaw : yawTo(standing, focus);
        float goal = Mth.rotLerp(BodyMath.smoothstep(0.0F, 1.0F, walk), realYaw, faceYaw);
        // Only on its way to the station: back it steps as it stands, turning to how its player faces as it goes, instead of
        // turning its back on the work, walking, and turning round again.
        float along = spot == null || !stay ? 0.0F : BodyMath.smoothstep(STEP_ASIDE, WALK_ALONG, walkLength);
        if (along > 0.0F) {
            float heading = legYaw;
            float setOff = Mth.rotLerp(BodyMath.smoothstep(0.0F, 0.3F, walk), realYaw, heading);
            float turning = Mth.rotLerp(BodyMath.smoothstep(0.6F, 1.0F, walk), setOff, faceYaw);
            goal = Mth.rotLerp(along, goal, turning);
        }
        if (!engaged) {
            engaged = true;
            facing.snap(realYaw);
        }
        yaw = facing.updateDegrees(goal, dt, TURN_PACE);
        // Back at its player's place: it is theirs again once it faces as they do, or soon enough if they keep turning.
        turnedBackFor = away ? 0.0F : turnedBackFor + dt;
        if (!away && (Math.abs(Mth.wrapDegrees(yaw - realYaw)) < 1.5F || turnedBackFor > 1.2F)) {
            engaged = false;
        }
    }

    /** Runs the gestures; returns how far (scene pixels) they move the working hand from its target now. */
    private Vector3f gestures(float dt, boolean stay, PlayerOptions options, boolean mirror) {
        Vector3f moved = new Vector3f();
        PlayerGesture shot = shotName.isEmpty() ? null : options.gesture(shotName).orElse(null);
        float shotWeight = 0.0F;
        pocket = 0.0F;
        if (shot != null) {
            float t = (clock - shotStart) / shot.seconds();
            if (t >= 1.0F) {
                shotName = "";
            } else if (shot.pocket()) {
                pocket = stay ? BodyMath.strokeEnvelope(t) : 0.0F;
                pocketTime = t;
            } else {
                shotWeight = BodyMath.strokeEnvelope(t);
                float swell = Mth.sin((float) Math.PI * t);
                float phase = (clock - shotStart) / shot.period() * (float) (2.0 * Math.PI);
                moved.add(shot.move().x() * shotWeight, shot.move().y() * shotWeight, shot.move().z() * shotWeight);
                moved.add(Mth.cos(phase) * shot.circle() * swell, Mth.sin(phase) * shot.bob() * swell,
                        Mth.sin(phase) * shot.circle() * swell);
            }
        }
        PlayerGesture lasting = heldName.isEmpty() ? null : options.gesture(heldName).orElse(null);
        boolean on = stay && lasting != null && state.held().equals(heldName);
        heldWeight = Mth.clamp(heldEase.update(on ? 1.0F : 0.0F, dt, GESTURE_PACE), 0.0F, 1.0F);
        if (lasting == null || !on && heldWeight < 0.01F) {
            heldWeight = 0.0F;
            heldEase.snap(0.0F);
            if (!on) {
                heldName = "";
            }
        } else {
            float phase = clock / lasting.period() * (float) (2.0 * Math.PI);
            moved.add(lasting.move().x() * heldWeight, lasting.move().y() * heldWeight, lasting.move().z() * heldWeight);
            moved.add(Mth.cos(phase) * lasting.circle() * heldWeight, Mth.sin(phase) * lasting.bob() * heldWeight,
                    Mth.sin(phase) * lasting.circle() * heldWeight);
        }
        // One pose at a time: what lasts before what passes.
        PlayerGesture posing = lasting != null && heldWeight > 0.0F && lasting.pose().isPresent() ? lasting : shot;
        if (posing != null && posing.pose().isPresent()) {
            float amount = posing == lasting ? heldWeight : Mth.clamp(shotWeight, 0.0F, 1.0F);
            options.pose(posing.pose().get()).ifPresent(gesturePose -> asked.lerp(blend.set(gesturePose, mirror), amount));
        }
        return moved;
    }

    /** The steady part of the lasting gesture's move, which both hands share. */
    private Vector3f heldMove(PlayerOptions options) {
        PlayerGesture lasting = heldName.isEmpty() ? null : options.gesture(heldName).orElse(null);
        return lasting == null ? new Vector3f() : new Vector3f(lasting.move()).mul(heldWeight);
    }

    private boolean bothHands(PlayerOptions options) {
        PlayerGesture lasting = heldName.isEmpty() ? null : options.gesture(heldName).orElse(null);
        if (lasting != null && lasting.bothHands() && heldWeight > 0.05F) {
            return true;
        }
        PlayerGesture shot = shotName.isEmpty() ? null : options.gesture(shotName).orElse(null);
        return shot != null && shot.bothHands();
    }

    /** Where the hand of {@code arm} is while it does nothing: as the pose holds the arm, or hanging. */
    private void restPoint(int arm, float baseLean, float baseTwist, float baseTilt, Vector3f dest) {
        int side = side(arm);
        Vector3f direction = new Vector3f(0.0F, -1.0F, 0.0F);
        float holds = arm == RIGHT ? pose.rightHeld : pose.leftHeld;
        if (holds > 0.001F) {
            Vector3f model = BodyMath.poseArm(arm == RIGHT ? pose.rightArm : pose.leftArm, side, new Vector3f());
            direction.lerp(BodyMath.armDirection(model.x, model.y, model.z, new Vector3f()), holds).normalize();
        }
        BodyMath.shoulder(BodyMath.torso(baseLean, baseTwist, baseTilt, torso), hip, side, dest).add(direction.mul(BodyMath.ARM_LENGTH));
    }

    private void look(float dt, boolean reaching, Vector3f target, Vec3 root, float sin, float cos, PlayerOptions options, float breath) {
        Vector3f eyes = new Vector3f(neck).add(0.0F, BodyMath.EYE_RISE, 0.0F);
        Vector3f at = new Vector3f();
        // Into the book once both hands have it.
        float intoBook = BodyMath.smoothstep(BOOK_SHARED, 1.0F, read);
        if (intoBook > 0.0F) {
            at.set(bookAt);
        } else {
            Vector3fc looked = station.scene() == null ? new Vector3f(8.0F, 8.0F, 8.0F) : station.scene().definition().camera().target();
            toBody(station.toWorld(looked.x(), looked.y(), looked.z()), root, sin, cos, at);
            if (reaching) {
                // At what the hand does, but never off the station after a cursor that has wandered away from it.
                Vector3f off = new Vector3f(target).sub(at);
                float far = off.length();
                at.add(far > LOOK_WITHIN ? off.mul(LOOK_WITHIN / far) : off);
            }
        }
        look.update(at, dt, 1.9F, 1.0F);
        float[] angles = BodyMath.lookAt(eyes, look.value(), MAX_HEAD_YAW, Mth.lerp(intoBook, MAX_HEAD_PITCH, MAX_READ_PITCH));
        float interest = intent.update(reaching || intoBook > 0.0F ? 1.0F : IDLE_LOOK, dt, INTENT_PACE);
        angles[0] *= interest;
        angles[1] *= interest;
        // A head held dead still looks like a statue's: it drifts a little, slower than the breath.
        float drift = 1.5F * Mth.DEG_TO_RAD * breath;
        headYaw = angles[0] + (Mth.sin(clock * 0.53F) + Mth.sin(clock * 0.31F + 1.3F)) * 0.5F * drift;
        headPitch = angles[1] + Mth.sin(clock * 0.41F + 0.7F) * 0.6F * drift;
        lookWeight = options.look();
    }

    /** A point of a node, given in the node's own pixels, in the world. */
    private Vec3 onNode(NodeInstance node, Vector3fc point) {
        Vector3f scene = node.toScene(point.x(), point.y(), point.z());
        return station.toWorld(scene.x, scene.y, scene.z);
    }

    private static float ease(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    private static double horizontal(Vec3 vector) {
        return Math.sqrt(vector.x * vector.x + vector.z * vector.z);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
    }

    /** A point of the world in the model's body space: pixels, {@code x} to its left, {@code z} the way it faces. */
    private static Vector3f toBody(Vec3 world, Vec3 root, float sin, float cos, Vector3f dest) {
        double dx = world.x - root.x;
        double dy = world.y - root.y;
        double dz = world.z - root.z;
        return dest.set((float) (dx * cos + dz * sin) / BodyMath.PIXEL, (float) dy / BodyMath.PIXEL,
                (float) (-dx * sin + dz * cos) / BodyMath.PIXEL);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Onto the model
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Lays the frame's stance over the model as the game and other mods posed it, by {@link #weight}: at 0 nothing changes. Call
     * after the model was set up for this player.
     */
    public void apply(PlayerModel<?> model) {
        float a = weight;
        if (stride > 0.01F) {
            // The walk only this client draws: the legs stride, the arms swing with what the station has not taken of them.
            float step = Mth.cos(swing * 0.6662F) * 1.4F * stride;
            model.rightLeg.xRot += step;
            model.leftLeg.xRot -= step;
            model.rightArm.xRot -= step * 0.5F * (1.0F - a);
            model.leftArm.xRot += step * 0.5F * (1.0F - a);
        }
        if (a <= 0.001F) {
            copyLayers(model);
            return;
        }
        leg(model.rightLeg, pose.rightLeg, -1, a);
        leg(model.leftLeg, pose.leftLeg, 1, a);
        // Off the ground with the rest of the body (the model's y goes down).
        model.rightLeg.y -= rise * a;
        model.leftLeg.y -= rise * a;
        if (hipsBack > 0.01F) {
            // The hips go back under the leaning torso; the feet stay where they stand.
            float tilt = (float) Math.asin(Math.min(hipsBack / BodyMath.HIP_HEIGHT, 1.0F));
            model.rightLeg.z += hipsBack;
            model.leftLeg.z += hipsBack;
            model.rightLeg.xRot -= tilt;
            model.leftLeg.xRot -= tilt;
        }

        Vector3f at = BodyMath.toModel(neck, new Vector3f());
        place(model.body, at, a);
        model.body.xRot = Mth.lerp(a, model.body.xRot, lean);
        model.body.yRot = Mth.lerp(a, model.body.yRot, twist);
        model.body.zRot = Mth.lerp(a, model.body.zRot, -tilt);

        place(model.head, at, a);
        float looks = a * lookWeight;
        model.head.yRot = Mth.lerp(looks, model.head.yRot, headYaw) + pose.head.y * Mth.DEG_TO_RAD * a;
        model.head.xRot = Mth.lerp(looks, model.head.xRot, headPitch) + pose.head.x * Mth.DEG_TO_RAD * a;
        model.head.zRot = Mth.lerp(a, model.head.zRot, -pose.head.z * Mth.DEG_TO_RAD);

        arm(model.rightArm, RIGHT, a);
        arm(model.leftArm, LEFT, a);
        copyLayers(model);
    }

    /** Only the arms, fully in the station's stance: for drawing the player's own hands in the scene. */
    public void applyArms(PlayerModel<?> model) {
        arm(model.rightArm, RIGHT, 1.0F);
        arm(model.leftArm, LEFT, 1.0F);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    private void arm(ModelPart part, int arm, float a) {
        place(part, BodyMath.toModel(armJoint[arm], new Vector3f()), a);
        Quaternionf turn = BodyMath.modelRotation(part.xRot, part.yRot, part.zRot, new Quaternionf());
        float holds = arm == RIGHT ? pose.rightHeld : pose.leftHeld;
        if (holds > 0.001F) {
            Vector3f angles = BodyMath.poseArm(arm == RIGHT ? pose.rightArm : pose.leftArm, side(arm), new Vector3f());
            turn.slerp(BodyMath.modelRotation(angles.x, angles.y, angles.z, new Quaternionf()), a * holds);
        }
        turn.slerp(armTurn[arm], armWeight[arm] * a);
        applied[arm].set(turn);
        Vector3f angles = BodyMath.modelAngles(turn, new Vector3f());
        part.xRot = angles.x;
        part.yRot = angles.y;
        part.zRot = angles.z;
        part.yScale = Mth.lerp(a, 1.0F, armStretch[arm]);
    }

    private static void leg(ModelPart part, Vector3f degrees, int side, float a) {
        part.xRot -= degrees.x * Mth.DEG_TO_RAD * a;
        part.zRot -= side * degrees.y * Mth.DEG_TO_RAD * a;
        part.yRot -= side * degrees.z * Mth.DEG_TO_RAD * a;
    }

    private static void place(ModelPart part, Vector3f at, float a) {
        part.x = Mth.lerp(a, part.x, at.x);
        part.y = Mth.lerp(a, part.y, at.y);
        part.z = Mth.lerp(a, part.z, at.z);
    }

    private static void copyLayers(PlayerModel<?> model) {
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /**
     * A pose's numbers, turned for the player's hand and ready to blend. An arm the pose does not hold is left as the game has
     * it: {@code rightHeld} and {@code leftHeld} say how much the pose holds each, 0 to 1.
     */
    private static final class Values {
        final Vector3f head = new Vector3f();
        final Vector3f body = new Vector3f();
        final Vector3f rightArm = new Vector3f();
        final Vector3f leftArm = new Vector3f();
        float rightHeld;
        float leftHeld;
        final Vector3f rightLeg = new Vector3f();
        final Vector3f leftLeg = new Vector3f();
        final Vector3f offset = new Vector3f();

        Values set(PlayerPose from, boolean mirror) {
            head.set(from.head());
            body.set(from.body());
            offset.set(from.offset());
            Optional<Vector3fc> right = mirror ? from.leftArm() : from.rightArm();
            Optional<Vector3fc> left = mirror ? from.rightArm() : from.leftArm();
            rightHeld = right.isPresent() ? 1.0F : 0.0F;
            leftHeld = left.isPresent() ? 1.0F : 0.0F;
            rightArm.set(right.orElse(ZERO));
            leftArm.set(left.orElse(ZERO));
            rightLeg.set(mirror ? from.leftLeg() : from.rightLeg());
            leftLeg.set(mirror ? from.rightLeg() : from.leftLeg());
            if (mirror) {
                head.mul(1.0F, -1.0F, -1.0F);
                body.mul(1.0F, -1.0F, -1.0F);
                offset.mul(-1.0F, 1.0F, 1.0F);
            }
            return this;
        }

        void copy(Values from) {
            head.set(from.head);
            body.set(from.body);
            offset.set(from.offset);
            rightArm.set(from.rightArm);
            leftArm.set(from.leftArm);
            rightHeld = from.rightHeld;
            leftHeld = from.leftHeld;
            rightLeg.set(from.rightLeg);
            leftLeg.set(from.leftLeg);
        }

        /**
         * Goes {@code amount} of the way to {@code other}. An arm only this one holds stays as it is held; one only the other
         * holds is taken up by it as the amount grows, instead of at once half way.
         */
        void lerp(Values other, float amount) {
            head.lerp(other.head, amount);
            body.lerp(other.body, amount);
            offset.lerp(other.offset, amount);
            rightLeg.lerp(other.rightLeg, amount);
            leftLeg.lerp(other.leftLeg, amount);
            rightHeld = lerpArm(rightArm, rightHeld, other.rightArm, other.rightHeld, amount);
            leftHeld = lerpArm(leftArm, leftHeld, other.leftArm, other.leftHeld, amount);
        }

        private static float lerpArm(Vector3f arm, float held, Vector3f other, float otherHeld, float amount) {
            if (otherHeld <= 0.0F) {
                return held;
            }
            if (held <= 0.0F) {
                arm.set(other);
                return otherHeld * amount;
            }
            arm.lerp(other, amount);
            return Mth.lerp(amount, held, otherHeld);
        }

        /** Comes {@code share} nearer to {@code goal}: what the body holds follows what is asked of it. */
        void follow(Values goal, float share) {
            head.lerp(goal.head, share);
            body.lerp(goal.body, share);
            offset.lerp(goal.offset, share);
            rightLeg.lerp(goal.rightLeg, share);
            leftLeg.lerp(goal.leftLeg, share);
            rightHeld = followArm(rightArm, rightHeld, goal.rightArm, goal.rightHeld, share);
            leftHeld = followArm(leftArm, leftHeld, goal.leftArm, goal.leftHeld, share);
        }

        private static float followArm(Vector3f arm, float held, Vector3f goal, float goalHeld, float share) {
            if (goalHeld > 0.0F) {
                if (held <= 0.001F) {
                    // Not held till now: taken up where the goal has it, the hold growing.
                    arm.set(goal);
                } else {
                    arm.lerp(goal, share);
                }
            }
            return Mth.lerp(share, held, goalHeld);
        }
    }
}
