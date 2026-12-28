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
import com.pockyl.diegesis.api.scene.player.PlayerGait;
import com.pockyl.diegesis.api.scene.player.PlayerGesture;
import com.pockyl.diegesis.api.scene.player.PlayerGrip;
import com.pockyl.diegesis.api.scene.player.PlayerKey;
import com.pockyl.diegesis.api.scene.player.PlayerLively;
import com.pockyl.diegesis.api.scene.player.PlayerOptions;
import com.pockyl.diegesis.api.scene.player.PlayerPose;
import com.pockyl.diegesis.api.scene.player.PlayerReach;
import com.pockyl.diegesis.api.scene.player.PlayerSit;
import com.pockyl.diegesis.api.scene.player.PlayerStrain;
import com.pockyl.diegesis.api.scene.player.PlayerTool;
import com.pockyl.diegesis.api.scene.player.PlayerWalk;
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
public class BodyAnimation {
    private static final int RIGHT = 0;
    private static final int LEFT = 1;
    private static final Vector3fc ZERO = new Vector3f();
    /** How quickly (per second) the turn that keeps an arm out of the body follows a change: smooth, yet within a tenth of a second. */
    private static final float CLEAR_PACE = 22.0F;
    /** How quickly the model sits down at its rest place (walk.sit): there in about nine tenths of a second. */
    private static final float SIT_PACE = 0.7F;
    /** How far the legs swing per block walked, as the game's own walk. */
    private static final float STRIDE = 4.0F;
    /** {@code walk.follow}: degrees two models keep apart round a round station, and a new goal nearer than this is not walked to. */
    private static final float ROUND_APART = 40.0F;
    private static final float REGOAL = 10.0F;
    /** Degrees the camera turns round the station before the own model takes its place beside the new view. */
    private static final float HOME_SLACK = 40.0F;
    /** Of its way round, how far a model has come before a gesture that waited for it plays. */
    private static final float ARRIVED = 0.88F;
    /** A way round shorter than this (degrees) is a side step: no turning to walk it, and a gesture does not wait. */
    private static final float SIDE_STEP = 22.0F;
    /**
     * Round a round station the model takes small quick steps, each as long as its legs swing (the foot it stands on stays where
     * it is): the legs swing at most this far (radians), less when it goes slowly, never less than {@link #STEP_LEAST}.
     */
    private static final float STEP_SWING = 0.5F;
    private static final float STEP_LEAST = 0.16F;
    private static final float LEG_LENGTH = 12.0F * BodyMath.PIXEL;
    /** The arms swing this share of the legs' swing while they have nothing to do. */
    private static final float ARM_SWING = 0.6F;
    /** On tiptoe: how far (radians) the other leg is lifted back and the free arm goes out, and how much they wobble. */
    private static final float TIPTOE_LEG = 0.95F;
    private static final float TIPTOE_ARM = 0.9F;
    private static final float TIPTOE_WOBBLE = 0.07F;
    /** reach.strain: how far (radians) both legs tip back as the heels come up, standing on the toes. */
    private static final float TOES_TILT = 0.1F;
    /** reach.strain: how long (seconds) after the shot starts the work's gesture may still give way to the straining one. */
    private static final float STRAIN_PICK = 0.15F;
    /** reach.strain: degrees the body sways on one toe, a little unsteady. */
    private static final float STRAIN_WOBBLE = 1.2F;
    /**
     * A stroll goes to the other side of the view this share of the times, and ends at least the first (or the model's own
     * {@code beside}, if more) and at most the second (degrees) round from the camera's side: never nearer the camera than its
     * place, not quite behind the station.
     */
    private static final float STROLL_OVER = 0.25F;
    private static final float STROLL_NEAREST = 50.0F;
    /**
     * {@code walk.away}: work within this many degrees of the camera's side is stood by on the side the model comes from; past it
     * at least {@code aside} degrees, then this many more at a time up to the most: out of the camera's line to it, and on round
     * towards the station's edge as the camera sees it while the hand still gets to the work ({@code AWAY_REACH}, pixels from
     * the model's middle, level), so it covers as little of the station as it can.
     */
    private static final float AWAY_EVEN = 6.0F;
    private static final float AWAY_STEP = 4.0F;
    private static final float AWAY_MOST = 80.0F;
    private static final double AWAY_REACH = 13.0 / 16.0;
    /**
     * A lively body at work turns so that its working shoulder ({@code SHOULDER_OUT} pixels off its middle) comes this share of
     * the way to facing the thing.
     */
    private static final float SHOULDER_OUT = BodyMath.SHOULDER_SIDE + BodyMath.ARM_AXIS;
    private static final float SHOULDER_TURN = 0.6F;
    private static final float STROLL_FURTHEST = 150.0F;
    /** How long (seconds) a hop for a thing out of reach on tiptoe lasts, its top at the gesture's touch. */
    private static final float HOP_SECONDS = 0.42F;
    /** A side step parts the legs this share of a step forward's swing. */
    private static final float SIDE_SPREAD = 0.55F;
    /** The body comes this share of the way down that straight legs apart would bring it: knees give. */
    private static final float STEP_DIP = 0.6F;
    /**
     * Round a round station a way longer than the first (blocks) is walked facing the way it goes, turned there first and to the
     * thing again at the end; one shorter than the second is side-stepped, facing the thing; between, a share of each.
     */
    private static final float WALK_FACING = 0.6F;
    private static final float SIDE_STEPPED = 0.3F;
    /** How long (seconds) and how deep (pixels) it settles as it stops. */
    private static final float SETTLE_SECONDS = 0.45F;
    private static final float SETTLE_DEPTH = 0.9F;
    /** On its way to a thing round the station the hand is before the belly until this share of the way, then goes to it. */
    private static final float CARRY_UNTIL = 0.55F;
    /** A change of its distance from the station's middle smaller than this (blocks) is not walked. */
    private static final float RADIUS_STEP = 0.06F;
    /**
     * {@code walk.lively}: a calm walk's top pace (blocks a second) at the default {@code walk.speed}; a way shorter than this
     * (blocks) is walked in the gait for a step or two; how high (pixels) a hop of a step goes.
     */
    private static final float LIVELY_TOP = 1.6F;
    private static final float NEAR_WAY = 0.45F;
    private static final float STEP_HOP = 1.4F;
    /** The arms and the head go on a little after the legs and the body: their springs (a second) and damping. */
    private static final float ARM_SWAY = 2.3F;
    private static final float ARM_SWAY_DAMPING = 0.32F;
    private static final float HEAD_BOB = 2.8F;
    private static final float HEAD_BOB_DAMPING = 0.38F;
    /** How quickly (a second) its weight goes from one foot to the other, how far (degrees) the body tilts and the free leg bends. */
    private static final float SHIFT_PACE = 0.8F;
    private static final float SHIFT_TILT = 2.5F;
    private static final float SHIFT_LEG = 6.0F;
    /** walk.lively stances: seconds to the first change, the least and most to each next, how quickly (a second) one flows into the next. */
    private static final float STANCE_FIRST = 6.0F;
    private static final float STANCE_LEAST = 7.0F;
    private static final float STANCE_MOST = 14.0F;
    private static final float STANCE_PACE = 0.55F;
    /** How quickly (a second) the body goes into a gait's stance and out of it. */
    private static final float GAIT_STANCE = 0.9F;
    /** Kinds of way round a round station, for the gait it is walked in. */
    private static final int WAY_WORK = 0;
    private static final int WAY_DONE = 1;
    private static final int WAY_STROLL = 2;
    private static final int WAY_BACK = 3;
    private static final int WAY_HOME = 4;
    /** Work given by code: each piece still waiting makes the model this much quicker (walk and gesture), up to three. */
    private static final float WORK_HURRY = 0.35F;
    /** How quickly a model fades out of the way and back, and how wide it is for that (blocks from its middle). */
    private static final float FADE_PACE = 7.0F;
    private static final double MODEL_GIRTH = 0.42;
    /** For the station's middle only the body itself counts: a model beside the middle is not in its way. */
    private static final double MIDDLE_GIRTH = 0.24;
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
    /** walk.lively: a critically damped spring has nearly settled (nineteen twentieths) after this many over its rate (radians a second). */
    private static final float FLOW_SETTLES = 4.74F;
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
    // walk.round and walk.follow: round the station, degrees about its middle (0 east, 90 south), the arc walked now.
    private float roundAt = Float.NaN;
    private float roundGoal = Float.NaN;
    private float roundFrom;
    private float roundSpan;
    private float roundT = 1.0F;
    private float roundSeconds = 1.0F;
    private float roundHeading;
    private float roundTurn;
    private float homeAngle = Float.NaN;
    private Vec3 roundOffset = Vec3.ZERO;
    /** Round a round station: where the legs are in their steps (radians), how far they swing now, how far the body dips. */
    private float stepPhase;
    private float stepSwing;
    private float stepDip;
    /** Seconds since it stopped after a way round; it settles meanwhile. */
    private float settled = Float.MAX_VALUE;
    /** How far (blocks) from the station's middle it stands now, and from where to where it goes; the length of the way. */
    private float roundRadius;
    private float radiusFrom;
    private float radiusTo;
    private float roundLength;
    /** {@code walk.lively}: the way walked now, whether the round walk is one, the gait the legs step in (null: the plain steps). */
    private final LivelyWay way = new LivelyWay();
    private boolean onWay;
    private PlayerGait stepGait;
    /** Blocks walked this frame round the station and on the walk up, for the steps. */
    private float roundMoved;
    private float walkedUp;
    /** This step's own length (a share of the gait's), whether it is a hop, and which step it is. */
    private float stepVary = 1.0F;
    private boolean hopStep;
    private int stepCount;
    /** The idle arms' swing and the head's bob, each a spring that goes on a little after the legs stop. */
    private float armSway;
    private float armSwayRate;
    private float headBob;
    private float headBobRate;
    /** Standing: seconds to the next shift of its weight, where it goes (-1 left foot, 1 right), where it is. */
    private float shiftIn = 2.5F;
    private float shiftGoal;
    private final BodyMath.Soft shifting = new BodyMath.Soft();
    /**
     * walk.lively, its {@code flow} (seconds; 0: off): how fast the pose moves now, the pose before the beat of a gesture is laid
     * over it, which beat pose and how much of it, the pose of the gesture just passed into the next and when that began, the
     * share of the gait's pose.
     */
    private float flow;
    private final Values poseRate = new Values();
    private final Values unbeaten = new Values();
    private boolean beaten;
    private String beatName = "";
    private float beatAmount;
    private String leavingName = "";
    private float leavingStart;
    private float leavingFor;
    private final BodyMath.Soft gaitShare = new BodyMath.Soft();
    /** walk.lively stances: the one it stands in now and the one before (empty: the scene's idle), seconds to the next. */
    private String stanceNow = "";
    private String stanceBefore = "";
    private float stanceIn = STANCE_FIRST;
    private final BodyMath.Soft stanceShare = new BodyMath.Soft();
    /** A glance about: seconds left, and where at (world). */
    private float glanceLeft;
    private Vec3 glanceAt = Vec3.ZERO;
    /** Work given by code ({@code DiegesisClient.queueWork}): waiting, the piece done now, whether its touch has come. */
    private final java.util.ArrayDeque<com.pockyl.diegesis.api.client.ModelWork> works = new java.util.ArrayDeque<>();
    private com.pockyl.diegesis.api.client.ModelWork work;
    private boolean touched;
    /** Per arm, the turn about the shoulder that keeps it out of the torso and the head, as eased so far; when last eased. */
    private final Quaternionf[] clearing = {new Quaternionf(), new Quaternionf()};
    private float clearedAt = Float.NaN;
    private boolean touchDue;
    /** How much quicker than its own pace the model does the piece of work now, and the gesture playing now. */
    private float workPace = 1.0F;
    private float shotPace = 1.0F;
    /** Seconds since a gesture last played at a thing; a gesture that started a way round waits for the arrival. */
    private float sinceWork = Float.MAX_VALUE;
    /** The last piece of work is done, and the model is to step back from it ({@code walk.step_back}). */
    private boolean stepBackDue;
    /**
     * walk.sit: sits at its rest place in {@link #sitPose} ({@link #seatAmount} of the way down), is to sit on arriving there,
     * is getting up for work (since {@link #getUpStart}, for {@link #getUpFor} seconds, from {@link #seatAtGetUp} down).
     */
    private boolean sitting;
    private boolean seatDue;
    private boolean gettingUp;
    private boolean standingUp;
    private float getUpStart;
    private float getUpFor;
    private float seatAtGetUp;
    private float seatAmount;
    private String sitPose = "";
    private String lastSit = "";
    /** How many times it sat down here: the same choice of pose on every client. */
    private int sat;
    private final BodyMath.Soft seat = new BodyMath.Soft();
    /** The last piece of work is done, and the model is to go aside after {@code walk.linger} seconds ({@code walk.stays}). */
    private boolean restDue;
    /** Seconds since the last piece of work was done. */
    private float sinceDone = Float.MAX_VALUE;
    /** The model's own gesture after the last piece of work ({@code on.done}) is due, and whether it plays now. */
    private boolean doneDue;
    /** The last piece of work is done: the model faces it while it goes aside and is glad, but reaches for it no more. */
    private boolean afterWork;
    /** The beat of an idle gesture that strolls first ({@code stroll}), not yet set off on; -1 for none. */
    private int strollBeat = -1;
    /** The camera's side (degrees round the middle) the next way round must not pass; NaN for any way. */
    private float avoidAngle = Float.NaN;
    private boolean doneShot;
    /** The gesture after work played last: not the next one. */
    private String lastDone = "";
    /** It steps back: it keeps facing the way it faced, not the way it goes. */
    private boolean backing;
    private boolean newWork;
    private final Vector3f workTarget = new Vector3f();
    private String waitingShot = "";
    private boolean workHeld;
    /** How much of the model is drawn (alpha): less while it stands between the working player's camera and the cursor. */
    private float fade = 1.0F;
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
    private Vec3 groundOffset = Vec3.ZERO;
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
    /** The poses of the keys before and after the moment of a gesture played as keys. */
    private final Values keyFrom = new Values();
    private final Values keyTo = new Values();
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
    /** Where the working hand's tip is, body space. */
    private final Vector3f handAt = new Vector3f();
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
    /** The part of {@link #rise} the model holds, without its hop; whether it stands on the stool, and how far on tiptoe (0 to 1). */
    private float heldRise;
    private boolean onStool;
    private float tiptoe;
    /** The working arm while on tiptoe: the leg on its other side is lifted. */
    private int tiptoeArm = RIGHT;
    /**
     * reach.strain: the shot is the straining stand-in for the work's gesture; how far (0 to 1) it stands on the toes of both
     * feet, how far (radians) the body leans to the reaching hand, how far (0 to 1) into its settle it is after coming down.
     */
    private boolean strained;
    private float onBothToes;
    private float strainTilt;
    private float settling;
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
    /** The same reach without rising: whether the arm gets there flat-footed (reach.tiptoe). */
    private final BodyMath.Reach flat = new BodyMath.Reach();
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

