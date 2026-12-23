package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.NodeDefinition;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.ClientStations;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;
import com.pockyl.diegesis.impl.client.vr.VrSupport;

import java.util.HashSet;
import java.util.Set;

/**
 * The local player's tracked hands at the stations around them: which node a hand is at, and whether that hand is
 * closed. The source of the poses is set once ({@link #install}); without one nothing here does anything.
 */
public final class Hands {
    /**
     * Working stations by hand is on by default; {@code -Ddiegesis.hands=false} switches it off, and a tracked hand near
     * a station then does nothing.
     */
    private static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("diegesis.hands"));
    /** How far behind the palm a touch starts and how far before it a node is still reached, in station pixels. */
    private static final float BEHIND = 2.0F;
    private static final float AHEAD = 3.0F;
    /** A station further than this from the hand is not looked at, in blocks from the block's centre. */
    private static final double NEAR = 2.5;
    /** How many nodes along the palm's short way are weighed against each other. */
    private static final int MOST_NODES = 8;

    private static HandSource source;
    /** Whose each hand's grip is: the stations', or a use of the hands in the world. */
    private static final HandUses USES = new HandUses();
    /** Where mods have a hand drawn this frame instead of where it is. */
    private static final HandPlaces PLACES = new HandPlaces();
    /** Whether the stations' own frame runs, before anything of this frame shows a hand: a place said now counts now. */
    private static boolean placing;
    /** The button each hand's grip was last shut with. */
    private static final com.pockyl.diegesis.api.client.HandButton[] BUTTONS = {com.pockyl.diegesis.api.client.HandButton.UNKNOWN,
            com.pockyl.diegesis.api.client.HandButton.UNKNOWN};
    /** The node each hand was at in the last tick: it wears the hover look until the hand leaves it. */
    private static final NodeInstance[] AT = new NodeInstance[InteractionHand.values().length];
    /** When each hand last felt each feel (milliseconds): the same feel within its own length is one. */
    private static final long[][] FELT_AT = new long[InteractionHand.values().length][com.pockyl.diegesis.api.client.HandFeel.values().length];
    /** How strongly the palm coming over a node that only answers a press is felt, as a share of a slot's or a worked part's tick. */
    private static final float PLAIN_TICK = 0.6F;

    private Hands() {
    }

    /** Sets where the hand poses come from; the first source stays. */
    public static void install(HandSource value) {
        if (source == null) {
            source = value;
        }
    }

    /** Whether working by hand is switched on at all, tracked or not. */
    public static boolean isEnabled() {
        return ENABLED;
    }

    /** The uses of the hands away from the stations ({@code WorldHands.register}). */
    public static HandUses uses() {
        return USES;
    }

    /** End of every client tick, before the stations look at the hands: whose each hand is, and the grips of the uses go on. */
    public static void tickUses() {
        if (USES.isEmpty()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (!isActive() || player == null || !player.isAlive()) {
            USES.lose();
            return;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            USES.tick(hand, inWorld(workPose(hand)), () -> HandsSession.reaches(hand));
        }
    }

    /** Whether the VR mod is to make nothing of this hand's swings now ({@code HandUse.stillsSwing}). */
    public static boolean stillsSwing(InteractionHand hand) {
        return !USES.isEmpty() && isActive() && USES.stillsSwing(hand);
    }

    /** Whether the VR mod is not to use what this hand holds near the face now ({@code HandUse.stillsUse}). */
    public static boolean stillsUse(InteractionHand hand) {
        return !USES.isEmpty() && isActive() && USES.stillsUse(hand);
    }

    /**
     * Once a frame, before any eye is drawn: where the fingers are, who draws what the hands hold, and where the hands are drawn.
     * The stations' own frame follows, and then {@link #framed}.
     */
    public static void frame(float partialTick) {
        HandScreens.frame();
        HandLooks.frame(partialTick);
        AirThings.frame(partialTick);
        double now = now();
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = trackedPose(hand);
            PLACES.frame(hand, pose == null ? null : ownPlace(pose), now);
        }
        HandsSession.rideFrame(now);
        placing = true;
    }

    /** Once a frame, after the stations' own: from now on a place said for a hand is the next frame's. */
    public static void framed() {
        placing = false;
    }

    private static double now() {
        return net.minecraft.util.Util.getNanos() / 1.0e9;
    }

    /**
     * The player's room, for what follows a hand gently: a walking player carries it along. Without a headset (the stand-in hands
     * of the tests) the player's own place.
     */
    public static HandRide.Room room() {
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        HandRide.Room room = VrSupport.room(partialTick);
        LocalPlayer player = Minecraft.getInstance().player;
        return room != null ? room : new HandRide.Room(player == null ? Vec3.ZERO : player.getPosition(partialTick), new Quaternionf());
    }

    /**
     * End of every client tick: the node a hand has come to shows that it can be taken, as under the cursor, and the
     * hand feels it. Nothing while the camera is at a station: the cursor has the scene then.
     */
    public static void tick() {
        boolean on = isActive() && !FocusController.get().isActive();
        for (InteractionHand hand : InteractionHand.values()) {
            HandWarmth.tick(net.minecraft.client.Minecraft.getInstance().level, hand, isActive() ? source.pose(hand) : null);
            Touch touch = on ? touch(hand) : null;
            // A display has its own finger for that (HandScreens): what is under it on the picture is its station's to feel.
            NodeInstance node = touch == null || HandScreens.isScreen(touch.node()) ? null : touch.node();
            NodeInstance before = AT[hand.ordinal()];
            if (node == before) {
                continue;
            }
            AT[hand.ordinal()] = node;
            if (before != null && before != AT[other(hand).ordinal()]) {
                before.setHovered(false);
            }
            if (node != null) {
                node.setHovered(true);
                NodeDefinition definition = node.definition();
                boolean worked = isWorked(node) || definition.slot().isPresent() || definition.dropZone().isPresent();
                feel(hand, com.pockyl.diegesis.api.client.HandFeel.TICK, worked ? 1.0F : PLAIN_TICK);
            }
        }
    }

    /** The node the hand is at, as of the last tick, or null. */
    public static NodeInstance at(InteractionHand hand) {
        return AT[hand.ordinal()];
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** Whether a source tracks the player's hands now (the player is in VR), with the mode on or not. */
    public static boolean isTracking() {
        return source != null && source.isTracking();
    }

    /** Whether the player is in VR, with their hands tracked or not. */
    public static boolean isVr() {
        return source != null && source.isVr();
    }

    /** Whether stations are worked by hand now: a source is tracking and the mode is on. */
    public static boolean isActive() {
        return ENABLED && source != null && source.isTracking();
    }

    /**
     * Whether a screen of the game is open over the world (the inventory, a chest's, the pause menu): the hands work that
     * screen then, as Vivecraft's pointers, and are no hands at the stations until it is closed (owner in the headset,
     * 2026-12-10: "the board must close and not conflict until I close the vanilla one").
     */
    public static boolean isPaused() {
        return net.minecraft.client.Minecraft.getInstance().gui.screen() != null;
    }

    /**
     * The hand's pose for the stations; null while it is not tracked, while a screen is open ({@link #isPaused}), while the
     * hand is a mod's own use of it in the world ({@link HandUses#isHidden}), and while it holds the item whose own station is
     * open ({@link HandsSession#isHolder}): that one is worked by the other hand alone.
     */
    public static HandPose pose(InteractionHand hand) {
        return USES.isHidden(hand) || HandsSession.isHolder(hand) ? null : workPose(hand);
    }

    /** The hand's pose for any work, also of a hand the stations do not see; null while it is not tracked or a screen is open. */
    public static HandPose workPose(InteractionHand hand) {
        return isPaused() ? null : trackedPose(hand);
    }

    /** The hand's pose whatever is open on the screen; null while it is not tracked. */
    public static HandPose trackedPose(InteractionHand hand) {
        return isActive() ? source.pose(hand) : null;
    }

    /** The hand as it is drawn this frame; null while it is not tracked. */
    public static WorldHand drawn(InteractionHand hand) {
        HandPose pose = trackedPose(hand);
        return pose == null ? null : inWorld(new HandPose(hand, drawnAt(hand, pose.position()), pose.rotation(), pose.velocity()));
    }

    /** Where a hand that really is at {@code real} is drawn this frame: where a mod has it, else its own place. */
    public static Vec3 drawnAt(InteractionHand hand, Vec3 real) {
        return PLACES.drawn(hand, real.add(HandSolid.offset(hand)));
    }

    /** Where the hand is drawn when no mod has it elsewhere: at the real one, on the surface of a block that one is inside of. */
    static Vec3 ownPlace(HandPose pose) {
        return pose.position().add(HandSolid.offset(pose.hand()));
    }

    /** The hand is drawn at a point of the world this frame ({@code WorldHands.placeHand}). */
    public static void place(InteractionHand hand, Vec3 at) {
        HandPose pose = placing ? trackedPose(hand) : null;
        if (pose != null) {
            PLACES.placeNow(hand, at, ownPlace(pose), now());
        } else if (isActive()) {
            PLACES.place(hand, at);
        }
    }

    /** Whether a mod has the hand drawn somewhere else this frame. */
    static boolean isPlaced(InteractionHand hand) {
        return PLACES.isPlaced(hand);
    }

    /** The pose as mods are given it; null for null. */
    public static WorldHand inWorld(HandPose pose) {
        return pose == null ? null
                : new WorldHand(pose.hand(), pose.position(), pose.rotation(), pose.velocity(), USES.isShut(pose.hand()));
    }

    /**
     * The headset; with hands tracked but no headset (the stand-in hands of the tests) the player's own eyes and look. Null
     * without either.
     */
    public static VrSupport.Head head() {
        VrSupport.Head head = VrSupport.head();
        LocalPlayer player = Minecraft.getInstance().player;
        if (head != null || player == null || !isActive()) {
            return head;
        }
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        return new VrSupport.Head(player.getEyePosition(partialTick), player.getViewVector(partialTick),
                player.getUpVector(partialTick), 0.0);
    }

    public static void pulse(InteractionHand hand, float seconds, float strength) {
        if (isActive()) {
            source.pulse(hand, seconds, strength);
        }
    }

    /** The hand feels one of the named feels in full. */
    public static void feel(InteractionHand hand, com.pockyl.diegesis.api.client.HandFeel feel) {
        feel(hand, feel, 1.0F);
    }

    /**
     * The hand feels one of the named feels at {@code share} (0 to 1) of its strength; asked again before its own length is
     * over, it is the same one and nothing more is played.
     */
    public static void feel(InteractionHand hand, com.pockyl.diegesis.api.client.HandFeel feel, float share) {
        if (!isActive() || hand == null || share <= 0.0F) {
            return;
        }
        long now = net.minecraft.util.Util.getMillis();
        long[] felt = FELT_AT[hand.ordinal()];
        if (now - felt[feel.ordinal()] < (long) (feel.seconds() * 1000.0F)) {
            return;
        }
        felt[feel.ordinal()] = now;
        source.feel(hand, feel, Math.min(1.0F, share));
    }

    /** Whether a grip of the open hand would be the library's now, a station's or a use's: the source gives it the button only then. */
    public static boolean wantsGrip(InteractionHand hand) {
        return isActive() && (HandsSession.reaches(hand) || USES.isWanted(hand));
    }

    /**
     * The hand's grip went shut (true) or open; told by the source. False when a hand that shut is nobody's here (it is a use's
     * whole and that use has nothing for it).
     */
    public static boolean setClosed(InteractionHand hand, boolean closed) {
        if (closed) {
            if (!USES.isShut(hand) && source != null) {
                BUTTONS[hand.ordinal()] = source.button(hand);
            }
            return USES.press(hand, inWorld(workPose(hand)), () -> HandsSession.reaches(hand));
        }
        USES.release(hand);
        return true;
    }

    /** The button the hand's grip was last shut with. */
    public static com.pockyl.diegesis.api.client.HandButton button(InteractionHand hand) {
        return BUTTONS[hand.ordinal()];
    }

    /** Whether the hand's trigger is down in this frame. */
    public static boolean isTriggerDown(InteractionHand hand) {
        return isActive() && HandUses.isTriggerDown(source.triggerDown(hand), USES.isShut(hand), BUTTONS[hand.ordinal()]);
    }

    /** Whether the hand is shut for the stations; a grip that is a use's in the world is not theirs. */
    public static boolean isClosed(InteractionHand hand) {
        return USES.isStations(hand);
    }

    /** Whether the hand is shut in anybody's grip: the source keeps the button for it. */
    public static boolean isShut(InteractionHand hand) {
        return USES.isShut(hand);
    }

    /** What the hand is at: the nearest node within reach of the palm among the stations around, or null. */
    public static Touch touch(InteractionHand hand) {
        HandPose pose = pose(hand);
        return pose == null ? null : touch(pose);
    }

    public static Touch touch(HandPose pose) {
        Touch best = null;
        Matrix4f toStation = new Matrix4f();
        // While the player's own held station is open the hand has only that; one in front of another player's face is never its.
        ClientStation own = HandsSession.heldStation();
        for (ClientStation station : ClientStations.get().all()) {
            SceneInstance scene = station.scene();
            if (scene == null || (own == null ? station.isHeld() : station != own) || !station.isShown() || !isNear(station, pose)) {
                continue;
            }
            float ahead = reach(station);
            Vector3f palm = palmAt(station, pose, toStation);
            Vector3f direction = toStation.transformDirection(pose.direction()).normalize();
            Vector3f origin = new Vector3f(direction).mul(-BEHIND).add(palm);
            // Everything within reach along the palm's way, nearest first: the thing meant is the one made to be worked (a
            // ladle in a pot, a knob on a stove), and of two such the smaller, before the big box it stands in.
            Set<NodeInstance> seen = new HashSet<>();
            for (int i = 0; i < MOST_NODES; i++) {
                // A book put away at a station open beside the one worked at is not there for the hand.
                SceneInstance.Hit hit = scene.pick(origin, direction, node -> reachable(node) && !seen.contains(node)
                        && !HandsSession.hidesPanel(station, node));
                if (hit == null || hit.distance() > BEHIND + ahead) {
                    break;
                }
                seen.add(hit.node());
                Touch touch = new Touch(station, hit.node(), hit.point(), palm, Math.max(0.0F, hit.distance() - BEHIND));
                if (best == null || before(touch, best)) {
                    best = touch;
                }
            }
        }
        return best;
    }

    private static boolean before(Touch one, Touch other) {
        if (one.station() == other.station() && one.station().isHeld()) {
            // What sits on a thing that is itself worked (a part on a rod that turns) is taken off it; its empty place is the thing's.
            if (isPartOn(one, other)) {
                return true;
            }
            if (isPartOn(other, one)) {
                return false;
            }
        }
        boolean worked = isWorked(one.node());
        if (worked != isWorked(other.node())) {
            return worked;
        }
        float size = size(one.node());
        float otherSize = size(other.node());
        return size != otherSize ? size < otherSize : one.distance() < other.distance();
    }

    /** Whether {@code part} is a filled slot of the thing {@code whole} is at. */
    private static boolean isPartOn(Touch part, Touch whole) {
        for (NodeInstance node = part.node().parent(); node != null; node = node.parent()) {
            if (node == whole.node()) {
                return part.node().definition().slot().isPresent() && !HandItems.itemAtNode(part.station(), part.node()).isEmpty();
            }
        }
        return false;
    }

    /** Whether the node is made to be taken hold of: carried, a control, or stroked. */
    private static boolean isWorked(NodeInstance node) {
        NodeDefinition definition = node.definition();
        return definition.grabbable().isPresent() || definition.control().isPresent() || definition.strokes() && !definition.touchScreen();
    }

    /** The volume of the node's hit box in station pixels. */
    private static float size(NodeInstance node) {
        Box box = node.collider();
        if (box == null) {
            return Float.MAX_VALUE;
        }
        float local = (box.to().x() - box.from().x()) * (box.to().y() - box.from().y()) * (box.to().z() - box.from().z());
        return Math.abs(local * node.pickMatrix().determinant3x3());
    }

    /** The palm in the station's pixels; {@code toStation} is left holding the world-to-station matrix (block-relative). */
    public static Vector3f palmAt(ClientStation station, HandPose pose, Matrix4f toStation) {
        station.stationToWorld(toStation).invert();
        return toStation.transformPosition(blockRelative(station.pos(), pose.position()));
    }

    /**
     * The hand's turn as the station sees it, whatever way the station is turned: from the hand's own axes to the station's. How
     * far the hand has turned since is this one times the earlier one inverted, in the station's space, also when the station
     * itself has turned meanwhile (a scene on the other hand).
     */
    public static Quaternionf turnAt(ClientStation station, HandPose pose) {
        return HandRide.turnIn(station.stationToWorld(new Matrix4f()), pose.rotation());
    }

    /** Whether the hand is near enough to the station to be looked at there. */
    public static boolean isNear(ClientStation station, HandPose pose) {
        return HandsSession.centre(station).distanceToSqr(pose.position()) <= NEAR * NEAR;
    }

    /** How far before the palm a node is still reached, in station pixels. */
    public static float reach() {
        return AHEAD;
    }

    /** As {@link #reach()} at a station: at a scene drawn big on a hand no further than a hand reaches at a block. */
    static float reach(ClientStation station) {
        return station.isOnHand() ? Math.min(AHEAD, AHEAD * VrSupport.worldScale() / 16.0F / station.pixel()) : AHEAD;
    }

    /** How far a hand points at a node made to be pointed at, in station pixels (two blocks). */
    private static final float POINT_REACH = 32.0F;

    /** The node made to be pointed at ({@code NodeView.setPointedAt}) that the hand's line meets first at the station, or null. */
    public static Touch pointedAt(ClientStation station, HandPose pose) {
        SceneInstance scene = station.scene();
        if (scene == null || station.isHeld() && station != HandsSession.heldStation()) {
            return null;
        }
        Matrix4f toStation = new Matrix4f();
        Vector3f palm = palmAt(station, pose, toStation);
        // A hand right before such a thing works it where it is, as a finger on a page does, whatever way it points.
        for (NodeInstance node : scene.nodes()) {
            Vector3f on = node.isEnabled() && node.isPointedAt() ? pressOn(node, palm) : null;
            if (on != null) {
                Vector3f point = node.pickMatrix().transformPosition(new Vector3f(on.x, node.collider().to().y(), on.z));
                return new Touch(station, node, point, palm, Math.max(0.0F, on.y));
            }
        }
        Vector3f direction = toStation.transformDirection(pose.direction()).normalize();
        SceneInstance.Hit hit = scene.pick(palm, direction, node -> node.isEnabled() && node.isPointedAt());
        return hit == null || hit.distance() > POINT_REACH ? null : new Touch(station, hit.node(), hit.point(), palm, hit.distance());
    }

    /** How far before the face of a thing to be read (station pixels) a hand works it by where it is and not by where it points. */
    public static final float PRESS_REACH = 3.5F;

    /**
     * Where a palm (station space) is on the face of a node to be read, when it is over its box and within
     * {@link #PRESS_REACH} before it or a little way in: x and z in the node's own pixels, y how far before the face it is in
     * station pixels (under 0 when in it). Null when it is not there.
     */
    static Vector3f pressOn(NodeInstance node, Vector3f palm) {
        com.pockyl.diegesis.api.scene.Box box = node.collider();
        if (box == null) {
            return null;
        }
        Matrix4f inverse = new Matrix4f(node.pickMatrix()).invert();
        Vector3f local = inverse.transformPosition(palm, new Vector3f());
        if (local.x < box.from().x() || local.x > box.to().x() || local.z < box.from().z() || local.z > box.to().z()) {
            return null;
        }
        float pixel = node.pickMatrix().transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).length();
        float before = (local.y - box.to().y()) * pixel;
        return before > PRESS_REACH || before < -PRESS_REACH ? null : new Vector3f(local.x, before, local.z);
    }

    /**
     * Whether a palm (station space) is at a node to be read: within {@link #PRESS_REACH} of its box on any side, its edges
     * and back too, where a shutting hand takes hold of it rather than clicking it from afar.
     */
    static boolean isOn(NodeInstance node, Vector3f palm) {
        return node.isEnabled() && distance(node, palm) <= PRESS_REACH;
    }

    /** How far (station pixels) a point of the station's space is from the node's hit box; 0 inside it, endless without one. */
    static float distance(NodeInstance node, Vector3f palm) {
        com.pockyl.diegesis.api.scene.Box box = node.collider();
        if (box == null) {
            return Float.MAX_VALUE;
        }
        Vector3f local = new Matrix4f(node.pickMatrix()).invert().transformPosition(palm, new Vector3f());
        float x = Math.max(Math.max(box.from().x() - local.x, 0.0F), local.x - box.to().x());
        float y = Math.max(Math.max(box.from().y() - local.y, 0.0F), local.y - box.to().y());
        float z = Math.max(Math.max(box.from().z() - local.z, 0.0F), local.z - box.to().z());
        float pixel = node.pickMatrix().transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).length();
        return (float) Math.sqrt(x * x + y * y + z * z) * pixel;
    }

    /** The way things fall, in the station's space: its own down at a block; the world's in a scene the hand turns any way. */
    static Vector3f down(ClientStation station) {
        Vector3f down = new Vector3f(0.0F, -1.0F, 0.0F);
        return station.isOnHand() ? station.stationToWorld(new Matrix4f()).invert().transformDirection(down).normalize() : down;
    }

    /** A hand takes hold of what a click would: things carried about, controls, and nodes that answer a press. */
    private static boolean reachable(NodeInstance node) {
        NodeDefinition definition = node.definition();
        return node.isEnabled() && (definition.grabbable().isPresent() || definition.control().isPresent() || definition.pickable());
    }

    private static Vector3f blockRelative(BlockPos pos, Vec3 world) {
        return new Vector3f((float) (world.x - pos.getX()), (float) (world.y - pos.getY()), (float) (world.z - pos.getZ()));
    }

    /**
     * A node within a hand's reach.
     *
     * @param point    where the hand meets the node, in station pixels
     * @param palm     the palm, in station pixels
     * @param distance how far the palm is from the node, in station pixels; 0 inside it
     */
    public record Touch(ClientStation station, NodeInstance node, Vector3f point, Vector3f palm, float distance) {
    }
}