    /** Where the model's feet would be on the ground, from its player: {@link #offset} without its own ups and downs. */
    public Vec3 groundOffset() {
        return groundOffset;
    }

    /** How high (blocks) the model's feet are off the ground now: a hop, a pose shifted up, the rise of a reach. */
    public float airborne() {
        return (float) Math.max(0.0, offset.y - groundOffset.y) + Math.max(0.0F, rise) * weight * BodyMath.PIXEL;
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

    /** A piece of work for the model, done after those before it. */
    void queue(com.pockyl.diegesis.api.client.ModelWork next) {
        works.add(next);
    }

    /**
     * Forgets {@code piece} ({@code DiegesisClient.cancelWork}): one waiting its turn is dropped; the one under way stops before
     * its touch (the model does not go on to it or play its gesture there, and what it carried for it leaves its hand). Its
     * {@code done} is called at once without a hand. False when it is not this model's, or its hand already got there.
     */
    boolean cancel(com.pockyl.diegesis.api.client.ModelWork piece) {
        for (java.util.Iterator<com.pockyl.diegesis.api.client.ModelWork> waiting = works.iterator(); waiting.hasNext(); ) {
            if (waiting.next() == piece) {
                waiting.remove();
                finish(piece, null);
                return true;
            }
        }
        if (work != piece || touched) {
            return false;
        }
        work = null;
        touchDue = false;
        if (waitingShot.equals(piece.gesture())) {
            waitingShot = "";
        }
        if (shotName.equals(piece.gesture()) || strained) {
            shotName = "";
        }
        strained = false;
        finish(piece, null);
        if (works.isEmpty()) {
            // As after the last piece, but nothing was done: no joy over it and no step back to see it.
            PlayerWalk walk = options().walk();
            afterWork = true;
            restDue = walk.stays() && walk.rests() && walk.beside() != 0.0F;
            sinceDone = 0.0F;
        }
        return true;
    }

    /** Every piece of work not done yet is given up: its {@code done} is called at once, without a hand, so nothing waits on it. */
    void dropWork() {
        if (work != null && !touched) {
            finish(work, null);
        }
        work = null;
        touched = false;
        touchDue = false;
        while (!works.isEmpty()) {
            finish(works.poll(), null);
        }
    }

    private static void finish(com.pockyl.diegesis.api.client.ModelWork piece, Vec3 hand) {
        try {
            piece.done().accept(hand);
        } catch (RuntimeException e) {
            com.pockyl.diegesis.DiegesisMod.LOGGER.warn("A station's work for the player's model failed", e);
        }
    }

    /**
     * Takes up the next piece of work once the model stands at the station with nothing in hand: round a round station that
     * follows the work it walks there first and plays the gesture on arrival, elsewhere it plays it from where it stands.
     */
    private void startWork(boolean stay, PlayerOptions options) {
        if (work != null || works.isEmpty() || !stay || walk < 1.0F) {
            return;
        }
        work = works.poll();
        strained = false;
        touched = false;
        touchDue = false;
        workPace = 1.0F + WORK_HURRY * Math.min(works.size(), 3);
        workTarget.set(work.point());
        workHeld = true;
        afterWork = false;
        if (rounds(options) && spot != null && options.walk().follow()) {
            newWork = true;
            waitingShot = work.gesture();
            shotName = "";
        } else {
            shotName = work.gesture();
            shotStart = clock;
            shotPace = workPace;
        }
    }

    /** Starts where another animation of this player has the model, so it walks on from there instead of jumping back. */
    void carryOn(BodyAnimation from) {
        carried = from.offset;
        rise = from.rise;
        heldRise = from.heldRise;
        rising.snap(from.heldRise);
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
        } else if (next.active() && next.beat() != state.beat() && !next.shot().isEmpty() && work == null && works.isEmpty()
                && !doneShot) {
            // While it works through the pieces it was given, no other gesture cuts in.
            shotName = next.shot();
            shotStart = clock;
            if (next.reaching()) {
                // A gesture at a thing: a model that follows the work goes to it.
                newWork = true;
                workTarget.set(next.target());
            } else if (options().gesture(shotName).filter(gesture -> gesture.stroll() > 0.0F).isPresent()) {
                // An idle gesture with a stroll first: where to is worked out from the beat, so every client agrees.
                strollBeat = next.beat();
            }
        }
        if (next.active() && !next.held().isEmpty() && !next.held().equals(heldName)) {
            heldName = next.held();
        }
        state = next;
    }

    /** What the model's player does at the station, as their client last said. */
    public BodyState bodyState() {
        return state;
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
     * player's own model, whose carried thing is drawn in the scene itself, unless the scene has it in the fist
     * ({@code reach.tool.hold_items}).
     */
    public ItemStack carried() {
        boolean forWork = work != null && !touched && !work.item().isEmpty();
        if (weight <= 0.5F || player.isLocalPlayer() && !forWork && !reachOptions().tool().holdItems() || inFist.value() < 0.03F) {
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

    /** Whether what the cursor carries is in the model's fist now, not over the scene ({@code reach.tool.hold_items}). */
    public boolean holdsItems() {
        return weight > 0.5F && reachOptions().tool().holdItems();
    }

    /** What the fist holds, step by step: the item the player carries, kept while it slips out. */
    private void carry(float dt, boolean stay) {
        // What a piece of work is done with is in the hand until the touch, before anything the cursor carries.
        ItemStack forWork = stay && work != null && !touched ? work.item() : ItemStack.EMPTY;
        Item item = !forWork.isEmpty() ? forWork.getItem() : stay && state.active() && !carriedInScene ? state.carried() : Items.AIR;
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
            carriedTool = forWork.isEmpty() && state.tool();
        }
        if (item != Items.AIR && item != carriedItem) {
            carriedItem = item;
            carriedStack = forWork.isEmpty() ? new ItemStack(item) : forWork.copyWithCount(1);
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
                armWeight[RIGHT], palm[LEFT].x, palm[LEFT].y, palm[LEFT].z, armWeight[LEFT], read, inFist.value(), stride)
                + (Float.isNaN(roundAt) ? "" : String.format(java.util.Locale.ROOT, " round=%.0f>%.0f home=%.0f t=%.2f fade=%.2f",
                roundAt, roundGoal, homeAngle, roundT, fade));
    }

    /** Seconds this animation has run: for the pages of the book. */
    public float clock() {
        return clock;
    }

    /** Whether the model is on its way round the station, at work given by code, or glad of it: no idle gesture now. */
    boolean occupied() {
        return roundT < 1.0F || !waitingShot.isEmpty() || !shotName.isEmpty() || work != null || !works.isEmpty() || doneDue || doneShot
                || restDue || strollBeat >= 0 || sitting || gettingUp;
    }

    /** How high (model pixels) the stool under the risen model stands now; 0 for none. */
    public float stool() {
        return onStool ? rise * weight : 0.0F;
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
        if (!stay && (decided || gone) && (work != null || !works.isEmpty())) {
            // Gone from the station before the work was done: it is given up, and the station shows it at once.
            dropWork();
        }
        if (spot != null && horizontal(spot.subtract(real)) > options.walk().maxDistance() + 1.5) {
            // Carried off (a piston, a current): the model does not trail behind on a string.
            stay = false;
        }
        startWork(stay, options);
        // walk.lively: the legs step in the gait of the way walked now (a plain walk on the way up and back).
        PlayerLively lively = rounds(options) ? options.walk().lively().orElse(null) : null;
        stepGait = lively == null ? null : onWay ? way.gait() : PlayerGait.WALK;
        follow(dt, stay, options);
        walk(dt, stay, real, options);
        if (rounds(options)) {
            step(dt, roundMoved + walkedUp);
        }
        fade(dt, stay, options);

        float aim = stay ? BodyMath.smoothstep(ARRIVE_FROM, 1.0F, walk) : 0.0F;
        weight = Mth.clamp(stance.update(aim, dt, stay ? STANCE_IN : STANCE_OUT), 0.0F, 1.0F);
        face(dt, partialTick, stay, real);
        if (!stay && walk <= 0.0F && weight < 0.01F && !engaged) {
            // Back where the player stands and facing as they do. One whose player only ducked or sat up stays for when they
            // stand again.
            weight = 0.0F;
            stance.snap(0.0F);
            offset = Vec3.ZERO;
            groundOffset = Vec3.ZERO;
            stride = 0.0F;
            read = 0.0F;
            bookSize = 0.0F;
            finished = gone || !state.active();
            return;
        }
        makeRoom(dt, stay);

        boolean mirror = mirrored(options);
        flow = lively == null ? 0.0F : lively.flow();
        beatAmount = 0.0F;
        asked.set(options.pose(options.idle()).orElse(PlayerPose.STAND), mirror);
        if (lively != null && !lively.stances().isEmpty()) {
            stance(dt, stay, lively, options, mirror);
        }
        if (gettingUp) {
            // Up as the get-up goes: down in the seat for its first half, standing at its end.
            float up = Mth.clamp((clock - getUpStart) / Math.max(getUpFor, 0.01F), 0.0F, 1.0F);
            // A get-up gesture's keys hold the body between them: the seat must be gone by the last, which goes to the stance.
            boolean keyed = !shotName.isEmpty() && shotName.equals(options.walk().sit().map(PlayerSit::getUp).orElse(""));
            seatAmount = seatAtGetUp * (1.0F - (keyed ? BodyMath.smoothstep(0.3F, 0.6F, up) : BodyMath.smoothstep(0.0F, 1.0F, up)));
            seat.snap(seatAmount);
        } else {
            seatAmount = Mth.clamp(seat.update(sitting ? 1.0F : 0.0F, dt, SIT_PACE), 0.0F, 1.0F);
        }
        Vector3f gestureOffset = gestures(dt, stay, options, mirror);
        if (lively != null) {
            livelyStance(dt, stay, lively, options, mirror);
        }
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
            poseRate.zero();
        } else if (flow > 0.0F) {
            // walk.lively: the body follows on a spring, setting off gently towards a new pose; a gesture's beats go over it
            // after, as quick as they are.
            if (beaten) {
                pose.copy(unbeaten);
            }
            pose.flow(asked, poseRate, dt, FLOW_SETTLES / flow);
            beaten = beatAmount > 0.0F;
            if (beaten) {
                unbeaten.copy(pose);
                float amount = beatAmount;
                options.pose(beatName).ifPresent(beatPose -> pose.lerp(blend.set(beatPose, mirror), amount));
            }
        } else {
            pose.follow(asked, 1.0F - (float) Math.exp(-dt * POSE_PACE));
        }

        // The pose's own shift moves the whole model, in the way it faces.
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);
        float shift = weight * BodyMath.PIXEL;
        // Steps round a round station: the body dips as the legs part, and settles as it stops.
        // A lively walk steps from the first step on, before the model is in its stance.
        float dipShift = stepGait != null ? BodyMath.PIXEL : shift;
        float up = pose.offset.y * shift - stepDip * dipShift;
        Vec3 root = real.add(offset).add((-pose.offset.x * cos - pose.offset.z * sin) * shift, up,
                (-pose.offset.x * sin + pose.offset.z * cos) * shift);
        offset = root.subtract(real);
        // The feet on the ground there: the pose's shift up or down and the dip of the steps are the model's own, not the ground's.
        groundOffset = offset.subtract(0.0, up, 0.0);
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
        // reach.tool.hold_items: so is everything else it carries.
        boolean heldInFist = toolInFist || holdsItems() && stay;
        if (carriedThing != null) {
            carriedThing.setInHand(heldInFist);
        }
        carriedInScene = carriedThing != null && !carriedThing.item().isEmpty() && !heldInFist;
        float toolWanted = reachOptions.tool().tilt() + Mth.clamp(-gestureOffset.y * reachOptions.tool().swing(), -50.0F, 50.0F);
        carry(dt, stay && weight > 0.5F);
        // After its last piece of work the model only faces what it did: its hands are free to be glad.
        boolean reaching = stay && (state.reaching() || workHeld && !afterWork) && weight > 0.5F && !atBook;
        if (gettingUp || seatAmount > 0.05F) {
            // Sitting, or still getting up (walk.sit): the hands are the seat's until it stands.
            reaching = false;
        }
        // Gone round to a thing to play its gesture there: the hand goes to that thing, wherever the cursor is now.
        Vector3fc worked = workHeld && (work != null || !state.reaching() || !waitingShot.isEmpty()) ? workTarget : state.target();
        // A thing held by a grip of the scene: the hand is on that point of it, where this client draws it.
        boolean holding = reaching && state.holds() && work == null;
        NodeInstance gripped = holding && live ? station.scene().node(state.grip()) : null;
        PlayerGrip grip = gripped == null || !gripped.isVisible() ? null : options.grip(state.grip()).orElse(PlayerGrip.ORIGIN);
        Vector3f target = new Vector3f();
        // What the eyes are on, when not where the hand goes.
        Vector3f seen = null;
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
        } else if (reaching && carriedInScene && work == null) {
            Vector3fc at = carriedThing.position();
            toBody(station.toWorld(at.x(), at.y() - CARRY_UNDER, at.z()), root, sin, cos, target);
            onThing = true;
        } else if (reaching) {
            // A thing in the hand is held from under it; an empty hand stays a little above what it reaches for.
            float lift = state.carried() != Items.AIR ? -CARRY_UNDER : reachOptions.lift();
            toBody(station.toWorld(worked.x() + gestureOffset.x, worked.y() + lift + gestureOffset.y,
                    worked.z() + gestureOffset.z), root, sin, cos, target);
            steady = toBody(station.toWorld(worked.x(), worked.y() + lift, worked.z()), root, sin, cos,
                    new Vector3f());
            if (workHeld && roundT < 1.0F) {
                // On its way round to the thing the hand is before the belly, and goes out to the thing as the model comes up;
                // the eyes are on the thing all the way.
                seen = new Vector3f(target);
                float out = BodyMath.smoothstep(CARRY_UNTIL, 0.95F, roundT);
                Vector3f before = new Vector3f(side(working) * 2.5F, hip.y + 5.5F, hip.z + 4.0F);
                target.set(new Vector3f(before).lerp(target, out));
                steady.set(before.lerp(steady, out));
            }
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
        if (reaching && maxRise > 0.0F && reachOptions.tiptoe() > 0.0F) {
            // On tiptoe only for what the arm cannot reach standing: a thing at the chest is reached flat-footed.
            BodyMath.solve(aimed, side(working), grounded, baseLean, baseTwist, baseTilt, maxLean, maxTwist, reachOptions.minStretch(),
                    reachOptions.maxStretch(), 0.0F, obstacle, flat);
            if (flat.reached) {
                maxRise = 0.0F;
                standing.reset();
            } else {
                // reach.strain: out of reach standing, the work's gesture gives way to one that leaves time to strain for it.
                String straining = reachOptions.strain().map(PlayerStrain::gesture).orElse("");
                if (!straining.isEmpty() && work != null && !touched && !strained && shotName.equals(work.gesture())
                        && clock - shotStart < STRAIN_PICK && options.gesture(straining).isPresent()) {
                    shotName = straining;
                    strained = true;
                }
            }
        }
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
        // On tiptoe (reach.tiptoe) the model holds no more than that and hops for the rest at the gesture's touch (reach.hop);
        // the stool is for more than both, or for every rise without tiptoe.
        float toes = reachOptions.tiptoe();
        onStool = reachOptions.stool() && (toes <= 0.0F || height > toes + reachOptions.hop() + 0.05F);
        boolean onToes = toes > 0.0F && !onStool;
        float hold = onToes ? (reaching ? Math.min(height, toes) : 0.0F) : height;
        PlayerStrain strain = onToes && reaching ? reachOptions.strain().orElse(null) : null;
        float sinceTouch = strain == null ? Float.NaN : sinceTouch(options);
        if (!Float.isNaN(sinceTouch)) {
            // reach.strain: flat-footed, looking up, until the toes' time; down off them a moment after the touch.
            hold *= BodyMath.smoothstep(-strain.toes(), -strain.toes() + 0.3F, sinceTouch)
                    * (1.0F - BodyMath.smoothstep(0.4F, 0.75F, sinceTouch));
        }
        heldRise = Math.max(0.0F, rising.update(hold, dt, hold > heldRise ? RISE_UP : stay ? RISE_DOWN : RISE_AWAY));
        float hopShare = Float.isNaN(sinceTouch) ? hopCurve(options) : strainHop(strain, sinceTouch);
        float hop = onToes && reaching ? Math.min(Math.max(0.0F, height - toes), reachOptions.hop()) * hopShare : 0.0F;
        float onToesShare = onToes ? Mth.clamp(heldRise / Math.min(toes, 1.0F), 0.0F, 1.0F) : 0.0F;
        tiptoe = onToesShare;
        tiptoeArm = working;
        rise = heldRise + hop;
        float tiltGoal = 0.0F;
        float settleGoal = 0.0F;
        if (!Float.isNaN(sinceTouch)) {
            // Both heels up first, then the other leg back; the body in a line to the hand as far as it is up.
            tiptoe = onToesShare * BodyMath.smoothstep(-strain.lift(), -strain.lift() + 0.22F, sinceTouch);
            float wanted = toes + 0.5F * Math.min(Math.max(0.0F, height - toes), reachOptions.hop());
            float stretched = Mth.clamp(rise / Math.max(wanted, 0.5F), 0.0F, 1.0F);
            tiltGoal = -side(working) * (strain.tilt() * stretched + STRAIN_WOBBLE * tiptoe * Mth.sin(clock * 6.3F)) * Mth.DEG_TO_RAD;
            if (height > 0.05F) {
                settleGoal = sinceTouch > 0.55F && sinceTouch < 1.25F ? Mth.sin((float) Math.PI * (sinceTouch - 0.55F) / 0.7F) : 0.0F;
            }
        }
        onBothToes = onToesShare;
        strainTilt = Mth.lerp(Math.min(1.0F, dt * 10.0F), strainTilt, tiltGoal);
        settling = settleGoal > settling || Float.isNaN(sinceTouch) ? Mth.lerp(Math.min(1.0F, dt * 8.0F), settling, settleGoal)
                : settleGoal;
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
        if (stepGait != null) {
            // It sways onto the foot it stands on, step by step.
            tilt += stepGait.sway() * Mth.DEG_TO_RAD * walking() * Mth.sin(stepPhase);
            followThrough(dt);
        }
        tilt += strainTilt;
        float leanNow = lean + breathing + settling * reachOptions.strain().map(PlayerStrain::settle).orElse(0.0F) * Mth.DEG_TO_RAD;
        BodyMath.torso(leanNow, twist, tilt, torso);
        BodyMath.onTorso(torso, hip, 0.0F, BodyMath.NECK_RISE, neck);
        for (int arm = 0; arm < 2; arm++) {
            int side = side(arm);
            BodyMath.aim(palm[arm], side, hip, leanNow, twist, tilt, reachOptions.minStretch(), reachOptions.maxStretch(), reach);
            BodyMath.armRotation(reach.direction, armTurn[arm]);
            armStretch[arm] = Mth.lerp(armWeight[arm], 1.0F, reach.stretch);
            BodyMath.onTorso(torso, hip, side * BodyMath.SHOULDER_SIDE, BodyMath.SHOULDER_RISE, armJoint[arm]);
            if (arm == working) {
                handAt.set(reach.direction).mul(BodyMath.ARM_LENGTH * armStretch[arm]).add(reach.shoulder);
            }
        }
        if (touchDue) {
            // The work is done: the hand lets go of what it carried there, and the station shows it where the hand is.
            touchDue = false;
            touched = true;
            inFist.snap(0.0F);
            carriedItem = Items.AIR;
            carriedStack = ItemStack.EMPTY;
            finish(work, fromBody(handAt, root, sin, cos));
        }
        if (work != null && touched && shotName.isEmpty() && waitingShot.isEmpty()) {
            // Its gesture has played out: on to the next piece, or a step back after the last.
            work = null;
            if (this.works.isEmpty()) {
                afterWork = true;
                doneDue = true;
                stepBackDue = options.walk().stepBack() > 0.0F;
                restDue = options.walk().stays() && options.walk().rests() && options.walk().beside() != 0.0F;
                sinceDone = 0.0F;
            }
        }
        if (doneDue && work == null && this.works.isEmpty() && !stepBackDue && !restDue && roundT >= 1.0F && shotName.isEmpty()
                && waitingShot.isEmpty()) {
            // All done and where it stays: a gesture of its own over it (on.done), facing what it did.
            doneDue = false;
            String done = BodyAnimator.choose(options.on().get(PlayerOptions.DONE), lastDone,
                    java.util.concurrent.ThreadLocalRandom.current());
            if (!done.isEmpty() && options.gesture(done).filter(gesture -> !gesture.hold()).isPresent()) {
                lastDone = done;
                shotName = done;
                shotStart = clock;
                shotPace = 1.0F;
                doneShot = true;
            }
        }
        if (doneShot && shotName.isEmpty()) {
            doneShot = false;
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
        look(dt, reaching, seen != null ? seen : target, root, sin, cos, options, breath);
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
            BlockPos pos = station.isHeld() ? station.placeBlock() : station.pos();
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
        // What is left of the place it was drawn at before this station goes as the walk goes on; round a round station it
        // stands where it has gone.
        offset = (spot == null ? Vec3.ZERO : along(real, eased)).add(carried.scale(1.0F - eased)).add(roundOffset.scale(eased));
        if (walk >= 1.0F) {
            carried = Vec3.ZERO;
        }
        walkedUp = 0.0F;
        if (stepGait != null) {
            // walk.lively: the steps of its gait instead of the game's stride, the feet where they stand.
            stride = 0.0F;
            walkedUp = travelled;
            if (travelled > 1.0e-5F && roundT >= 1.0F) {
                roundHeading = walkRate >= 0.0F ? legYaw : legYaw + 180.0F;
            }
        }
    }

    private static boolean rounds(PlayerOptions options) {
        return options.walk().follow() || options.walk().round() > 0.0F;
    }

    /** How much of the model is drawn (alpha), for the renderer. */
    public float fade() {
        return fade;
    }

    /** Degrees round the station's middle of the point {@code (x, z)} from it: 0 east, 90 south. */
    private static float angle(double x, double z) {
        return (float) Math.toDegrees(Math.atan2(z, x));
    }

    /**
     * Round a round station ({@code walk.round}, {@code walk.follow}): the model's place is a point of the circle it was put on
     * as it came. Following the work, it walks along that circle to stand beside each thing a gesture plays at, past it away from
     * the camera so the thing is never behind it, plays the gesture there, and goes back to its own place a while after the last;
     * the own model keeps its place beside the view as the camera turns. Two models keep apart and go round each other the other
     * way. Only after the walk up: the way there and back is the walk's.
     */
    private void follow(float dt, boolean stay, PlayerOptions options) {
        PlayerWalk walkOptions = options.walk();
        roundTurn = 0.0F;
        roundMoved = 0.0F;
        standingUp = false;
        if (!stay) {
            // Gone from the station: it does not sit on, nor wait to.
            sitting = false;
            gettingUp = false;
            seatDue = false;
        }
        if (!rounds(options) || spot == null || station.scene() == null) {
            roundOffset = Vec3.ZERO;
            workHeld = false;
            return;
        }
        Vec3 centre = station.toWorldSteady(8.0F, 0.0F, 8.0F);
        double radius = Math.hypot(spot.x - centre.x, spot.z - centre.z);
        if (radius < 0.2) {
            roundOffset = Vec3.ZERO;
            return;
        }
        float base = angle(spot.x - centre.x, spot.z - centre.z);
        if (Float.isNaN(roundAt)) {
            roundAt = base;
            roundGoal = base;
            homeAngle = base;
            roundRadius = (float) radius;
            radiusFrom = roundRadius;
            radiusTo = roundRadius;
        }
        if (stay && walk >= 1.0F) {
            sinceWork = newWork ? 0.0F : Math.min(sinceWork + dt, 1.0e6F);
            sinceDone = Math.min(sinceDone + dt, 1.0e6F);
            if (sitting && !gettingUp && (newWork || work != null || !works.isEmpty())) {
                // Work while it sits: up first, with a little effort, and off once it stands.
                gettingUp = true;
                getUpStart = clock;
                seatAtGetUp = seatAmount;
                String up = walkOptions.sit().map(PlayerSit::getUp).orElse("");
                PlayerGesture rising = up.isEmpty() ? null : options.gesture(up).filter(gesture -> !gesture.hold()).orElse(null);
                getUpFor = rising == null ? PlayerSit.DEFAULT_GET_UP : rising.seconds();
                if (rising != null) {
                    shotName = up;
                    shotStart = clock;
                    shotPace = 1.0F;
                }
            }
            standingUp = gettingUp && clock - getUpStart < getUpFor;
            if (gettingUp && !standingUp) {
                gettingUp = false;
                sitting = false;
                if (shotName.equals(walkOptions.sit().map(PlayerSit::getUp).orElse(""))) {
                    shotName = "";
                }
            }
            Vec3 view = viewPoint();
            float viewAngle = angle(view.x - centre.x, view.z - centre.z);
            // A model that stays moves only for work given by code, and stays where it did it.
            boolean stays = walkOptions.stays();
            boolean moving = walkOptions.follow() && newWork && (!stays || work != null) && !standingUp;
            if (player.isLocalPlayer() && walkOptions.beside() != 0.0F && !stays) {
                float wanted = viewAngle + walkOptions.beside();
                if (Math.abs(Mth.wrapDegrees(wanted - homeAngle)) > HOME_SLACK) {
                    homeAngle = wanted;
                }
            }
            float goal = roundGoal;
            double goalRadius = radiusTo;
            boolean rests = false;
            boolean strolls = false;
            int kind = WAY_HOME;
            if (moving) {
                kind = WAY_WORK;
                backing = false;
                stepBackDue = false;
                restDue = false;
                seatDue = false;
                Vec3 thing = station.toWorld(workTarget.x(), workTarget.y(), workTarget.z());
                float workAngle = angle(thing.x - centre.x, thing.z - centre.z);
                // To the side of the thing it comes from, the short way: a model in the camera's way fades.
                float from = Mth.wrapDegrees(roundAt - workAngle);
                float side = from < 0.0F ? -1.0F : 1.0F;
                // Work given by code says how near it stands to the thing; else on its own circle.
                goalRadius = work != null && work.distance() > 0.0F ? work.distance() / 16.0 : radius;
                float past = walkOptions.aside();
                if (walkOptions.away()) {
                    // Past it on the side away from the camera: out of the camera's line to it, then on round towards where the
                    // camera sees the station's edge, as far as the hand still gets to it.
                    float fromView = Mth.wrapDegrees(workAngle - viewAngle);
                    if (Math.abs(fromView) > AWAY_EVEN) {
                        side = Math.signum(fromView);
                    }
                    double eye = Math.hypot(view.x - centre.x, view.z - centre.z);
                    float edge = eye > goalRadius ? (float) Math.toDegrees(Math.acos(goalRadius / eye)) : 90.0F;
                    while (past < AWAY_MOST) {
                        if (!covers(view, thing, onRound(centre, workAngle + side * past, goalRadius), MODEL_GIRTH)) {
                            float next = workAngle + side * (past + AWAY_STEP);
                            Vec3 there = onRound(centre, next, goalRadius);
                            if (Math.abs(Mth.wrapDegrees(next - viewAngle)) > edge
                                    || Math.hypot(there.x - thing.x, there.z - thing.z) > AWAY_REACH) {
                                break;
                            }
                        }
                        past += AWAY_STEP;
                    }
                }
                goal = clearOfOthers(workAngle + side * past);
            } else if (stays && stepBackDue) {
                // Done: a step or two back, still facing what it did, to see it.
                kind = WAY_BACK;
                stepBackDue = false;
                backing = true;
                goalRadius = Math.max(radiusTo, Math.min(radius, radiusTo + walkOptions.stepBack() / 16.0));
            } else if (stays && restDue && roundT >= 1.0F && sinceDone >= walkOptions.linger()) {
                // Done, and seen: off to the side, to whichever of its two places beside the view is nearer, out of the way.
                restDue = false;
                backing = false;
                rests = true;
                kind = WAY_DONE;
                // walk.sit.beside: it may sit elsewhere round than it stands: further round, a model sitting out wide stays in the
                // picture beside the station instead of at its edge.
                float besideRest = walkOptions.sit().map(PlayerSit::beside).filter(degrees -> degrees > 0.0F).orElse(walkOptions.beside());
                float one = viewAngle + besideRest;
                float other = viewAngle - besideRest;
                goal = Math.abs(Mth.wrapDegrees(one - roundAt)) <= Math.abs(Mth.wrapDegrees(other - roundAt)) ? one : other;
                // walk.sit: a little further out, where legs stretched out keep out of the station, to sit down on arriving.
                goalRadius = radius + walkOptions.sit().map(PlayerSit::out).orElse(0.0F) / 16.0;
                seatDue = walkOptions.sit().isPresent();
            } else if (stays && strollBeat >= 0 && roundT >= 1.0F && work == null && works.isEmpty() && !restDue && !stepBackDue) {
                float stroll = shotName.isEmpty() ? 0.0F : options.gesture(shotName).map(PlayerGesture::stroll).orElse(0.0F);
                if (stroll > 0.0F) {
                    // A stroll round the station, the gesture where it ends: on its own side of the view, now and then to the
                    // other, never right before the camera; the same place on every client (the beat and the player).
                    // Mixed first: java.util.Random gives nearly the same first numbers for neighbouring seeds.
                    long seed = player.getUUID().getLeastSignificantBits() * 31L + strollBeat;
                    seed = (seed ^ (seed >>> 33)) * 0xff51afd7ed558ccdL;
                    seed = (seed ^ (seed >>> 33)) * 0xc4ceb9fe1a85ec53L;
                    java.util.Random random = new java.util.Random(seed ^ (seed >>> 33));
                    float side = Mth.wrapDegrees(roundAt - viewAngle) < 0.0F ? -1.0F : 1.0F;
                    if (random.nextFloat() < STROLL_OVER) {
                        side = -side;
                    }
                    // Never nearer the camera than its own place beside the view: nearer, it fills the view.
                    float near = Math.max(Math.abs(walkOptions.beside()), STROLL_NEAREST);
                    float off = near + random.nextFloat() * stroll;
                    goal = viewAngle + side * Mth.clamp(off, near, Math.max(near, STROLL_FURTHEST));
                    goalRadius = radius;
                    // A lively stroll goes a little wider round than where it stands.
                    float wider = walkOptions.lively().map(PlayerLively::wander).orElse(0.0F);
                    goalRadius += (0.3F + 0.7F * random.nextFloat()) * wider / 16.0F;
                    strolls = true;
                    kind = WAY_STROLL;
                    // A stroll has no hurry: round behind the station, never across before the camera.
                    avoidAngle = viewAngle;
                    waitingShot = shotName;
                    shotName = "";
                }
                strollBeat = -1;
            } else if (!stays && (!walkOptions.follow() || sinceWork > walkOptions.linger())) {
                backing = false;
                goal = homeAngle;
                goalRadius = radius;
            }
            if (!stays || moving || rests || strolls) {
                goal = clearOfOthers(goal);
            }
            boolean started = newWork && !standingUp;
            newWork = newWork && standingUp;
            boolean regoal = Math.abs(Mth.wrapDegrees(goal - roundGoal)) > REGOAL || Math.abs(goalRadius - radiusTo) > RADIUS_STEP;
            boolean moves = Math.abs(Mth.wrapDegrees(goal - roundAt)) > REGOAL || Math.abs(goalRadius - roundRadius) > RADIUS_STEP;
            if (regoal || started && moves && (!stays || moving)) {
                setOff(goal, goalRadius, walkOptions, kind);
                if (started && roundLength > SIDE_STEP * Mth.DEG_TO_RAD * radius && !shotName.isEmpty()) {
                    // It hangs the thing when it gets there, not on the way.
                    waitingShot = shotName;
                    shotName = "";
                }
            }
            avoidAngle = Float.NaN;
            if (started) {
                workHeld = true;
                afterWork = work == null && works.isEmpty() && afterWork;
            }
            if (seatDue && roundT >= 1.0F && work == null && works.isEmpty() && shotName.isEmpty() && waitingShot.isEmpty() && !doneDue
                    && !restDue && !stepBackDue) {
                // At its rest place, its joy over: it sits down there, in a pose of its own this time.
                seatDue = false;
                sitting = true;
                sat++;
                String pose = BodyAnimator.choose(walkOptions.sit().map(PlayerSit::poses).orElse(""), lastSit, seeded(sat));
                sitPose = pose;
                lastSit = pose;
            }
        } else {
            newWork = false;
        }
        float travelled = 0.0F;
        if (roundT < 1.0F) {
            double fromX = Mth.cos(roundAt * Mth.DEG_TO_RAD) * roundRadius;
            double fromZ = Mth.sin(roundAt * Mth.DEG_TO_RAD) * roundRadius;
            if (onWay) {
                // A lively way: its own bend, a pace that gets going and slows down, maybe a look half way.
                boolean wasPausing = way.pausing();
                way.advance(dt);
                roundT = way.done() ? 1.0F : Math.min(way.share(), 0.999F);
                roundAt = way.angle();
                roundRadius = way.radius();
                if (way.pausing() && !wasPausing) {
                    glanceAt = topOfStation();
                    glanceLeft = 1.6F;
                }
            } else {
                roundT = Math.min(1.0F, roundT + dt / roundSeconds);
                float eased = BodyMath.walkEase(roundT);
                roundAt = roundFrom + roundSpan * eased;
                roundRadius = Mth.lerp(eased, radiusFrom, radiusTo);
            }
            double toX = Mth.cos(roundAt * Mth.DEG_TO_RAD) * roundRadius;
            double toZ = Mth.sin(roundAt * Mth.DEG_TO_RAD) * roundRadius;
            travelled = (float) Math.hypot(toX - fromX, toZ - fromZ);
            if (travelled > 1.0e-4F) {
                // The way it goes now: round, in, out or a bit of each.
                roundHeading = yawTo(new Vec3(fromX, 0.0, fromZ), new Vec3(toX, 0.0, toZ));
            }
            // A long way it walks facing the way it goes: it turns first, and to the thing again as it gets there. A short one
            // it side-steps, facing the thing; a step back it takes backwards.
            float turns = backing || onWay && way.gait().side() ? 0.0F : BodyMath.smoothstep(SIDE_STEPPED, WALK_FACING, roundLength);
            roundTurn = turns * BodyMath.smoothstep(0.0F, 0.12F, roundT) * (1.0F - BodyMath.smoothstep(0.82F, 1.0F, roundT));
            if (roundT >= 1.0F) {
                settled = 0.0F;
                if (onWay) {
                    // Arriving, the head goes on a little: a small nod as it stops.
                    headBobRate += 1.6F;
                }
            }
        }
        roundMoved = travelled;
        if (!waitingShot.isEmpty() && (roundT >= ARRIVED || !stay) && !standingUp) {
            shotName = stay ? waitingShot : "";
            shotStart = clock;
            shotPace = work != null ? workPace : 1.0F;
            waitingShot = "";
        }
        if (workHeld && waitingShot.isEmpty() && shotName.isEmpty() && roundT >= 1.0F && work == null && works.isEmpty() && !restDue
                && !stepBackDue && !doneDue && !doneShot) {
            workHeld = false;
            afterWork = false;
        }
        float rad = roundAt * Mth.DEG_TO_RAD;
        roundOffset = new Vec3(centre.x + Mth.cos(rad) * roundRadius - spot.x, 0.0, centre.z + Mth.sin(rad) * roundRadius - spot.z);
    }

    /**
     * Sets off round the station to {@code goal} degrees and {@code goalRadius} blocks from its middle, the {@link #way} there;
     * {@code kind} ({@code WAY_WORK}..) says which gait a lively walk takes.
     */
    private void setOff(float goal, double goalRadius, PlayerWalk walkOptions, int kind) {
        roundGoal = goal;
        float span = way(goal);
        roundFrom = roundAt;
        roundSpan = span;
        radiusFrom = roundRadius;
        radiusTo = (float) goalRadius;
        float round = Math.abs(span) * Mth.DEG_TO_RAD * (radiusFrom + radiusTo) * 0.5F;
        roundLength = (float) Math.hypot(round, radiusTo - radiusFrom);
        roundT = roundLength < 0.02F ? 1.0F : 0.0F;
        roundSeconds = BodyMath.walkSeconds(roundLength, walkOptions.speed()) / (work != null ? workPace : 1.0F);
        onWay = false;
        if (walkOptions.lively().isPresent() && roundT < 1.0F) {
            planWay(walkOptions, walkOptions.lively().get(), span, kind);
        }
    }

    /**
     * The lively way to the goal just set: the gait for its kind and length, its own bend off the circle (never far into the
     * station, more outwards on a stroll, none on a step back), its pace, a wait while the eyes find the work, maybe a look half
     * way on a stroll. Chosen from the player and the goal, so the clients mostly agree.
     */
    private void planWay(PlayerWalk walkOptions, PlayerLively lively, float span, int kind) {
        long seed = player.getUUID().getLeastSignificantBits() * 31L + Float.floatToIntBits(roundGoal) * 17L + Float.floatToIntBits(radiusTo);
        seed = (seed ^ (seed >>> 33)) * 0xff51afd7ed558ccdL;
        seed = (seed ^ (seed >>> 33)) * 0xc4ceb9fe1a85ec53L;
        java.util.Random random = new java.util.Random(seed ^ (seed >>> 33));
        boolean near = roundLength < NEAR_WAY;
        String list = switch (kind) {
            case WAY_DONE -> near ? lively.near() : lively.done();
            case WAY_STROLL -> lively.stroll();
            case WAY_BACK -> lively.back();
            default -> near ? lively.near() : lively.work();
        };
        PlayerGait gait = lively.gait(BodyAnimator.choose(list, "", random)).orElse(PlayerGait.WALK);
        float most = lively.wander() / 16.0F * Mth.clamp(roundLength / 1.2F, 0.0F, 1.0F);
        float bend = (random.nextFloat() * 2.0F - 1.0F) * most;
        if (kind == WAY_STROLL) {
            bend = Math.abs(bend) * 0.7F + most * 0.3F;
        } else if (bend < 0.0F) {
            // Into the station only a little: the needles, the table.
            bend *= 0.35F;
        }
        if (kind == WAY_BACK || near) {
            bend = 0.0F;
        }
        float top = gait.speed() * LIVELY_TOP * walkOptions.speed() / PlayerWalk.DEFAULT.speed() * (work != null ? workPace : 1.0F);
        // The eyes find the work first, and the body follows: only from a stand, not when it goes on from one way to the next.
        float wait = kind == WAY_WORK && way.speed() < 0.05F ? lively.notice() : 0.0F;
        way.plan(roundAt, span, radiusFrom, radiusTo, bend, gait, Math.max(top, 0.1F), wait);
        if (kind == WAY_STROLL && way.length() > 0.8F && random.nextFloat() < lively.pause()) {
            way.pauseHalfWay(0.9F + random.nextFloat() * 0.7F);
        }
        roundLength = way.length();
        onWay = true;
    }

    /** The top of the station's middle, where a look up goes. */
    private Vec3 topOfStation() {
        Vector3fc looked = station.scene() == null ? new Vector3f(8.0F, 8.0F, 8.0F) : station.scene().definition().camera().target();
        return station.toWorldSteady(looked.x(), looked.y() + 16.0F, looked.z());
    }

    /**
     * The way round (signed degrees) from where the model is to {@code goal}: the short one, unless another model stands on it,
     * or a stroll would pass before the camera ({@link #avoidAngle}).
     */
    private float way(float goal) {
        float span = Mth.wrapDegrees(goal - roundAt);
        float other = span - (span < 0.0F ? -360.0F : 360.0F);
        boolean before = !Float.isNaN(avoidAngle) && passes(roundAt, span, avoidAngle);
        avoidAngle = Float.NaN;
        return (blocked(roundAt, span) || before) && !blocked(roundAt, other) ? other : span;
    }

    /** Whether the way from {@code from} over {@code span} degrees goes past {@code at} on its way. */
    private static boolean passes(float from, float span, float at) {
        float into = Mth.wrapDegrees(at - from) * Math.signum(span);
        if (into < 0.0F) {
            into += 360.0F;
        }
        return into > 0.0F && into < Math.abs(span);
    }

    /**
     * The legs round a round station: a step for each bit of way, each as long as the legs swing, so the foot it stands on stays
     * where it is; quick small steps, swinging less as it slows down, the last one finished as it stops. The body dips as the
     * legs part (straight legs apart are less high) and settles as it stops.
     */
    private void step(float dt, float travelled) {
        float speed = dt > 1.0e-5F ? travelled / dt : 0.0F;
        float wanted = travelled > 0.0F ? Mth.clamp(0.2F + 0.16F * speed, 0.2F, STEP_SWING) : 0.0F;
        if (stepGait != null && travelled > 0.0F) {
            // The gait's swing at its top pace, shorter steps while it gets going and slows down, each step a little its own.
            float top = onWay ? way.top() : LIVELY_TOP;
            wanted = stepGait.swing() * Mth.DEG_TO_RAD * stepVary * (0.35F + 0.65F * Mth.clamp(speed / top, 0.0F, 1.0F));
        }
        stepSwing += (wanted - stepSwing) * (1.0F - (float) Math.exp(-dt * (wanted > stepSwing ? 10.0F : 4.0F)));
        if (travelled > 0.0F) {
            float length = 2.0F * LEG_LENGTH * Mth.sin(Math.max(stepSwing, STEP_LEAST));
            float before = stepPhase;
            stepPhase += travelled * (float) Math.PI / length;
            if (Mth.floor(before / Math.PI) != Mth.floor(stepPhase / Math.PI)) {
                nextStep();
            }
        } else if (stepSwing > 0.01F) {
            // Stopped with the legs apart: the step goes on to its end, the feet together.
            float half = (float) Math.PI;
            float next = (float) Math.ceil(stepPhase / half) * half;
            stepPhase = Math.min(next, stepPhase + dt * half / 0.22F);
        } else {
            stepSwing = 0.0F;
        }
        stepPhase %= (float) (Math.PI * 4.0);
        float legs = legSwing();
        stepDip = STEP_DIP * BodyMath.HIP_HEIGHT * (1.0F - Mth.cos(legs));
        if (stepGait != null) {
            // Knees give as the legs part, the body rises as they pass each other, a hop now and then, on its toes.
            float walking = walking();
            float into = (stepPhase % (float) Math.PI) / (float) Math.PI;
            float passing = Mth.cos(stepPhase);
            stepDip = stepGait.dip() * BodyMath.HIP_HEIGHT * (1.0F - Mth.cos(legs)) - stepGait.bounce() * walking * passing * passing
                    - (hopStep ? STEP_HOP * Mth.sin((float) Math.PI * into) * walking : 0.0F) - stepGait.toes() * walking;
        }
        settled = Math.min(settled + dt, 1.0e6F);
        if (settled < SETTLE_SECONDS) {
            stepDip += SETTLE_DEPTH * Mth.sin((float) Math.PI * settled / SETTLE_SECONDS);
        }
    }

    /**
     * walk.lively stances: while it waits with nothing to do it goes, every several seconds, into another stance of the list,
     * flowing from the one it stood in. Each client its own, as the weight shifts.
     */
    private void stance(float dt, boolean stay, PlayerLively lively, PlayerOptions options, boolean mirror) {
        boolean free = stay && work == null && works.isEmpty() && shotName.isEmpty() && roundT >= 1.0F;
        if (free) {
            stanceIn -= dt;
        }
        if (stanceIn <= 0.0F) {
            java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
            stanceIn = STANCE_LEAST + random.nextFloat() * (STANCE_MOST - STANCE_LEAST);
            String next = BodyAnimator.choose(lively.stances(), "", random);
            if (!next.isEmpty() && !next.equals(stanceNow)) {
                stanceBefore = stanceNow;
                stanceNow = next;
                stanceShare.snap(0.0F);
            }
        }
        if (stanceNow.isEmpty()) {
            return;
        }
        float share = Mth.clamp(stanceShare.update(1.0F, dt, STANCE_PACE), 0.0F, 1.0F);
        if (!stanceBefore.isEmpty()) {
            options.pose(stanceBefore).ifPresent(before -> asked.set(before, mirror));
        }
        options.pose(stanceNow).ifPresent(now -> asked.lerp(blend.set(now, mirror), share));
    }

    /** A new step of a lively walk: its own length, and now and then a hop. */
    private void nextStep() {
        stepCount++;
        java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
        stepVary = 0.88F + random.nextFloat() * 0.24F;
        hopStep = stepGait != null && stepGait.hops() > 0.0F && stepCount > 1 && random.nextFloat() < stepGait.hops();
    }

    /** How much the model walks now in a lively walk, 0 (it stands) to 1 (its gait's full steps). */
    private float walking() {
        return stepGait == null ? 0.0F : Mth.clamp(stepSwing / Math.max(stepGait.swing() * Mth.DEG_TO_RAD, 0.01F), 0.0F, 1.0F);
    }

    /**
     * The arms that do nothing swing against the legs, and the head bobs with the steps: each on a spring, so they lag the legs a
     * little and go on a moment after the model stops.
     */
    private void followThrough(float dt) {
        float h = Math.min(dt, 0.05F);
        float across = Mth.wrapDegrees(roundHeading - yaw) * Mth.DEG_TO_RAD;
        float armGoal = legSwing() * Mth.cos(across) * stepGait.arms();
        float headGoal = stepGait.head() * Mth.DEG_TO_RAD * walking() * Mth.sin(2.0F * stepPhase);
        float arm = (float) (2.0 * Math.PI * ARM_SWAY);
        armSwayRate += (-arm * arm * (armSway - armGoal) - 2.0F * ARM_SWAY_DAMPING * arm * armSwayRate) * h;
        armSway += armSwayRate * h;
        float head = (float) (2.0 * Math.PI * HEAD_BOB);
        headBobRate += (-head * head * (headBob - headGoal) - 2.0F * HEAD_BOB_DAMPING * head * headBobRate) * h;
        headBob += headBobRate * h;
    }

    /**
     * walk.lively over the stance asked for: the gait's pose and lean while it walks; standing, its weight now on one foot,
     * now on the other (the body tilts over it, the other leg eases), and now and then a glance about.
     */
    private void livelyStance(float dt, boolean stay, PlayerLively lively, PlayerOptions options, boolean mirror) {
        float walking = walking();
        // Into the gait's stance as it gets going, out of it as it stops, never at once.
        float share = Mth.clamp(gaitShare.update(walking > 0.15F ? 1.0F : 0.0F, dt, GAIT_STANCE), 0.0F, 1.0F);
        if (stepGait != null && share > 0.001F) {
            stepGait.pose().flatMap(options::pose).ifPresent(gaitPose -> asked.lerp(blend.set(gaitPose, mirror), share));
            asked.body.x += stepGait.lean() * share * (backing ? -0.4F : 1.0F);
        }
        glanceLeft = Math.max(0.0F, glanceLeft - dt);
        boolean standing = stay && walk >= 1.0F && roundT >= 1.0F && walking < 0.05F && work == null && works.isEmpty()
                && shotName.isEmpty() && waitingShot.isEmpty() && heldName.isEmpty();
        if (lively.shift() <= 0.0F) {
            return;
        }
        if (standing) {
            shiftIn -= dt;
            if (shiftIn <= 0.0F) {
                java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
                shiftGoal = shiftGoal > 0.0F ? -1.0F : 1.0F;
                shiftIn = lively.shift() * (0.7F + 0.6F * random.nextFloat());
                if (random.nextFloat() < lively.glance() && station.scene() != null) {
                    float what = random.nextFloat();
                    if (what < 0.4F) {
                        glanceAt = topOfStation();
                    } else if (what < 0.7F) {
                        // At whoever looks on: the camera.
                        glanceAt = viewPoint();
                    } else {
                        glanceAt = station.toWorldSteady(8.0F + (random.nextFloat() - 0.5F) * 24.0F, 10.0F + random.nextFloat() * 14.0F,
                                8.0F + (random.nextFloat() - 0.5F) * 24.0F);
                    }
                    glanceLeft = 1.3F + random.nextFloat() * 0.9F;
                }
            }
        }
        float weightOn = shifting.update(standing ? shiftGoal : 0.0F, dt, SHIFT_PACE);
        asked.body.z += SHIFT_TILT * weightOn;
        asked.head.z -= SHIFT_TILT * 0.8F * weightOn;
        // Sitting (walk.sit), the same shift is a slow sway of the body: the legs stay where they lie.
        float onFeet = 1.0F - seatAmount;
        if (weightOn > 0.0F) {
            asked.leftLeg.x += SHIFT_LEG * weightOn * onFeet;
        } else {
            asked.rightLeg.x -= SHIFT_LEG * weightOn * onFeet;
        }
        asked.offset.y -= 0.25F * Math.abs(weightOn) * onFeet;
    }

    /** How far (radians) the right leg swings forward in the steps round a round station now; the left one swings the other way. */
    private float legSwing() {
        return stepSwing * Mth.sin(stepPhase);
    }

    /**
     * How far (0 to 1) into its hop the model is: a hop of {@link #HOP_SECONDS} about the touch of the gesture that plays (the
     * moment the hand gets there), none without one.
     */
    private float hopCurve(PlayerOptions options) {
        PlayerGesture shot = shotName.isEmpty() ? null : options.gesture(shotName).orElse(null);
        if (shot == null || shot.hold() || shot.pocket()) {
            return 0.0F;
        }
        float seconds = shot.seconds() / shotPace;
        float u = (clock - shotStart - shot.touch() * seconds) / HOP_SECONDS + 0.5F;
        return u <= 0.0F || u >= 1.0F ? 0.0F : Mth.sin((float) Math.PI * u);
    }

    /**
     * reach.strain: seconds from the touch of the work's gesture now (negative before it), or NaN while no such gesture plays.
     */
    private float sinceTouch(PlayerOptions options) {
        if (work == null || shotName.isEmpty() || !strained && !shotName.equals(work.gesture())) {
            return Float.NaN;
        }
        PlayerGesture shot = options.gesture(shotName).orElse(null);
        if (shot == null || shot.hold() || shot.pocket()) {
            return Float.NaN;
        }
        float seconds = shot.seconds() / shotPace;
        return clock - shotStart - shot.touch() * seconds;
    }

    /**
     * reach.strain: how far (0 to 1) into its hop the straining model is: a first stretch that falls short between the lift and
     * the touch, a sink, and a second one that gets there at the touch and holds a moment.
     */
    private static float strainHop(PlayerStrain strain, float t) {
        float lift = strain.lift();
        float first = strain.first() * BodyMath.smoothstep(-0.95F * lift, -0.6F * lift, t)
                * (1.0F - BodyMath.smoothstep(-0.5F * lift, -0.25F * lift, t));
        float second = BodyMath.smoothstep(-0.28F, -0.02F, t) * (1.0F - BodyMath.smoothstep(0.14F, 0.46F, t));
        return Math.max(first, second);
    }

    /** A random choice the same on every client: from the player and {@code beat}, mixed first, as neighbouring seeds start alike. */
    private java.util.Random seeded(long beat) {
        long seed = player.getUUID().getLeastSignificantBits() * 31L + beat;
        seed = (seed ^ (seed >>> 33)) * 0xff51afd7ed558ccdL;
        seed = (seed ^ (seed >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return new java.util.Random(seed ^ (seed >>> 33));
    }

    /** A goal round the station moved off the places of the other models there, the same way on every client. */
    private float clearOfOthers(float goal) {
        List<BodyAnimation> others = BodyAnimator.get().at(station);
        for (int pass = 0; pass < 3; pass++) {
            boolean moved = false;
            for (BodyAnimation other : others) {
                if (other == this || Float.isNaN(other.roundAt)) {
                    continue;
                }
                for (float at : new float[] {other.roundAt, other.roundGoal}) {
                    float d = Mth.wrapDegrees(goal - at);
                    if (!Float.isNaN(at) && Math.abs(d) < ROUND_APART) {
                        float sign = d != 0.0F ? Math.signum(d) : player.getUUID().compareTo(other.player.getUUID()) < 0 ? -1.0F : 1.0F;
                        goal = at + sign * ROUND_APART;
                        moved = true;
                    }
                }
            }
            if (!moved) {
                break;
            }
        }
        return goal;
    }

    /** Whether another model stands on the arc from {@code from} over {@code span} degrees. */
    private boolean blocked(float from, float span) {
        for (BodyAnimation other : BodyAnimator.get().at(station)) {
            if (other == this || Float.isNaN(other.roundAt)) {
                continue;
            }
            float into = Mth.wrapDegrees(other.roundAt - from) * Math.signum(span);
            if (into < 0.0F) {
                into += 360.0F;
            }
            if (into > ROUND_APART * 0.5F && into < Math.abs(span) - ROUND_APART * 0.25F) {
                return true;
            }
        }
        return false;
    }

    /** Where this model is watched working from: the camera of a player at work here, else where the scene's camera stands. */
    private Vec3 viewPoint() {
        if (player.isLocalPlayer()) {
            Vec3 eye = BodyAnimator.get().localEye(station);
            if (eye != null) {
                return eye;
            }
        }
        Vector3fc camera = station.scene().definition().camera().position();
        return station.toWorldSteady(camera.x(), camera.y(), camera.z());
    }

    /**
     * Fades the model ({@code fade} of the scene's player block) while it stands between the camera of the player working at this
     * station on this client and what their cursor is on, and brings it back when it no longer does.
     */
    private void fade(float dt, boolean stay, PlayerOptions options) {
        float wanted = 1.0F;
        if (options.fade() < 1.0F && stay && weight > 0.3F) {
            Vec3 eye = BodyAnimator.get().localEye(station);
            Vec3 at = eye == null ? null : BodyAnimator.get().localLooked(station);
            Vec3 feet = player.position().add(offset);
            // In the way of the cursor, or of the station's middle while it has no work to do there: the picture keeps what the
            // player works on, and the model doing the work is seen doing it.
            Vector3fc middle = station.scene().definition().camera().target();
            if (eye != null && at != null && (covers(eye, at, feet, MODEL_GIRTH) || work == null && works.isEmpty()
                    && covers(eye, station.toWorldSteady(middle.x(), middle.y(), middle.z()), feet, MIDDLE_GIRTH))) {
                wanted = options.fade();
            }
        }
        fade += (wanted - fade) * (1.0F - (float) Math.exp(-dt * FADE_PACE));
    }

    /** Where the model stands at {@code degrees} round the station's {@code centre}, {@code radius} blocks from it, its feet on its spot. */
    private Vec3 onRound(Vec3 centre, float degrees, double radius) {
        float rad = degrees * Mth.DEG_TO_RAD;
        return new Vec3(centre.x + Mth.cos(rad) * radius, spot.y, centre.z + Mth.sin(rad) * radius);
    }

    /** Whether a model standing at {@code feet}, {@code girth} blocks round, is in the way from {@code eye} to {@code at}. */
    private static boolean covers(Vec3 eye, Vec3 at, Vec3 feet, double girth) {
        for (int i = 1; i < 20; i++) {
            Vec3 p = eye.lerp(at, i / 20.0);
            if (p.distanceToSqr(at) < 0.25 * 0.25) {
                break;
            }
            double dx = p.x - feet.x;
            double dz = p.z - feet.z;
            if (dx * dx + dz * dz < girth * girth && p.y > feet.y - 0.1 && p.y < feet.y + 2.0) {
                return true;
            }
        }
        return false;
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
        float wanted = stay && spot != null && station.type().seats().isEmpty() && !rounds(options()) ? BodyAnimator.get().aside(this)
                : 0.0F;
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
        if (workHeld && rounds(options())) {
            // Gone round to a thing: it faces that thing, not the station's middle.
            focus = station.toWorldSteady(workTarget.x(), workTarget.y(), workTarget.z());
        }
        Vec3 standing = spot != null ? spot.add(roundOffset) : real;
        faceYaw = horizontal(focus.subtract(standing)) < 0.15 ? realYaw : yawTo(standing, focus);
        if (workHeld && rounds(options()) && options().walk().lively().isPresent()) {
            // A lively body turns its working shoulder to the thing, not its chest: the arm then reaches straight out from it,
            // clear of the head and the chest.
            double far = horizontal(focus.subtract(standing)) * 16.0;
            if (far > 1.0) {
                float turn = (float) Math.toDegrees(Math.asin(Math.min(1.0, SHOULDER_OUT / far))) * SHOULDER_TURN;
                faceYaw += workingArm(options()) == RIGHT ? -turn : turn;
            }
        }
        PlayerSit sit = seatAmount > 0.001F ? options().walk().sit().orElse(null) : null;
        if (sit != null && sit.face() > 0.0F) {
            // Sitting it turns some way to whoever looks on, the station beside it.
            float toView = Mth.wrapDegrees(yawTo(standing, viewPoint()) - faceYaw);
            faceYaw += Mth.clamp(toView, -sit.face(), sit.face()) * seatAmount;
        }
        float goal = Mth.rotLerp(BodyMath.smoothstep(0.0F, 1.0F, walk), realYaw, faceYaw);
        if (roundTurn > 0.0F) {
            // Round the station: it turns the way it walks, and to the station again as it arrives.
            goal = Mth.rotLerp(roundTurn, goal, roundHeading);
        }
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
        if (seatAmount > 0.001F && !sitPose.isEmpty()) {
            // walk.sit: the seat is the stance; a get-up's keys start from it.
            options.pose(sitPose).ifPresent(sitting -> asked.lerp(blend.set(sitting, mirror), seatAmount));
        }
        PlayerGesture shot = shotName.isEmpty() ? null : options.gesture(shotName).orElse(null);
        float shotWeight = 0.0F;
        pocket = 0.0F;
        boolean ofWork = work != null && !shotName.isEmpty() && (shotName.equals(work.gesture()) || strained);
        if (ofWork && shot == null && !touched) {
            // The scene has no such gesture: the work is done as the model gets there.
            touchDue = true;
            shotName = "";
        }
        if (shot != null) {
            float t = (clock - shotStart) / (shot.seconds() / shotPace);
            if (ofWork && !touched && t >= shot.touch()) {
                touchDue = true;
            }
            if (t >= 1.0F) {
                // Done, or on to the gesture it leads to: the same on every client.
                String next = shot.then().filter(name -> !ofWork && options.gesture(name).filter(g -> !g.hold()).isPresent()).orElse("");
                if (flow > 0.0F && !next.isEmpty() && shot.keys().isEmpty() && shot.pose().isPresent()) {
                    // walk.lively: its pose passes into the next one's as that comes.
                    leavingName = shot.pose().get();
                    leavingStart = clock;
                    leavingFor = easeSeconds(options.gesture(next).get(), 1.0F);
                }
                shotName = next;
                shotStart = clock;
                shotPace = 1.0F;
                shot = next.isEmpty() ? null : options.gesture(next).orElse(null);
                t = 0.0F;
            }
            if (shot == null) {
                shotWeight = 0.0F;
            } else if (shot.pocket()) {
                pocket = stay ? BodyMath.strokeEnvelope(t) : 0.0F;
                pocketTime = t;
            } else if (!shot.keys().isEmpty()) {
                // Played as keys: the keys carry the pose and the hand from the stance and back to it.
                shotWeight = 0.0F;
                keyed(shot.keys(), t, moved, options, mirror);
            } else {
                // Softly in and out over the gesture's ease, holding between; else the library's stroke.
                float ease = shot.ease() > 0.0F ? Math.min(0.5F, shot.ease() * shotPace / shot.seconds()) : 0.0F;
                // walk.lively: never quicker than its flow, and one that leads to another stays till that one takes over.
                boolean passes = false;
                if (flow > 0.0F) {
                    ease = easeSeconds(shot, shotPace) * shotPace / shot.seconds();
                    passes = !ofWork && shot.then().flatMap(options::gesture).filter(g -> !g.hold()).isPresent();
                }
                shotWeight = ease > 0.0F ? BodyMath.smoothstep(0.0F, ease, t) * (passes ? 1.0F : 1.0F - BodyMath.smoothstep(1.0F - ease, 1.0F, t))
                        : BodyMath.strokeEnvelope(t);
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
        if (!leavingName.isEmpty()) {
            // The pose of the gesture just passed goes as the next one's comes.
            float left = 1.0F - BodyMath.smoothstep(0.0F, Math.max(leavingFor, 0.01F), clock - leavingStart);
            if (left <= 0.0F || flow <= 0.0F) {
                leavingName = "";
            } else {
                options.pose(leavingName).ifPresent(leaving -> asked.lerp(blend.set(leaving, mirror), left));
            }
        }
        // One pose at a time: what lasts before what passes.
        PlayerGesture posing = lasting != null && heldWeight > 0.0F && lasting.pose().isPresent() ? lasting : shot;
        if (posing != null && posing.pose().isPresent()) {
            float amount = posing == lasting ? heldWeight : Mth.clamp(shotWeight, 0.0F, 1.0F);
            options.pose(posing.pose().get()).ifPresent(gesturePose -> asked.lerp(blend.set(gesturePose, mirror), amount));
        }
        if (shot != null && shotWeight > 0.0F && shot.beats() > 0 && shot.beatPose().isPresent()) {
            // The beat pose comes and goes over the gesture's own: claps, nods, hops.
            float t = (clock - shotStart) / (shot.seconds() / shotPace);
            float beat = Mth.clamp(shotWeight, 0.0F, 1.0F) * (0.5F - 0.5F * Mth.cos(t * shot.beats() * (float) (2.0 * Math.PI)));
            if (flow > 0.0F) {
                // Laid over the pose after its spring: a clap stays a clap.
                beatName = shot.beatPose().get();
                beatAmount = beat;
            } else {
                options.pose(shot.beatPose().get()).ifPresent(beatPose -> asked.lerp(blend.set(beatPose, mirror), beat));
            }
        }
        return moved;
    }

    /** walk.lively: the seconds a gesture takes to come and to go, at the least its flow, at the most half of it. */
    private float easeSeconds(PlayerGesture gesture, float pace) {
        float seconds = gesture.seconds() / pace;
        return Math.min(seconds * 0.5F, Math.max(gesture.ease() / pace, flow * 1.2F));
    }

    /**
     * A gesture played as keys at {@code t} (0 to 1) of it: the pose between the key before and the one after, eased as the
     * later one says, over the stance asked for; the hand's move added to {@code moved}. Before the first key and after the last
     * the stance itself is the key.
     */
    private void keyed(List<PlayerKey> keys, float t, Vector3f moved, PlayerOptions options, boolean mirror) {
        PlayerKey before = null;
        PlayerKey after = null;
        for (PlayerKey key : keys) {
            if (key.at() <= t) {
                before = key;
            } else {
                after = key;
                break;
            }
        }
        float from = before == null ? 0.0F : before.at();
        float to = after == null ? 1.0F : after.at();
        float share = to - from <= 1.0e-5F ? 1.0F : (t - from) / (to - from);
        float eased = after == null ? BodyMath.smoothstep(0.0F, 1.0F, share) : after.eased(share);
        Vector3fc fromMove = before == null ? ZERO : before.move();
        Vector3fc toMove = after == null ? ZERO : after.move();
        moved.add(Mth.lerp(eased, fromMove.x(), toMove.x()), Mth.lerp(eased, fromMove.y(), toMove.y()),
                Mth.lerp(eased, fromMove.z(), toMove.z()));
        keyPose(before, options, mirror, keyFrom);
        keyPose(after, options, mirror, keyTo);
        keyFrom.lerp(keyTo, eased);
        asked.copy(keyFrom);
    }

    private void keyPose(PlayerKey key, PlayerOptions options, boolean mirror, Values dest) {
        Optional<PlayerPose> keyed = key == null ? Optional.empty() : key.pose().flatMap(options::pose);
        if (keyed.isPresent()) {
            dest.set(keyed.get(), mirror);
        } else {
            dest.copy(asked);
        }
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
        // walk.lively: a glance about (up the station, at whoever looks on) while it has nothing in hand.
        boolean glancing = !reaching && intoBook <= 0.0F && glanceLeft > 0.0F;
        if (glancing) {
            toBody(glanceAt, root, sin, cos, at);
        }
        look.update(at, dt, 1.9F, 1.0F);
        float[] angles = BodyMath.lookAt(eyes, look.value(), MAX_HEAD_YAW, Mth.lerp(intoBook, MAX_HEAD_PITCH, MAX_READ_PITCH));
        float interest = intent.update(reaching || intoBook > 0.0F ? 1.0F : glancing ? 0.9F : IDLE_LOOK, dt, INTENT_PACE);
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

    /** A point of the model's body space in the world: the way back of {@link #toBody}. */
    private static Vec3 fromBody(Vector3fc body, Vec3 root, float sin, float cos) {
        double x = body.x() * BodyMath.PIXEL;
        double z = body.z() * BodyMath.PIXEL;
        return new Vec3(root.x + x * cos - z * sin, root.y + body.y() * BodyMath.PIXEL, root.z + x * sin + z * cos);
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
        boolean lively = stepGait != null;
        if (lively && stepSwing > 0.001F) {
            // walk.lively: its own steps from the first one on, before and after it is in its stance.
            livelyLegs(model);
        }
        if (a <= 0.001F) {
            if (lively) {
                livelyArms(model, 0.0F);
            }
            copyLayers(model);
            return;
        }
        leg(model.rightLeg, pose.rightLeg, -1, a);
        leg(model.leftLeg, pose.leftLeg, 1, a);
        if (stride > 0.01F) {
            // Walking in the stance (round a round station): the legs stride over the pose's.
            float step = Mth.cos(swing * 0.6662F) * 1.4F * stride * a;
            model.rightLeg.xRot += step;
            model.leftLeg.xRot -= step;
        }
        float legs = stepSwing > 0.001F && !lively ? legSwing() * a : 0.0F;
        // Small steps round a round station: forward as far as it goes the way it faces (backward for a step back), the legs
        // parted and closed as far as it goes sideways.
        float across = Mth.wrapDegrees(roundHeading - yaw) * Mth.DEG_TO_RAD;
        float ahead = Mth.cos(across);
        if (legs != 0.0F) {
            model.rightLeg.xRot += legs * ahead;
            model.leftLeg.xRot -= legs * ahead;
            float spread = Math.abs(legs * Mth.sin(across)) * SIDE_SPREAD;
            model.rightLeg.zRot += spread;
            model.leftLeg.zRot -= spread;
        }
        // Off the ground with the rest of the body (the model's y goes down).
        model.rightLeg.y -= rise * a;
        model.leftLeg.y -= rise * a;
        if (seatAmount > 0.001F || gettingUp) {
            // walk.sit: a leg has no knee, so on the way down and up it goes forward as far as keeps its foot out of the ground.
            float hips = BodyMath.HIP_HEIGHT + (pose.offset.y + rise) * a;
            footOnGround(model.rightLeg, hips);
            footOnGround(model.leftLeg, hips);
        }
        if (onBothToes > 0.001F && reachOptions().strain().isPresent()) {
            // reach.strain: the heels up, standing on the toes.
            model.rightLeg.xRot += TOES_TILT * onBothToes * a;
            model.leftLeg.xRot += TOES_TILT * onBothToes * a;
        }
        if (settling > 0.001F) {
            // Down off the toes: the feet land a little apart.
            model.rightLeg.zRot += 0.08F * settling * a;
            model.leftLeg.zRot -= 0.08F * settling * a;
        }
        if (tiptoe > 0.001F) {
            // On tiptoe on one leg: the other one lifted back, the free arm out for balance (below), a little wobble.
            float wobble = Mth.sin(clock * 5.3F) * TIPTOE_WOBBLE;
            ModelPart up = tiptoeArm == RIGHT ? model.leftLeg : model.rightLeg;
            up.xRot += (TIPTOE_LEG + wobble) * tiptoe * a;
            up.zRot += (tiptoeArm == RIGHT ? -0.12F : 0.12F) * tiptoe * a;
        }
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
        if (tiptoe > 0.001F) {
            int other = 1 - tiptoeArm;
            ModelPart free = other == RIGHT ? model.rightArm : model.leftArm;
            float out = (TIPTOE_ARM + Mth.sin(clock * 4.1F) * TIPTOE_WOBBLE) * tiptoe * a * (1.0F - armWeight[other]);
            free.zRot += other == RIGHT ? out : -out;
        }
        if (legs != 0.0F) {
            // The arms that do nothing swing against the legs.
            model.rightArm.xRot -= legs * ahead * ARM_SWING * (1.0F - armWeight[RIGHT]);
            model.leftArm.xRot += legs * ahead * ARM_SWING * (1.0F - armWeight[LEFT]);
        }
        if (lively) {
            livelyArms(model, a);
        }
        keepArmsClear(model);
        copyLayers(model);
    }

    /**
     * Turns each arm out of the torso and the head where the pose, the reach and the swings on top of them put it through:
     * round the front, out to its side or up beside the head, only as far as it must. The turn that does it is eased in time
     * ({@link #CLEAR_PACE}): where the way out changes from one frame to the next (out to the side, then forward) the arm
     * goes over smoothly instead of twitching between the two.
     */
    private void keepArmsClear(PlayerModel<?> model) {
        Quaternionf torso = BodyMath.modelRotation(model.body.xRot, model.body.yRot, model.body.zRot, new Quaternionf());
        Quaternionf head = BodyMath.modelRotation(model.head.xRot, model.head.yRot, model.head.zRot, new Quaternionf());
        Vector3f torsoAt = new Vector3f(model.body.x, model.body.y, model.body.z);
        Vector3f headAt = new Vector3f(model.head.x, model.head.y, model.head.z);
        // Drawn more than once a frame (shadows, a second pass): the same turn each time, eased once per frame.
        float since = Float.isNaN(clearedAt) ? Float.POSITIVE_INFINITY : clock - clearedAt;
        clearedAt = clock;
        float follow = since <= 0.0F ? 0.0F : 1.0F - (float) Math.exp(-since * CLEAR_PACE);
        clearArm(model.rightArm, RIGHT, torso, torsoAt, head, headAt, follow);
        clearArm(model.leftArm, LEFT, torso, torsoAt, head, headAt, follow);
    }

    private void clearArm(ModelPart part, int arm, Quaternionf torso, Vector3f torsoAt, Quaternionf head, Vector3f headAt,
            float follow) {
        Quaternionf posed = BodyMath.modelRotation(part.xRot, part.yRot, part.zRot, new Quaternionf());
        Quaternionf turn = new Quaternionf(posed);
        Quaternionf wanted = new Quaternionf();
        if (BodyMath.clearArm(turn, new Vector3f(part.x, part.y, part.z), side(arm), BodyMath.ARM_LENGTH * part.yScale, torso, torsoAt,
                head, headAt)) {
            // The turn about the shoulder that took the arm out, on its own.
            turn.mul(new Quaternionf(posed).conjugate(), wanted);
        }
        if (follow > 0.0F) {
            clearing[arm].slerp(wanted, follow).normalize();
        }
        if (Math.abs(clearing[arm].w) > 0.99999F) {
            return;
        }
        turn.set(clearing[arm]).mul(posed);
        Vector3f angles = BodyMath.modelAngles(turn, new Vector3f());
        part.xRot = angles.x;
        part.yRot = angles.y;
        part.zRot = angles.z;
        applied[arm].set(turn);
    }

    /** The legs of a lively walk: forward and back as far as it goes the way it faces, parted and closed as far as it goes sideways. */
    private void livelyLegs(PlayerModel<?> model) {
        float legs = legSwing();
        float across = Mth.wrapDegrees(roundHeading - yaw) * Mth.DEG_TO_RAD;
        float ahead = Mth.cos(across);
        model.rightLeg.xRot += legs * ahead;
        model.leftLeg.xRot -= legs * ahead;
        float spread = Math.abs(legs * Mth.sin(across)) * SIDE_SPREAD;
        model.rightLeg.zRot += spread;
        model.leftLeg.zRot -= spread;
    }

    /** The idle arms' swing and the head's bob of a lively walk, as their springs have them, over what the stance did. */
    private void livelyArms(PlayerModel<?> model, float a) {
        model.rightArm.xRot -= armSway * (1.0F - armWeight[RIGHT] * a);
        model.leftArm.xRot += armSway * (1.0F - armWeight[LEFT] * a);
        model.head.xRot += headBob;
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

    /**
     * Turns a leg forward until its foot is no lower than the ground {@code hips} pixels under its top; a leg turned forward
     * already is only turned further, one turned back is left alone.
     */
    private static void footOnGround(ModelPart leg, float hips) {
        float forward = -leg.xRot;
        if (forward < 0.0F || lowest(forward) <= hips) {
            return;
        }
        // Lowest just past 9.5 degrees, higher from there to lying flat (2 pixels): one answer on that side.
        float low = Math.max(forward, 0.166F);
        float high = Mth.HALF_PI;
        if (lowest(high) > hips) {
            leg.xRot = -high;
            return;
        }
        for (int i = 0; i < 12; i++) {
            float mid = (low + high) * 0.5F;
            if (lowest(mid) > hips) {
                low = mid;
            } else {
                high = mid;
            }
        }
        leg.xRot = -high;
    }

    /** How far (pixels) under its top the lowest edge of a leg turned {@code forward} radians forward is. */
    private static float lowest(float forward) {
        return BodyMath.HIP_HEIGHT * Mth.cos(forward) + 2.0F * Mth.sin(forward);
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

        void zero() {
            head.zero();
            body.zero();
            offset.zero();
            rightArm.zero();
            leftArm.zero();
            rightHeld = 0.0F;
            leftHeld = 0.0F;
            rightLeg.zero();
            leftLeg.zero();
        }

        /**
         * {@code dt} seconds on towards {@code goal} as a critically damped spring of {@code omega} (radians a second), its speed
         * in {@code rate}: it sets off gently however far the goal jumped. An arm the goal takes up is taken where the goal has it.
         */
        void flow(Values goal, Values rate, float dt, float omega) {
            float decay = (float) Math.exp(-omega * dt);
            spring(head, rate.head, goal.head, dt, omega, decay);
            spring(body, rate.body, goal.body, dt, omega, decay);
            spring(offset, rate.offset, goal.offset, dt, omega, decay);
            spring(rightLeg, rate.rightLeg, goal.rightLeg, dt, omega, decay);
            spring(leftLeg, rate.leftLeg, goal.leftLeg, dt, omega, decay);
            rightHeld = flowArm(rightArm, rightHeld, rate, true, goal.rightArm, goal.rightHeld, dt, omega, decay);
            leftHeld = flowArm(leftArm, leftHeld, rate, false, goal.leftArm, goal.leftHeld, dt, omega, decay);
        }

        private static float flowArm(Vector3f arm, float held, Values rate, boolean right, Vector3f goal, float goalHeld, float dt,
                float omega, float decay) {
            Vector3f armRate = right ? rate.rightArm : rate.leftArm;
            if (goalHeld > 0.0F) {
                if (held <= 0.001F) {
                    arm.set(goal);
                    armRate.zero();
                } else {
                    spring(arm, armRate, goal, dt, omega, decay);
                }
            }
            float from = held - goalHeld;
            float speed = right ? rate.rightHeld : rate.leftHeld;
            float drift = (speed + omega * from) * dt;
            speed = (speed - omega * drift) * decay;
            if (right) {
                rate.rightHeld = speed;
            } else {
                rate.leftHeld = speed;
            }
            return Mth.clamp(goalHeld + (from + drift) * decay, 0.0F, 1.0F);
        }

        private static void spring(Vector3f value, Vector3f speed, Vector3fc goal, float dt, float omega, float decay) {
            float fromX = value.x - goal.x();
            float fromY = value.y - goal.y();
            float fromZ = value.z - goal.z();
            float driftX = (speed.x + omega * fromX) * dt;
            float driftY = (speed.y + omega * fromY) * dt;
            float driftZ = (speed.z + omega * fromZ) * dt;
            value.set(goal.x() + (fromX + driftX) * decay, goal.y() + (fromY + driftY) * decay, goal.z() + (fromZ + driftZ) * decay);
            speed.set((speed.x - omega * driftX) * decay, (speed.y - omega * driftY) * decay, (speed.z - omega * driftZ) * decay);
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
