package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.NodeDefinition;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.DiegesisClientRuntime;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.platform.ClientPlatform;

import java.util.HashMap;
import java.util.Map;

/**
 * The station a player with tracked hands works at. Nothing of the mouse's way of working happens: the camera stays in
 * the head, no screen opens, the HUD stays, the player walks about. The station opens when a hand comes to its block
 * (or by a use; only by a grip there or a use with {@link HandsConfig#openNear} off), and shuts when the player has walked away
 * from it.
 */
public final class HandsSession {
    /** A hand this near a station's block opens it, in blocks from the palm to the block's box. */
    private static final double OPEN_WITHIN = 0.5;
    /** With a station open, a hand opens another only when this much nearer to that one's block, in blocks. */
    private static final double SWITCH_NEARER = 0.15;
    /** Whether each hand was shut a tick ago, for the grip that goes over to another station. */
    private static final boolean[] SWITCH_WAS_CLOSED = new boolean[InteractionHand.values().length];
    /**
     * The player this far from the station, level, from the eyes to the block's centre, has stepped away from it: what the hands
     * put down elsewhere (a pan off its stove) goes back to its place, so that it is there when they come back.
     */
    private static final double STEPPED_AWAY = 2.0;
    /** Ticks a station just left is not opened by a hand again: a hand drawn back through its block does not bring it back. */
    private static final int LEFT_TICKS = 10;
    /** A finger asks when it comes into the block's shape pointing into it by at least this (the cosine): not a hand brushing by. */
    private static final double ASK_STRAIGHT = 0.5;
    /** Or it moves along itself this straight: a lectern's slope is steps, and a finger pressed onto it meets their tops flat. */
    private static final double ASK_ALONG = 0.7;
    /** A station its own code left is not opened by nearness again before every hand was this far from its block, in blocks. */
    private static final double FORGET_BEYOND = 1.0;
    /** The player this far from the station has left it, in blocks from the eyes to the block's centre. */
    private static final double LEFT_BEYOND = HandReach.LEFT_BEYOND;
    /** Ticks a block the server refused is not opened by a hand again. */
    private static final int REFUSED_TICKS = 60;

    /**
     * The station worked at: the one a hand last did something at. Its book hangs for the hands, the board comes with it, the
     * player's model stands at it.
     */
    private static ClientStation station;
    private static boolean confirmed;
    /** How far the player goes from the station worked at before it is left, blocks. */
    private static double leftBeyond = LEFT_BEYOND;
    /**
     * The other stations open beside it, by block: tracked hands work at every station within reach at once (a pot and the pan
     * next to it), on a server that has {@link Packets#FEATURE_MANY}. A grip at one of their things makes it the one worked at.
     */
    private static final Map<BlockPos, ClientStation> BESIDE = new java.util.LinkedHashMap<>();
    /** Of those, the ones the server has not let the player in at yet. */
    private static final java.util.Set<BlockPos> BESIDE_WAITING = new java.util.HashSet<>();
    /** Stations this near the eyes (blocks, level, to the block's sides) open beside the one worked at: within the hands' reach. */
    private static final double GROUP_WITHIN = 1.5;
    /** A station open beside is left once the eyes are this far from its block's middle. */
    private static final double BESIDE_LEFT_BEYOND = 2.6;
    /** How often (ticks) the stations round the player are looked for. */
    private static final int JOIN_EVERY = 5;
    private static int joinIn;
    /**
     * The stations with a menu within reach that wait for it, by block: a player has one menu open at a time, so of those only
     * the one the hands work at holds it. A grip at one of them, or a hand that brings a thing to its block and holds it there
     * for {@link #WAKE_TICKS}, takes the menu over to it; the one that had it waits in its turn.
     */
    private static final Map<BlockPos, com.pockyl.diegesis.api.station.StationType> WAITING_MENUS = new HashMap<>();
    private static final double WAKE_WITHIN = 0.1;
    private static final int WAKE_TICKS = 4;
    private static BlockPos wakingAt;
    private static int wakingFor;
    private static final Map<BlockPos, Integer> REFUSED = new HashMap<>();
    /** The stations their own code left ({@code StationView.leave}) with a hand still about: only a grip or a finger opens them. */
    private static final java.util.Set<BlockPos> LEFT_BY_CODE = new java.util.HashSet<>();
    /** The stations whose code asked to be left, by block, until the next tick: it may ask from the middle of an event. */
    private static final java.util.Set<BlockPos> LEAVING = new java.util.LinkedHashSet<>();
    /** For each hand the station not open yet that a grip of it would open, as of the last tick, or null. */
    private static final BlockPos[] ASKS = new BlockPos[InteractionHand.values().length];
    /** Where each hand was a tick ago, for a finger coming into a block. */
    private static final Vec3[] TIP_BEFORE = new Vec3[InteractionHand.values().length];
    /**
     * Where a thing to be read (a recipe book) hangs for tracked hands, from the station's block: to the left as the player
     * came, a little towards them, under their eyes (blocks); and how many times the size it has before the mouse's camera,
     * where it is read from a hand's breadth away.
     */
    private static final double PANEL_LEFT = 1.0;
    private static final double PANEL_NEARER = 0.55;
    private static final double PANEL_BELOW_EYES = 0.3;
    private static final float PANEL_SIZE = 2.2F;
    /** How far it leans back from upright. */
    private static final double PANEL_LEAN = Math.toRadians(25.0);
    /** What each hand holds. */
    private static final HandHold[] HELD = new HandHold[InteractionHand.values().length];
    /** The things taken out of their places at the stations worked at, with the station of each. */
    private static final Map<NodeInstance, ClientStation> OUT = new HashMap<>();
    /** The things carried by a hand and put down elsewhere, which go back to their places when the player steps away from their station. */
    private static final Map<NodeInstance, ClientStation> PUT_ASIDE = new HashMap<>();
    /** What was hung for tracked hands in this session already. */
    private static final java.util.Set<NodeInstance> HUNG = new java.util.HashSet<>();
    /** The hands whose shutting did something at the station in this tick. */
    private static final boolean[] USED = new boolean[InteractionHand.values().length];
    private static InteractionHand pointing = InteractionHand.MAIN_HAND;
    private static final boolean[] WAS_CLOSED = new boolean[InteractionHand.values().length];
    /** The hand whose grip at another station's block took the player there: the grip acts there once it is open. */
    private static InteractionHand carriedOver;
    /**
     * The station's block middle at the eyes' height and the level way the player came to it, for this session: where a
     * thing to be read hangs is measured from them, so a place kept at one station of a type fits the next one.
     */
    private static Vec3 cameAt;
    private static Vec3 cameAhead;
    /**
     * Another station the player stepped over to opens when their eyes are this much nearer (blocks, level, to the block's
     * middle) to it than to the open one and within reach of it, the head turned towards it, for this many ticks running.
     */
    private static final double STEP_NEARER = 0.3;
    private static final double STEP_WITHIN = 1.6;
    private static final double STEP_FACING = Math.cos(Math.toRadians(50.0));
    private static final int STEP_TICKS = 8;
    private static BlockPos steppingTo;
    private static int steppingFor;
    /**
     * Whether a screen of the game was open over the world a tick ago ({@link Hands#isPaused}), and the station with a menu
     * that was worked at when it opened: its menu gave way to the screen's, and it is asked for again once that is closed.
     */
    private static boolean pausedBefore;
    private static BlockPos resumeMenu;
    /** The hotbar slot whose item the open held station is; another one selected leaves it. */
    private static int heldSlot;
    /** The item it is of. Work at the station may change the stack past the station's own condition for opening. */
    private static net.minecraft.world.item.Item heldItem = net.minecraft.world.item.Items.AIR;
    /** Whether the press of the use button that opened or closed a held station is still down: it does nothing more. */
    private static boolean useSpent;
    /** When the scene on a hand last went with it (seconds), 0 for not yet. */
    private static double rodeAt;

    private HandsSession() {
    }

    public static ClientStation station() {
        return station;
    }

    /** The player's own held station open for the hands (always alone, never beside others), or null. */
    public static ClientStation heldStation() {
        return station != null && station.isHeld() ? station : null;
    }

    /** Whether the hand holds the item whose own station is open: that hand is none at the station, the other one works it. */
    public static boolean isHolder(InteractionHand hand) {
        return station != null && station.isHeld() && station.heldFrame().hand() == hand;
    }

    /** Once a frame, before any eye is drawn: a scene on a hand goes with it. */
    static void rideFrame(double now) {
        if (station == null || !station.isOnHand()) {
            rodeAt = 0.0;
            return;
        }
        station.settleOnHand(rodeAt == 0.0 ? 0.0F : (float) Math.max(0.0, now - rodeAt));
        rodeAt = now;
    }

    /**
     * Before a held station is opened in {@code hand}: everything else open for the hands is left, so that the other hand has one
     * thing before it and the walk about with it opens and closes nothing. What the fist of that hand held out of the inventory
     * goes back there.
     */
    public static void leaveForHeld(InteractionHand hand) {
        end(true);
        if (HandProps.holds(hand)) {
            HandProps.putBack();
        }
    }

    /**
     * A press of the use button, before the game makes anything of it: true when it is the library's. One closes the held station
     * open for the hands; and the press that opened or closed it does nothing more for as long as it is held down (the game
     * repeats a held use every few ticks).
     */
    public static boolean takesUse() {
        return Hands.isActive() && (useSpent || closeHeld());
    }

    /** Leaves the held station open for the hands; false when there is none. */
    public static boolean closeHeld() {
        if (heldStation() == null) {
            return false;
        }
        end(true);
        useSpent = Minecraft.getInstance().options.keyUse.isDown();
        return true;
    }

    /**
     * Whether {@code candidate} is open for the hands, worked at or beside it, and the server (if it has a say) let the player
     * in.
     */
    public static boolean isAt(ClientStation candidate) {
        if (candidate == null) {
            return false;
        }
        if (candidate == station) {
            return confirmed;
        }
        return BESIDE.get(candidate.pos()) == candidate && !BESIDE_WAITING.contains(candidate.pos());
    }

    /** Whether the station at {@code pos} is open for the hands or asked for, worked at or beside. */
    public static boolean isOpen(BlockPos pos) {
        // A held station's key is a cell of air, no block of a station.
        return station != null && !station.isHeld() && station.pos().equals(pos) || BESIDE.containsKey(pos);
    }

    /** The stations open for the hands that the server let the player in at and that show a scene. */
    static java.util.List<ClientStation> openNow() {
        java.util.List<ClientStation> all = opened();
        all.removeIf(open -> !isAt(open) || open.scene() == null || !open.isShown());
        return all;
    }

    /** The station's own code leaves it: at the next tick, as this may come from the middle of what the hands do there. */
    public static void leaveByCode(ClientStation target) {
        if (isOpen(target.pos())) {
            LEAVING.add(target.pos().immutable());
        }
    }

    /** The station open beside the one worked at on {@code pos} becomes the one worked at; false when none is open beside there. */
    public static boolean workAt(BlockPos pos) {
        if (WAITING_MENUS.remove(pos) != null) {
            // Its menu is asked for as for any station opened by hand.
            return false;
        }
        ClientStation beside = BESIDE.get(pos);
        if (beside == null) {
            return false;
        }
        makeWorked(beside);
        return true;
    }

    /** The station open for the hands at {@code pos} that the server let the player in at, or null. */
    public static ClientStation openAt(BlockPos pos) {
        if (station != null && confirmed && !station.isHeld() && station.pos().equals(pos)) {
            return station;
        }
        ClientStation beside = BESIDE.get(pos);
        return beside != null && !BESIDE_WAITING.contains(pos) ? beside : null;
    }

    /**
     * The open station whose block is nearest to {@code point} (world): what a thing in the fist is laid, dipped or poured
     * into there. The one worked at when no other is open.
     */
    public static ClientStation stationAt(Vec3 point) {
        ClientStation best = station != null && confirmed ? station : null;
        if (BESIDE.isEmpty()) {
            return best;
        }
        double nearest = best == null ? Double.MAX_VALUE : distanceToBlock(point, best.pos());
        for (ClientStation other : BESIDE.values()) {
            double distance = distanceToBlock(point, other.pos());
            if (!BESIDE_WAITING.contains(other.pos()) && distance < nearest - 1.0e-3) {
                nearest = distance;
                best = other;
            }
        }
        return best;
    }

    /**
     * Whether a thing to be read of {@code target} (its book) is put away: the station is open beside the one worked at, whose
     * book alone hangs for the hands. It is neither drawn nor reached then.
     */
    public static boolean hidesPanel(ClientStation target, NodeInstance node) {
        return node.isPointedAt() && target != station && BESIDE.get(target.pos()) == target;
    }

    /** For the test driver: the stations open beside the one worked at, and which of them the server has not let in yet. */
    public static String describeBeside() {
        StringBuilder text = new StringBuilder("beside");
        for (ClientStation other : BESIDE.values()) {
            text.append(' ').append(other.type().id()).append('@').append(other.pos().toShortString())
                    .append(BESIDE_WAITING.contains(other.pos()) ? "(waiting)" : "").append(other.isFocused() ? "" : "(unfocused)");
        }
        WAITING_MENUS.forEach((pos, type) -> text.append(" menu-waits ").append(type.id()).append('@').append(pos.toShortString()));
        return text.toString();
    }

    /**
     * Whether a station of {@code type} may be open beside others: one the server runs needs a server that has stations side
     * by side; the client's own and those with a menu (worked through vanilla's menu) do not.
     */
    private static boolean canGroup(com.pockyl.diegesis.api.station.StationType type) {
        return type.authority() != Authority.SERVER || groups();
    }

    /** Whether stations the server runs open beside each other: the server has the part of the protocol for it. */
    public static boolean groups() {
        return ClientPlatform.INSTANCE.serverHasChannel()
                && com.pockyl.diegesis.impl.client.ClientStations.get().serverHasFeature(Packets.FEATURE_MANY);
    }

    /** The message that asks the server for the station at {@code pos}: one that keeps the others open while any is. */
    public static Packets.ClientPacket openMessage(BlockPos pos) {
        return groups() && (station != null || !BESIDE.isEmpty()) ? new Packets.Join(pos) : new Packets.Open(pos);
    }

    /**
     * Starts working at a station by hand; {@code awaitServer} for server stations until the server answers. The one worked at
     * so far stays open beside it where the server allows that ({@link #leaveFor}); one open beside already becomes the one
     * worked at.
     */
    public static void begin(ClientStation target, boolean awaitServer) {
        if (station != null && station.pos().equals(target.pos())) {
            return;
        }
        WAITING_MENUS.remove(target.pos());
        if (BESIDE.containsKey(target.pos())) {
            makeWorked(BESIDE.get(target.pos()));
            return;
        }
        if (station != null) {
            if (canGroup(station.type()) && canGroup(target.type())) {
                stepAside();
            } else {
                end(true);
            }
        }
        station = target;
        confirmed = !awaitServer;
        LocalPlayer opener = Minecraft.getInstance().player;
        leftBeyond = opener == null || station.isHeld() || !HandScreens.hasDisplay(station.type()) ? LEFT_BEYOND
                : HandReach.ofDisplay(distanceFrom(station, opener.getEyePosition()));
        if (station.isHeld()) {
            LocalPlayer player = Minecraft.getInstance().player;
            heldSlot = player == null ? -1 : player.getInventory().getSelectedSlot();
            heldItem = player == null ? net.minecraft.world.item.Items.AIR : player.getItemInHand(station.heldFrame().hand()).getItem();
            pointing = other(station.heldFrame().hand());
            useSpent = Minecraft.getInstance().options.keyUse.isDown();
        }
        if (confirmed) {
            station.setFocusedInternal(true);
        }
    }

    /**
     * Whether the held station still is what its hand holds: the same hotbar slot, an item of its kind. The server looks for the
     * very stack; a client-only one has just this.
     */
    private static boolean isStillHeld(LocalPlayer player) {
        InteractionHand hand = station.heldFrame().hand();
        net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
        return (hand == InteractionHand.OFF_HAND || player.getInventory().getSelectedSlot() == heldSlot)
                && (!stack.isEmpty() && stack.is(heldItem) || station.type().matchesHeld(stack));
    }

    /**
     * Where the pointing hand is over the level plane at {@code height}, in the station's pixels: what a station's code gets
     * when it asks for the cursor. The pointing hand is the one that gripped last, the main hand until then.
     */
    public static java.util.Optional<org.joml.Vector3f> pointOn(ClientStation target, float height) {
        java.util.Optional<org.joml.Vector3f> touched = HandScreens.point(target);
        if (touched.isPresent()) {
            org.joml.Vector3f at = touched.get();
            return java.util.Optional.of(at.set(at.x, height, at.z));
        }
        HandPose pose = Hands.pose(pointing);
        if (pose == null) {
            pose = Hands.pose(other(pointing));
        }
        if (pose == null || !Hands.isNear(target, pose)) {
            return java.util.Optional.empty();
        }
        if (HELD[pointing.ordinal()] instanceof HandCarry carry && Hands.pose(pointing) != null) {
            // A thing held by its handle works with its other end (a ladle's bowl in the soup): its origin, which lies at the
            // foot of the thing in its place.
            org.joml.Vector3fc end = carry.carried().carryPosition();
            return java.util.Optional.of(new org.joml.Vector3f(end.x(), height, end.z()));
        }
        org.joml.Vector3f palm = Hands.palmAt(target, pose, new org.joml.Matrix4f());
        return java.util.Optional.of(palm.set(palm.x, height, palm.z));
    }

    /**
     * Where the pointing hand's line meets the plane at {@code height} in the node's own space: what a station's code gets when
     * it asks where the pointer is on a node (a book's page). A hand that points away from the plane is taken straight down
     * onto it. On a display worked by touch it is the point a finger is at or a hand near it points at, and nothing otherwise.
     */
    public static java.util.Optional<org.joml.Vector3f> pointOnNode(ClientStation target, NodeInstance node, float height) {
        if (HandScreens.isScreen(node)) {
            return HandScreens.pointOnNode(target, node, height);
        }
        HandPose pose = Hands.pose(pointing);
        if (pose == null || !Hands.isNear(target, pose)) {
            return java.util.Optional.empty();
        }
        org.joml.Matrix4f toStation = new org.joml.Matrix4f();
        org.joml.Vector3f palm = Hands.palmAt(target, pose, toStation);
        org.joml.Vector3f on = node.isPointedAt() ? Hands.pressOn(node, palm) : null;
        if (on != null) {
            // Right before it the hand is on it where it is, as a finger on a page.
            return java.util.Optional.of(on.set(on.x, height, on.z));
        }
        org.joml.Vector3f direction = toStation.transformDirection(pose.direction()).normalize();
        org.joml.Matrix4f inverse = new org.joml.Matrix4f(node.pickMatrix()).invert();
        org.joml.Vector3f origin = inverse.transformPosition(palm);
        inverse.transformDirection(direction);
        float t = Math.abs(direction.y) < 1.0e-5F ? -1.0F : (height - origin.y) / direction.y;
        return java.util.Optional.of(t > 0.0F ? direction.mul(t).add(origin) : origin.set(origin.x, height, origin.z));
    }

    /** How wide the player's view is taken to be for {@link #screenOn}: half of it up and down, as a tangent, and its shape. */
    private static final float VIEW_HALF = (float) Math.tan(Math.toRadians(35.0));
    private static final float VIEW_SHAPE = 16.0F / 9.0F;

    /**
     * Where a point of the player's view ({@code x, y} from 0,0 at its top left to 1,1) lies on the level plane at {@code height}, in
     * the station's pixels: with no screen the view is what a monitor would show from the headset. Empty when it does not meet
     * the plane.
     */
    public static java.util.Optional<org.joml.Vector3f> screenOn(ClientStation target, float x, float y, float height) {
        com.pockyl.diegesis.impl.client.vr.VrSupport.Head head = Hands.head();
        if (head == null) {
            return java.util.Optional.empty();
        }
        Vec3 right = head.forward().cross(head.up());
        Vec3 way = head.forward().add(right.scale((2.0F * x - 1.0F) * VIEW_HALF * VIEW_SHAPE)).add(head.up().scale((1.0F - 2.0F * y) * VIEW_HALF));
        org.joml.Matrix4f toStation = target.stationToWorld(new org.joml.Matrix4f()).invert();
        BlockPos pos = target.pos();
        org.joml.Vector3f eye = toStation.transformPosition(new org.joml.Vector3f((float) (head.position().x - pos.getX()),
                (float) (head.position().y - pos.getY()), (float) (head.position().z - pos.getZ())));
        org.joml.Vector3f along = toStation.transformDirection(way.toVector3f());
        float t = Math.abs(along.y) < 1.0e-5F ? -1.0F : (height - eye.y) / along.y;
        return t <= 0.0F ? java.util.Optional.empty() : java.util.Optional.of(along.mul(t).add(eye));
    }

    /** Whether the pointing hand's grip is shut, or a finger is down on a display of the station. */
    public static boolean isPointerHeld(ClientStation target) {
        return Hands.isClosed(pointing) || HandScreens.isDown(target);
    }

    /** Whether the hand is at something it could take or press now: by touch, or by pointing at a node made for that. */
    public static boolean reaches(InteractionHand hand) {
        HandPose pose = Hands.pose(hand);
        return pose != null && (HELD[hand.ordinal()] != null || HandProps.wants(hand) || HandPull.aims(hand) || Hands.touch(pose) != null
                || HandTray.isAtHandle(hand) || wantedBy(hand) || HandScreens.wants(pose) || ASKS[hand.ordinal()] != null
                || station != null && confirmed && (Hands.pointedAt(station, pose) != null || panelAt(pose) != null));
    }

    /** Whether the code of the station worked at, or of one open beside it, wants a grip of the hand now. */
    private static boolean wantedBy(InteractionHand hand) {
        if (station != null && confirmed && station.handWanted(hand)) {
            return true;
        }
        for (ClientStation beside : BESIDE.values()) {
            if (!BESIDE_WAITING.contains(beside.pos()) && beside.handWanted(hand)) {
                return true;
            }
        }
        return false;
    }

    /** The main hand at {@code target}, as a station's own code is given it; empty when it is not tracked just now. */
    public static java.util.Optional<com.pockyl.diegesis.api.client.TrackedHand> mainHand(ClientStation target) {
        return hand(target, workingHand());
    }

    /** Either hand at {@code target}, as a station's own code is given it; empty when it is not tracked just now. */
    public static java.util.Optional<com.pockyl.diegesis.api.client.TrackedHand> hand(ClientStation target, InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        HandPose pose = Hands.pose(hand);
        if (pose == null || player == null) {
            return java.util.Optional.empty();
        }
        org.joml.Matrix4f toStation = new org.joml.Matrix4f();
        org.joml.Vector3f palm = Hands.palmAt(target, pose, toStation);
        // A thing in the fist lies along the way it was put in it: turned by passing it from hand to hand, it points elsewhere.
        org.joml.Vector3f along = HandProps.heldDirection(hand, pose);
        org.joml.Vector3f direction = toStation.transformDirection(along != null ? along : pose.direction()).normalize();
        net.minecraft.world.item.ItemStack held = HandProps.heldStack(hand);
        return java.util.Optional.of(new com.pockyl.diegesis.api.client.TrackedHand(palm, direction,
                held.isEmpty() ? player.getItemInHand(hand) : held, Hands.isClosed(hand)));
    }

    /**
     * The hand that has a thing in its fist is the working one; the main hand with what the player holds otherwise. At a held
     * station the one that does not hold it.
     */
    private static InteractionHand workingHand() {
        if (heldStation() != null) {
            return other(station.heldFrame().hand());
        }
        return !HandProps.heldStack(InteractionHand.MAIN_HAND).isEmpty() || HandProps.heldStack(InteractionHand.OFF_HAND).isEmpty()
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** The working hand at {@code target} feels a buzz, as a station's own code asks ({@code StationView.pulseHand}). */
    public static void pulseWorking(ClientStation target, float seconds, float strength) {
        if (isAt(target)) {
            Hands.pulse(workingHand(), seconds, Math.max(0.0F, Math.min(1.0F, strength)));
        }
    }

    /** The working hand at {@code target}, or the given one, feels a named feel, as a station's own code asks ({@code StationView.feelHand}). */
    public static void feelWorking(ClientStation target, InteractionHand hand, com.pockyl.diegesis.api.client.HandFeel feel, float share) {
        if (isAt(target)) {
            Hands.feel(hand == null ? workingHand() : hand, feel, share);
        }
    }

    /** Whether the server let the player in at the station worked at. */
    public static boolean isConfirmed() {
        return station != null && confirmed;
    }

    /**
     * Before another station is asked for: what cannot stay open beside it is left first, so the server hears the leaving
     * before the coming. On a server without stations side by side that is the one worked at; else only another station with a
     * menu, as a player has one menu open at a time.
     */
    public static void leaveFor(BlockPos pos, com.pockyl.diegesis.api.station.StationType type) {
        if (isOpen(pos)) {
            return;
        }
        boolean together = canGroup(type);
        for (ClientStation open : opened()) {
            together &= canGroup(open.type());
        }
        if (!together) {
            end(true);
            return;
        }
        if (type.authority() == Authority.MENU) {
            for (ClientStation open : opened()) {
                if (open.type().authority() == Authority.MENU) {
                    waitForMenu(open);
                }
            }
        }
    }

    /**
     * A station with a menu gives it up for another one's: its menu closes (a crafting grid gives its items back, as vanilla
     * does), it shows shut and waits within reach until the hands come back to it.
     */
    private static void waitForMenu(ClientStation open) {
        leaveOne(open, true);
        REFUSED.remove(open.pos());
        WAITING_MENUS.put(open.pos().immutable(), open.type());
    }

    /**
     * Before a station without a menu moves items: a station's menu still open (a crafting table worked at before the skillet
     * beside it) gives it up, as for another station's menu. Such a station moves items through the inventory's own menu and
     * its cursor; with another menu open the hand's thing went onto a cursor nobody saw, was never laid, and was dropped at the
     * player's feet when that menu closed (owner in the headset, 2026-12-10: things thrown onto the skillet after the furnace
     * and the crafting table fell through it).
     */
    public static void menusGiveWay() {
        for (ClientStation open : opened()) {
            if (open.type().authority() == Authority.MENU && !WAITING_MENUS.containsKey(open.pos())) {
                waitForMenu(open);
            }
        }
    }

    /** The server let the player in at {@code target}. */
    public static void confirm(ClientStation target) {
        if (station != null && station.pos().equals(target.pos())) {
            station = target;
            if (!confirmed) {
                confirmed = true;
                station.setFocusedInternal(true);
            }
        } else if (BESIDE.containsKey(target.pos())) {
            BESIDE.put(target.pos(), target);
            if (BESIDE_WAITING.remove(target.pos())) {
                target.setFocusedInternal(true);
            }
        }
    }

    /** The server refused, or ended the player's use. */
    public static void closedByServer(BlockPos pos) {
        ClientStation left = station != null && station.pos().equals(pos) ? station : BESIDE.get(pos);
        if (left != null) {
            REFUSED.put(pos.immutable(), REFUSED_TICKS);
            leaveOne(left, false);
        }
    }

    /** A station by itself opened beside the one worked at; {@code awaitServer} for server stations until the server answers. */
    public static void join(ClientStation target, boolean awaitServer) {
        if (isOpen(target.pos())) {
            return;
        }
        BESIDE.put(target.pos().immutable(), target);
        if (awaitServer) {
            BESIDE_WAITING.add(target.pos().immutable());
        } else {
            target.setFocusedInternal(true);
        }
    }

    /** The stations open for the hands, the one worked at first. */
    private static java.util.List<ClientStation> opened() {
        java.util.List<ClientStation> all = new java.util.ArrayList<>();
        if (station != null) {
            all.add(station);
        }
        all.addAll(BESIDE.values());
        return all;
    }

    /**
     * The one worked at goes beside: its book is put away (where a hand left it is kept), and a hand holding the book lets go.
     */
    private static void stepAside() {
        ClientStation before = station;
        if (before == null) {
            return;
        }
        putPanelsAway();
        HandTyping.stationSteps();
        station = null;
        BESIDE.put(before.pos(), before);
        if (!confirmed) {
            BESIDE_WAITING.add(before.pos());
        }
        confirmed = false;
    }

    /** A station open beside becomes the one worked at: a hand did something there. */
    private static void makeWorked(ClientStation target) {
        if (target == station || BESIDE.get(target.pos()) != target) {
            return;
        }
        boolean in = !BESIDE_WAITING.remove(target.pos());
        BESIDE.remove(target.pos());
        stepAside();
        station = target;
        leftBeyond = LEFT_BEYOND;
        confirmed = in;
    }

    private static void putPanelsAway() {
        for (int i = 0; i < HELD.length; i++) {
            if (HELD[i] instanceof HandPanel) {
                HELD[i].cancel();
                HELD[i] = null;
            }
        }
        for (NodeInstance node : HUNG) {
            if (OUT.remove(node) != null) {
                node.goHome();
            }
        }
        HUNG.clear();
        cameAt = null;
    }

    /** Whether the node is one of the station's scene. */
    private static boolean belongs(ClientStation target, NodeInstance node) {
        if (target.scene() == null || node == null) {
            return false;
        }
        for (NodeInstance each : target.scene().nodes()) {
            if (each == node) {
                return true;
            }
        }
        return false;
    }

    /** Every drawn frame: what the hands hold goes with them. */
    public static void frame() {
        for (InteractionHand hand : InteractionHand.values()) {
            HandHold grab = HELD[hand.ordinal()];
            HandPose pose = grab == null ? null : Hands.pose(hand);
            if (pose != null) {
                grab.follow(pose);
            }
        }
    }

    /** Every drawn frame after the stations' own: what the fingers did on their displays is told. */
    public static void afterFrame() {
        if (com.pockyl.diegesis.impl.client.vr.VrSupport.isFirstEye()) {
            HandScreens.deliver();
        }
    }

    /**
     * A hand opened with {@code stack} in its fist: offered to the station worked at, then to those open beside it, each one's
     * own code ({@link ClientStation#handLetGo}); true when one of them took it.
     */
    static boolean offerLetGo(InteractionHand hand, net.minecraft.world.item.ItemStack stack) {
        if (station != null && confirmed && station.handLetGo(hand, stack)) {
            return true;
        }
        for (ClientStation beside : java.util.List.copyOf(BESIDE.values())) {
            if (!BESIDE_WAITING.contains(beside.pos()) && beside.handLetGo(hand, stack)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the hand holds something of a station, or its grip just now did something there. */
    public static boolean isBusy(InteractionHand hand) {
        return HELD[hand.ordinal()] != null || USED[hand.ordinal()];
    }

    /** Whether a hand holds the node {@code node} of {@code at}: a door or drawer by its joint, a carried thing. */
    public static boolean holds(ClientStation at, String node) {
        for (HandHold grab : HELD) {
            if (grab != null && grab.node() != null && grab.node().id().equals(node) && grab.node().scene() == at.scene()) {
                return true;
            }
        }
        return false;
    }

    /** The node a hand holds, or null. */
    public static NodeInstance held(InteractionHand hand) {
        HandHold grab = HELD[hand.ordinal()];
        return grab == null ? null : grab.node();
    }

    /**
     * What hangs in the air to be read at the station (a recipe book) is hung for tracked hands: where a hand last left it at
     * a station of this type, measured as the player came; the first time to the left of the block, at the height of the
     * hands, facing the player. The scene's own place for it is before the mouse's camera, which is in the player's face here.
     * Once per session: after that it stays where a hand puts it.
     */
    private static void hangPanels(LocalPlayer player) {
        if (!confirmed || station.scene() == null || station.isOnHand()) {
            // A book in the hand lies there: nothing of it is hung anywhere.
            return;
        }
        if (cameAt == null) {
            Vec3 block = station.isHeld() ? centre(station) : Vec3.atCenterOf(station.pos());
            Vec3 eye = player.getEyePosition();
            Vec3 ahead = new Vec3(block.x - eye.x, 0.0, block.z - eye.z);
            cameAhead = ahead.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0.0F, player.getYRot()) : ahead.normalize();
            cameAt = new Vec3(block.x, eye.y, block.z);
        }
        for (NodeInstance node : station.scene().nodes()) {
            if (!node.isPointedAt() || node.isByHand() || !HUNG.add(node)) {
                continue;
            }
            Kept kept = Kept.parse(com.pockyl.diegesis.impl.client.book.BookMemory.get(keyOf(node)));
            if (kept != null) {
                Vec3 at = cameAt.add(rightOf(cameAhead).scale(kept.place().x)).add(0.0, kept.place().y, 0.0)
                        .add(cameAhead.scale(kept.place().z));
                org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationY(cameYaw() - stationYaw()).mul(kept.turn());
                node.standAt(toStation(at), turn, kept.size());
                OUT.put(node, station);
                continue;
            }
            Vec3 eye = player.getEyePosition();
            Vec3 right = rightOf(cameAhead);
            Vec3 at = cameAt.subtract(0.0, PANEL_BELOW_EYES, 0.0).subtract(right.scale(PANEL_LEFT)).subtract(cameAhead.scale(PANEL_NEARER));
            // Its pages lie in the node's own X-Z: +Y is their face, +Z their top, +X the reader's left.
            Vec3 level = new Vec3(eye.x - at.x, 0.0, eye.z - at.z).normalize();
            Vec3 left = level.cross(new Vec3(0.0, 1.0, 0.0));
            // Leaning back as on a stand, to be read from above and taken by a hand coming down on it.
            Vec3 face = level.scale(Math.cos(PANEL_LEAN)).add(0.0, Math.sin(PANEL_LEAN), 0.0);
            org.joml.Matrix4f toStation = station.stationToWorld(new org.joml.Matrix4f()).invert();
            org.joml.Vector3f x = toStation.transformDirection(new org.joml.Vector3f((float) left.x, 0.0F, (float) left.z)).normalize();
            org.joml.Vector3f y = toStation.transformDirection(new org.joml.Vector3f((float) face.x, (float) face.y, (float) face.z)).normalize();
            org.joml.Vector3f z = new org.joml.Vector3f(x).cross(y);
            node.standAt(toStation(at), new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z)), PANEL_SIZE);
            OUT.put(node, station);
        }
    }

    /**
     * A hand left a thing to be read at {@code at}: the place is kept for the next station of this type, as the player came,
     * between games too (with the books' own memory).
     */
    static void keep(ClientStation at, NodeInstance node) {
        if (at != station || cameAt == null) {
            return;
        }
        BlockPos pos = station.pos();
        org.joml.Vector3f place = station.stationToWorld(new org.joml.Matrix4f())
                .transformPosition(new org.joml.Vector3f(node.carryPosition()));
        Vec3 from = new Vec3(place.x + pos.getX(), place.y + pos.getY(), place.z + pos.getZ()).subtract(cameAt);
        Vec3 measured = new Vec3(from.dot(rightOf(cameAhead)), from.y, from.dot(cameAhead));
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationY(stationYaw() - cameYaw()).mul(node.standTurn());
        com.pockyl.diegesis.impl.client.book.BookMemory.put(keyOf(node), new Kept(measured, turn, node.standSize()).text());
    }

    /** The thing to be read at the open station that a hand is on (within reach of it, edges and back too), or null. */
    private static NodeInstance panelAt(HandPose pose) {
        if (station == null || !confirmed || station.scene() == null) {
            return null;
        }
        org.joml.Vector3f palm = Hands.palmAt(station, pose, new org.joml.Matrix4f());
        for (NodeInstance node : station.scene().nodes()) {
            if (node.isPointedAt() && node.isByHand() && node.isVisible() && Hands.isOn(node, palm)) {
                return node;
            }
        }
        return null;
    }

    private static String keyOf(NodeInstance node) {
        return "hands." + station.type().id() + "#" + node.id();
    }

    private static Vec3 rightOf(Vec3 ahead) {
        return new Vec3(-ahead.z, 0.0, ahead.x);
    }

    /** A world point in the open station's space. */
    private static org.joml.Vector3f toStation(Vec3 world) {
        BlockPos pos = station.pos();
        return station.stationToWorld(new org.joml.Matrix4f()).invert().transformPosition(
                new org.joml.Vector3f((float) (world.x - pos.getX()), (float) (world.y - pos.getY()), (float) (world.z - pos.getZ())));
    }

    /** How the open station is turned about the vertical in the world, and how the way the player came is. */
    private static float stationYaw() {
        org.joml.Vector3f ahead = station.stationToWorld(new org.joml.Matrix4f())
                .transformDirection(new org.joml.Vector3f(0.0F, 0.0F, 1.0F));
        return (float) Math.atan2(ahead.x, ahead.z);
    }

    private static float cameYaw() {
        return (float) Math.atan2(cameAhead.x, cameAhead.z);
    }

    /** A place and whole turn measured as the player came, and the size drawn. */
    private record Kept(Vec3 place, org.joml.Quaternionfc turn, float size) {
        String text() {
            return String.format(java.util.Locale.ROOT, "%.4f %.4f %.4f %.5f %.5f %.5f %.5f %.3f", place.x, place.y, place.z, turn.x(),
                    turn.y(), turn.z(), turn.w(), size);
        }

        /** The place written by {@link #text}, or null when there is none or it cannot be read. */
        static Kept parse(String text) {
            String[] parts = text == null ? new String[0] : text.trim().split("\\s+");
            if (parts.length != 8) {
                return null;
            }
            try {
                float[] numbers = new float[8];
                for (int i = 0; i < 8; i++) {
                    numbers[i] = Float.parseFloat(parts[i]);
                    if (!Float.isFinite(numbers[i])) {
                        return null;
                    }
                }
                org.joml.Quaternionf turn = new org.joml.Quaternionf(numbers[3], numbers[4], numbers[5], numbers[6]);
                return turn.lengthSquared() < 0.5F || numbers[7] <= 0.0F ? null
                        : new Kept(new Vec3(numbers[0], numbers[1], numbers[2]), turn.normalize(), numbers[7]);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
    }

    /** How big the dot where a hand points is drawn and how wide the line to it, in blocks, and their colours. */
    private static final float DOT = 0.016F;
    private static final float LINE = 0.0025F;
    private static final int DOT_COLOR = 0xF0FFFFFF;
    private static final int LINE_COLOR = 0x70FFFFFF;

    /**
     * Draws where each free hand points on a thing made to be pointed at (a recipe book): a dot on it and a thin line from the
     * hand, so a grip is a click on what is seen. The pose stack is the level's (camera at the origin).
     */
    public static void render(com.mojang.blaze3d.vertex.PoseStack poseStack, com.pockyl.diegesis.api.client.SceneBuffers buffers,
            Vec3 camera) {
        if (station == null || !confirmed) {
            return;
        }
        com.mojang.blaze3d.vertex.VertexConsumer lines = buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads());
        org.joml.Matrix4f pose = poseStack.last().pose();
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose at = Hands.pose(hand);
            if (at == null || HELD[hand.ordinal()] != null || HandProps.holds(hand) || HandTray.isAtStack(hand)) {
                continue;
            }
            Hands.Touch far = Hands.pointedAt(station, at);
            if (far == null) {
                continue;
            }
            Vec3 from = at.position().subtract(camera);
            Vec3 to = station.toWorld(far.point().x, far.point().y, far.point().z).subtract(camera);
            Vec3 along = to.subtract(from);
            if (along.lengthSqr() < 1.0e-6) {
                continue;
            }
            // A hair before the page, so it is not in it; the line and the dot face the eye.
            to = to.subtract(along.normalize().scale(0.004));
            Vec3 side = along.cross(to).normalize();
            Vec3 rise = side.cross(to.normalize());
            ribbon(lines, pose, from.add(along.scale(0.15)), to, side.scale(LINE), LINE_COLOR);
            ribbon(lines, pose, to.subtract(rise.scale(DOT)), to.add(rise.scale(DOT)), side.scale(DOT), DOT_COLOR);
        }
    }

    /** A flat strip from one point to another, {@code half} to each side, seen from both sides. */
    private static void ribbon(com.mojang.blaze3d.vertex.VertexConsumer buffer, org.joml.Matrix4f pose, Vec3 from, Vec3 to, Vec3 half, int color) {
        Vec3[] corners = {from.subtract(half), from.add(half), to.add(half), to.subtract(half)};
        for (int turn = 0; turn < 2; turn++) {
            for (int i = 0; i < 4; i++) {
                Vec3 corner = corners[turn == 0 ? i : 3 - i];
                buffer.addVertex(pose, (float) corner.x, (float) corner.y, (float) corner.z).setColor(color);
            }
        }
    }

    /** A hand shut at a thing takes it; a hand that opened lets go of what it held. */
    private static void grips(LocalPlayer player) {
        // The hand that points at a thing to be read is the one the station's cursor goes by, gripped or not.
        if (station != null && confirmed) {
            HandPose mine = Hands.pose(pointing);
            HandPose theirs = Hands.pose(other(pointing));
            if ((mine == null || Hands.pointedAt(station, mine) == null) && theirs != null && Hands.pointedAt(station, theirs) != null
                    && HELD[pointing.ordinal()] == null) {
                pointing = other(pointing);
            }
        }
        for (InteractionHand hand : InteractionHand.values()) {
            HandHold grab = HELD[hand.ordinal()];
            HandPose pose = Hands.pose(hand);
            if (grab != null) {
                if (pose == null) {
                    grab.cancel();
                    HELD[hand.ordinal()] = null;
                } else if (!Hands.isClosed(hand)) {
                    grab.release();
                    HELD[hand.ordinal()] = null;
                }
                WAS_CLOSED[hand.ordinal()] = Hands.isClosed(hand);
                continue;
            }
            boolean closed = Hands.isClosed(hand);
            boolean shut = closed && !WAS_CLOSED[hand.ordinal()];
            WAS_CLOSED[hand.ordinal()] = closed;
            if (!shut || pose == null || HandProps.holds(hand) || HandProps.passes(hand) || HandTray.isAtStack(hand)) {
                continue;
            }
            if (HandScreens.isDown(hand)) {
                // Its finger is on a display: shutting changes nothing there, and takes nothing.
                USED[hand.ordinal()] = true;
                continue;
            }
            if (HandTray.grabHandle(hand, pose)) {
                // The inventory board taken by its handle, to be hung where the hand leaves it.
                USED[hand.ordinal()] = true;
                Hands.feel(hand, HandFeel.POP);
                continue;
            }
            pointing = hand;
            NodeInstance panel = panelAt(pose);
            if (panel != null) {
                // A hand on a thing to be read takes hold of it, to carry and turn it; a grip let go at once is a click there
                // (HandPanel). A second hand on one already held does nothing: no click by the hand that steadies it.
                USED[hand.ordinal()] = true;
                if (panel != held(other(hand))) {
                    HELD[hand.ordinal()] = new HandPanel(station, panel, pose);
                    Hands.feel(hand, HandFeel.POP);
                }
                continue;
            }
            Hands.Touch touch = Hands.touch(pose);
            HandHold passed = HELD[other(hand).ordinal()];
            if (touch != null && isAt(touch.station()) && passed != null && passed.covers(touch.node())) {
                // Shut at what the other hand holds: it is passed over, as it lies, so that it is turned about by passing it.
                if (passed.retake(pose)) {
                    HELD[hand.ordinal()] = passed;
                    HELD[other(hand).ordinal()] = null;
                    USED[hand.ordinal()] = true;
                    Hands.feel(hand, HandFeel.POP);
                    Hands.feel(other(hand), HandFeel.TICK);
                }
                continue;
            }
            ClientStation own = touch != null && isAt(touch.station()) ? touch.station() : station != null && confirmed ? station : null;
            if (own != null && own.handGrip(hand, touch != null && touch.station() == own ? touch.node().id() : null)) {
                // The station's own code took the grip (an ornament off a tree into the fist).
                USED[hand.ordinal()] = true;
                if (own != station) {
                    makeWorked(own);
                }
                continue;
            }
            HandPage page = own == null ? null : HandPage.take(own, pose);
            if (page != null) {
                USED[hand.ordinal()] = true;
                HELD[hand.ordinal()] = page;
                Hands.feel(hand, HandFeel.POP, 0.5F);
                continue;
            }
            boolean screen = touch != null && isAt(touch.station()) && HandScreens.isScreen(touch.node());
            if (touch == null || !isAt(touch.station()) || screen) {
                // At a display, or pointing at one from a little off: the grip is a press where the hand points.
                ClientStation pressed = HandScreens.grip(pose);
                if (pressed != null && pressed != station) {
                    makeWorked(pressed);
                }
                if (pressed != null || screen) {
                    USED[hand.ordinal()] = true;
                    continue;
                }
            }
            if ((touch == null || !isAt(touch.station()) || !isWorked(touch.node())) && station != null && confirmed) {
                // Nothing to take hold of in reach: a node made to be pointed at hears the grip as a click where the hand points
                // from afar.
                Hands.Touch far = Hands.pointedAt(station, pose);
                if (far != null) {
                    USED[hand.ordinal()] = true;
                    station.onEvent(new SceneEvent.Click(far.node().id(), 0));
                    Hands.feel(hand, HandFeel.CLICK);
                    continue;
                }
            }
            if (touch != null && WAITING_MENUS.containsKey(touch.station().pos())) {
                // At a station waiting for its menu: the menu goes there, and the grip acts once it has come.
                USED[hand.ordinal()] = true;
                if (DiegesisClientRuntime.openByHand(player, touch.station().pos())) {
                    carriedOver = hand;
                    WAS_CLOSED[hand.ordinal()] = false;
                }
                return;
            }
            if (touch == null || !isAt(touch.station())) {
                continue;
            }
            if (touch.station() != station) {
                // A hand at work at a station open beside: it is the one worked at now, its book comes.
                makeWorked(touch.station());
            }
            USED[hand.ordinal()] = true;
            // In the mouse's order: a control first, then a thing to carry, else the node hears a click.
            NodeDefinition definition = touch.node().definition();
            HandFeel felt = HandFeel.POP;
            HandJoint joint = definition.joint().isPresent()
                    ? HandJoint.grip(touch.station(), touch.node(), definition.joint().get(), pose) : null;
            if (joint != null) {
                // A door or a drawer taken hold of: it follows the hand along its hinge or slide, and stays where it is let go.
                HELD[hand.ordinal()] = joint;
            } else if (definition.control().isPresent()) {
                HELD[hand.ordinal()] = HandControl.press(touch.station(), touch.node(), definition.control().get(), pose);
                // A button or a toggle is worked at once and clicks; a knob or a slider is taken hold of.
                felt = HELD[hand.ordinal()] == null ? HandFeel.CLICK : HandFeel.POP;
            } else if (definition.grabbable().isPresent()) {
                HELD[hand.ordinal()] = new HandGrab(touch.station(), touch.node(), definition.grabbable().get(), pose);
            } else if (definition.strokes()) {
                HandCarry carry = new HandCarry(touch.station(), touch.node(), pose);
                HELD[hand.ordinal()] = carry;
                OUT.put(carry.carried(), touch.station());
                PUT_ASIDE.put(carry.carried(), touch.station());
            } else if (hand == InteractionHand.MAIN_HAND && touch.node().placed() == null
                    && HandItems.lay(touch.station(), touch.node(), player)) {
                felt = HandFeel.THUD;
            } else if (!takeIntoFist(touch, player, hand, pose)) {
                // Nothing of items there: the node hears a click, as from an empty cursor.
                touch.station().onEvent(new SceneEvent.Click(touch.node().id(), 0));
                felt = HandFeel.CLICK;
            }
            Hands.feel(hand, felt);
        }
    }

    /**
     * An empty hand shut at a thing of the station that holds items takes them into the fist: out of a slot what lies in it,
     * out of a drop zone (a pot's mouth) what of it is nearest to the palm. It is in the inventory at once and in the fist
     * as a thing of {@link HandProps}, to be laid elsewhere, put on the board or thrown.
     */
    private static boolean takeIntoFist(Hands.Touch touch, LocalPlayer player, InteractionHand hand, HandPose pose) {
        NodeInstance from = touch.node().definition().dropZone().isPresent() ? HandItems.zoneItem(touch.station(), touch.node(), touch.palm())
                : touch.node();
        // A placed thing comes into the fist as it lay: where it is drawn now, before the station lets it go.
        HandPlace.Taken lay = from == null ? null : HandPlace.taken(touch.station(), from);
        int slot = from == null ? -1 : HandItems.takeInto(touch.station(), from, player);
        if (slot < 0) {
            return false;
        }
        HandProps.hold(player, hand, slot, HandItems.lastTaken, pose, from, lay);
        return true;
    }

    private static boolean isWorked(NodeInstance node) {
        NodeDefinition definition = node.definition();
        return definition.grabbable().isPresent() || definition.control().isPresent() || definition.strokes() && !definition.touchScreen();
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    private static void dropAll() {
        for (int i = 0; i < HELD.length; i++) {
            if (HELD[i] != null) {
                HELD[i].cancel();
                HELD[i] = null;
            }
        }
    }

    /**
     * A thing in the air or let go came onto the block at {@code pos}, of a station not open for the hands yet: it is asked for
     * as a grip there would ask (a menu station takes the menu over from the one that has it). True when it is open or on
     * its way, so the thing may wait there for it.
     */
    public static boolean wakeFor(LocalPlayer player, BlockPos pos) {
        if (isOpen(pos)) {
            return true;
        }
        if (heldStation() != null || Hands.isPaused() || REFUSED.containsKey(pos) || level(player.getEyePosition(), pos) > LEFT_BEYOND - STEP_NEARER) {
            return false;
        }
        return DiegesisClientRuntime.openByHand(player, pos);
    }

    /**
     * A screen of the game opened over the world (the inventory from the controller): the hands let go of what they hold of
     * the stations, the things out of the inventory go back into their stacks (that screen may move them), and every station
     * with a menu gives it up, as the screen's own menu replaces it on the server (a crafting grid gives its items back
     * there, as vanilla does). Those wait within reach, shown shut; the one worked at is asked for again when the screen is
     * closed. The other stations stay open, untouched by the hands meanwhile.
     */
    private static void pause() {
        dropAll();
        HandProps.putBack();
        resumeMenu = null;
        for (ClientStation open : opened()) {
            if (open.type().authority() == Authority.MENU) {
                if (open == station) {
                    resumeMenu = open.pos().immutable();
                }
                waitForMenu(open);
            }
        }
        wakingAt = null;
        steppingTo = null;
        carriedOver = null;
    }

    /** The screen is closed: a hand kept shut through it is no grip, and the menu the screen took is asked for again. */
    private static void resume(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            WAS_CLOSED[hand.ordinal()] = Hands.isClosed(hand);
            SWITCH_WAS_CLOSED[hand.ordinal()] = Hands.isClosed(hand);
        }
        BlockPos again = resumeMenu;
        resumeMenu = null;
        if (again != null && WAITING_MENUS.containsKey(again) && level(player.getEyePosition(), again) <= BESIDE_LEFT_BEYOND
                && DiegesisClientRuntime.openByHand(player, again)) {
            return;
        }
        if (station == null && BESIDE.isEmpty()) {
            // Nothing open to wait beside.
            WAITING_MENUS.clear();
        }
    }

    /** Drops everything at once (level change, disconnect). */
    public static void reset() {
        java.util.Arrays.fill(HELD, null);
        OUT.clear();
        PUT_ASIDE.clear();
        HUNG.clear();
        BESIDE.clear();
        BESIDE_WAITING.clear();
        WAITING_MENUS.clear();
        LEFT_BY_CODE.clear();
        LEAVING.clear();
        java.util.Arrays.fill(ASKS, null);
        java.util.Arrays.fill(TIP_BEFORE, null);
        HandScreens.reset();
        HandTyping.reset();
        wakingAt = null;
        resumeMenu = null;
        pausedBefore = false;
        station = null;
        confirmed = false;
        carriedOver = null;
        cameAt = null;
        steppingTo = null;
        useSpent = false;
        REFUSED.clear();
    }

    /**
     * End of every client tick: a hand at a station's block opens it, a player who stepped over to another station has it
     * open, a player who walked away has left.
     */
    public static void tick() {
        java.util.Arrays.fill(USED, false);
        REFUSED.replaceAll((pos, ticks) -> ticks - 1);
        REFUSED.values().removeIf(ticks -> ticks <= 0);
        LocalPlayer player = Minecraft.getInstance().player;
        java.util.Arrays.fill(ASKS, null);
        leaveAsked();
        if (useSpent && !Minecraft.getInstance().options.keyUse.isDown()) {
            useSpent = false;
        }
        if (station != null && station.isOnHand()) {
            // Both hands are looked at as they are in this tick.
            station.settleOnHand(0.0F);
        }
        if (station != null && (player == null || !player.isAlive() || !Hands.isActive())) {
            end(true);
            return;
        }
        boolean paused = player != null && Hands.isActive() && Hands.isPaused();
        if (paused != pausedBefore) {
            pausedBefore = paused;
            if (paused) {
                pause();
            } else {
                resume(player);
            }
        }
        if (station != null) {
            // Each station is left by itself as the player walks away from it; the one worked at hands over to the nearest left.
            for (ClientStation other : java.util.List.copyOf(BESIDE.values())) {
                if (!other.stillThere() || distanceFrom(other, player.getEyePosition()) > BESIDE_LEFT_BEYOND) {
                    leaveOne(other, true);
                }
            }
            if (!station.stillThere() || station.isHeld() && !isStillHeld(player) || distanceFrom(station, player.getEyePosition()) > leftBeyond) {
                leaveOne(station, true);
                if (station == null) {
                    return;
                }
            }
            if (!PUT_ASIDE.isEmpty() && HELD[0] == null && HELD[1] == null) {
                PUT_ASIDE.entrySet().removeIf(entry -> {
                    if (entry.getValue().isOnHand() || level(player.getEyePosition(), entry.getValue().pos()) <= STEPPED_AWAY) {
                        return false;
                    }
                    entry.getKey().goHome();
                    return true;
                });
            }
            if (confirmed && !paused) {
                hangPanels(player);
                grips(player);
                carriedOver = null;
            }
        }
        if (station == null || !confirmed) {
            // A hand shut while no station was worked is no grip at the one that opens; only the grip that took the player
            // over to it acts there, as soon as it is open.
            for (InteractionHand hand : InteractionHand.values()) {
                WAS_CLOSED[hand.ordinal()] = hand != carriedOver && Hands.isClosed(hand);
            }
        }
        if (player == null || !Hands.isActive() || Minecraft.getInstance().gui.screen() != null) {
            return;
        }
        if (heldStation() != null) {
            // The player walks about with it: no block they come by opens, and none is gone over to.
            for (InteractionHand hand : InteractionHand.values()) {
                SWITCH_WAS_CLOSED[hand.ordinal()] = Hands.isClosed(hand);
            }
            return;
        }
        if (station != null && confirmed && canGroup(station.type())) {
            if (--joinIn <= 0) {
                joinIn = JOIN_EVERY;
                joinNear(player);
            }
            if (wakeByCarrying(player)) {
                return;
            }
        } else if (station != null && confirmed && steppedOver(player)) {
            return;
        }
        // A hand at a station's block opens it. With a station open already nothing opens by a hand merely being near: kitchens
        // stand their stations side by side and one on another (a pot on a stove), and a hand at the inventory board, at the
        // book or hanging down is nearer to the neighbour than to the open one. There a hand goes over by shutting at the
        // other block, nearer to it, with nothing of the open station or of the board at hand, and the grip acts there.
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            boolean closed = Hands.isClosed(hand);
            boolean shut = closed && !SWITCH_WAS_CLOSED[hand.ordinal()];
            SWITCH_WAS_CLOSED[hand.ordinal()] = closed;
            BlockPos poked = poked(player, hand, pose);
            if (pose == null || HELD[hand.ordinal()] != null || station != null && HELD[other(hand).ordinal()] != null) {
                continue;
            }
            if (station != null) {
                Hands.Touch touch = Hands.touch(pose);
                // Where nothing opens by nearness a grip at the block beside is asked for too: the button has to come here.
                if (!shut && poked == null && HandsConfig.openNear() || USED[hand.ordinal()] || HandProps.holds(hand) || HandTray.isAtStack(hand) || HandTray.isAt(pose.position())
                        || touch != null && touch.station() == station || panelAt(pose) != null) {
                    continue;
                }
            }
            double nearest = station == null ? OPEN_WITHIN : Math.min(OPEN_WITHIN, distanceToBlock(pose.position(), station.pos()) - SWITCH_NEARER);
            BlockPos at = BlockPos.containing(pose.position());
            BlockPos found = null;
            for (BlockPos part : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                double distance = distanceToBlock(pose.position(), part);
                BlockPos pos = distance > nearest ? part : asked(player, part);
                if (distance > nearest || REFUSED.containsKey(pos) || isOpen(pos) || !DiegesisClientRuntime.opensByHand(player, pos)) {
                    continue;
                }
                boolean waits = waitsForAsking(player, pos);
                if (waits && distance <= HandOpening.ASK_WITHIN && !HandProps.holds(hand)) {
                    ASKS[hand.ordinal()] = pos.immutable();
                }
                boolean atNode = !HandsConfig.openNear() && shut && at(pose, pos);
                if (!HandOpening.opens(waits, station != null, shut, pos.equals(poked), atNode, distance)) {
                    continue;
                }
                nearest = distance;
                found = pos.immutable();
            }
            boolean over = station != null;
            if (found != null && DiegesisClientRuntime.openByHand(player, found)) {
                if (over) {
                    carriedOver = hand;
                    WAS_CLOSED[hand.ordinal()] = false;
                }
                return;
            }
            // A hand that shuts on an animal with a station over its inventory opens it, as the game's sneak-use does: a
            // station's menu open gives it up first, so the server hears the leaving before the coming. Not the animal ridden:
            // in the saddle the hands rest on it, the inventory button opens it there.
            net.minecraft.world.entity.Entity animal = found == null && shut && !HandProps.holds(hand) && !HandTray.isAtStack(hand)
                    && !HandTray.isAt(pose.position()) ? DiegesisClientRuntime.mountAtHand(player, pose.position()) : null;
            if (animal != null) {
                menusGiveWay();
                DiegesisClientRuntime.openMountByHand(player, animal);
                USED[hand.ordinal()] = true;
                return;
            }
        }
    }

    /** The stations whose code asked for it are left; nearness alone does not open them again. */
    private static void leaveAsked() {
        for (BlockPos pos : java.util.List.copyOf(LEAVING)) {
            for (ClientStation open : opened()) {
                if (open.pos().equals(pos)) {
                    leaveOne(open, true);
                    if (!open.isHeld()) {
                        LEFT_BY_CODE.add(pos);
                    }
                }
            }
        }
        LEAVING.clear();
        LEFT_BY_CODE.removeIf(pos -> {
            for (InteractionHand hand : InteractionHand.values()) {
                HandPose pose = Hands.trackedPose(hand);
                if (pose != null && distanceToBlock(pose.position(), pos) <= FORGET_BEYOND) {
                    return false;
                }
            }
            return true;
        });
    }

    /**
     * The block a hand at {@code part} asks at: the station's main block where any part of it may be touched (a monitor standing
     * on its lower half), else the block itself.
     */
    private static BlockPos asked(LocalPlayer player, BlockPos part) {
        BlockPos main = DiegesisClientRuntime.stationBlock(player, part);
        return main != null && !main.equals(part) && waitsForAsking(player, main) ? main : part;
    }

    /**
     * Whether the station at {@code pos} opens only when a hand asks for it: the player's setting or its type says so, or its own
     * code has just left it.
     */
    private static boolean waitsForAsking(LocalPlayer player, BlockPos pos) {
        return HandOpening.waits(HandsConfig.openNear(), opensByTouch(player, pos), LEFT_BY_CODE.contains(pos));
    }

    private static boolean opensByTouch(LocalPlayer player, BlockPos pos) {
        com.pockyl.diegesis.api.station.StationType type = com.pockyl.diegesis.impl.StationRegistry
                .find(player.level().getBlockState(pos)).orElse(null);
        return type != null && type.opensByTouch();
    }

    /** Whether the hand is at a part of the scene of the station at {@code pos}, shown there though not open. */
    private static boolean at(HandPose pose, BlockPos pos) {
        Hands.Touch touch = Hands.touch(pose);
        return touch != null && touch.station().pos().equals(pos);
    }

    /**
     * The block of a station waiting to be asked that the hand's finger came into since the last tick, pointing into it; null for
     * none. A hand that only brushes along the block, or hangs down beside it, points elsewhere.
     */
    private static BlockPos poked(LocalPlayer player, InteractionHand hand, HandPose pose) {
        Vec3 before = TIP_BEFORE[hand.ordinal()];
        Vec3 now = pose == null ? null : pose.position();
        TIP_BEFORE[hand.ordinal()] = now;
        if (before == null || now == null || Hands.isClosed(hand) || HandProps.holds(hand) || before.distanceToSqr(now) < 1.0e-10) {
            return null;
        }
        for (BlockPos part : BlockPos.betweenClosed(BlockPos.containing(Math.min(before.x, now.x), Math.min(before.y, now.y),
                Math.min(before.z, now.z)), BlockPos.containing(Math.max(before.x, now.x), Math.max(before.y, now.y), Math.max(before.z, now.z)))) {
            BlockPos pos = asked(player, part);
            if (isOpen(pos) || REFUSED.containsKey(pos) || !DiegesisClientRuntime.opensByHand(player, pos)
                    || !HandOpening.hearsFinger(HandsConfig.openNear(), opensByTouch(player, pos), LEFT_BY_CODE.contains(pos))) {
                continue;
            }
            net.minecraft.world.phys.BlockHitResult hit = player.level().getBlockState(part).getShape(player.level(), part).clip(before, now, part);
            if (hit == null || hit.isInside()) {
                continue;
            }
            double into = pose.direction().dot(hit.getDirection().getOpposite().step());
            if (into >= ASK_STRAIGHT || into > 0.0
                    && pose.direction().dot(now.subtract(before).normalize().toVector3f()) >= ASK_ALONG) {
                return pos.immutable();
            }
        }
        return null;
    }

    /**
     * Where a station stands: its block's middle, the middle of the animal a station is round, the middle of a held scene hung in
     * the air, or the palm one rides on.
     */
    static Vec3 centre(ClientStation open) {
        if (open.isHeld()) {
            return open.isOnHand() ? open.place() : open.heldFrame().toWorld(open.pos(), new org.joml.Vector3f(8.0F));
        }
        net.minecraft.world.entity.Entity entity = entityOf(open);
        return entity != null ? entity.getBoundingBox().getCenter() : Vec3.atCenterOf(open.pos());
    }

    /**
     * How far {@code eye} is from a station, for walking off from it: from its block's middle, or from the box of the animal a
     * station is round (a horse is long: its middle may lie beyond reach of a player who used it at its tail). Nobody walks off
     * from what is on their own hand.
     */
    private static double distanceFrom(ClientStation open, Vec3 eye) {
        if (open.isHeld()) {
            return open.isOnHand() ? 0.0 : eye.distanceTo(centre(open));
        }
        net.minecraft.world.entity.Entity entity = entityOf(open);
        return entity != null ? Math.sqrt(entity.getBoundingBox().distanceToSqr(eye)) : eye.distanceTo(Vec3.atCenterOf(open.pos()));
    }

    private static net.minecraft.world.entity.Entity entityOf(ClientStation open) {
        net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        return open.isEntity() && level != null ? level.getEntity(open.entityFrame().entity()) : null;
    }

    /**
     * The stations round the player open beside the one worked at: every one whose block is within reach of the hands, so
     * that a pot and the pan beside it are worked at together. Not those with a menu: a player has one menu open at a time,
     * and such a station opens when a hand comes to its block.
     */
    private static void joinNear(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        BlockPos feet = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 2, 2))) {
            double dx = Math.max(Math.max(pos.getX() - eye.x, 0.0), eye.x - pos.getX() - 1.0);
            double dz = Math.max(Math.max(pos.getZ() - eye.z, 0.0), eye.z - pos.getZ() - 1.0);
            boolean within = dx * dx + dz * dz <= GROUP_WITHIN * GROUP_WITHIN;
            if (WAITING_MENUS.containsKey(pos)) {
                if (!within && level(eye, pos) > BESIDE_LEFT_BEYOND || !DiegesisClientRuntime.opensByHand(player, pos)) {
                    WAITING_MENUS.remove(pos);
                }
                continue;
            }
            if (!within || isOpen(pos) || REFUSED.containsKey(pos)) {
                continue;
            }
            com.pockyl.diegesis.api.station.StationType type = DiegesisClientRuntime.handStationAt(player, pos);
            if (type != null && waitsForAsking(player, pos)) {
                continue;
            }
            if (type != null && type.authority() == Authority.MENU) {
                // It waits for the menu: shown shut, taken over by a grip or a thing brought to it.
                WAITING_MENUS.put(pos.immutable(), type);
            } else if (type != null && canGroup(type)) {
                DiegesisClientRuntime.joinByHand(player, pos.immutable());
            }
        }
        // Those the player walked away from are let go.
        WAITING_MENUS.keySet().removeIf(pos -> level(eye, pos) > BESIDE_LEFT_BEYOND);
    }

    /**
     * A hand that brings a thing in its fist to the block of a station waiting for its menu (coal to a furnace) and holds it
     * there for a moment takes the menu over to it: the thing is then laid as at any open station. Where nothing is to open by
     * nearness the thing has to be let go there ({@link #wakeFor}).
     */
    private static boolean wakeByCarrying(LocalPlayer player) {
        BlockPos to = null;
        if (!WAITING_MENUS.isEmpty() && HandsConfig.openNear()) {
            for (InteractionHand hand : InteractionHand.values()) {
                HandPose pose = Hands.pose(hand);
                if (pose == null || !HandProps.holds(hand)) {
                    continue;
                }
                for (BlockPos pos : WAITING_MENUS.keySet()) {
                    if (distanceToBlock(pose.position(), pos) <= WAKE_WITHIN
                            && (station == null || distanceToBlock(pose.position(), station.pos()) > WAKE_WITHIN)) {
                        to = pos;
                    }
                }
            }
        }
        if (to == null || !to.equals(wakingAt)) {
            wakingAt = to;
            wakingFor = 0;
            return false;
        }
        if (++wakingFor < WAKE_TICKS) {
            return false;
        }
        wakingAt = null;
        wakingFor = 0;
        return DiegesisClientRuntime.openByHand(player, to);
    }

    /**
     * The player stepped over to another station and faces it: it opens, as walking up to a counter's other end does. Not
     * while they work at the open one (a hand holding a thing of it, at the board, at the book or at a node of it), and only
     * once they have stood so for a moment, well nearer to the other block: two stations side by side
     * do not flicker, and a step back is needed to come back.
     */
    private static boolean steppedOver(LocalPlayer player) {
        BlockPos to = isWorking() ? null : standsAt(player);
        if (to == null || !to.equals(steppingTo)) {
            steppingTo = to;
            steppingFor = 0;
            return false;
        }
        if (++steppingFor < STEP_TICKS) {
            return false;
        }
        steppingTo = null;
        steppingFor = 0;
        return DiegesisClientRuntime.openByHand(player, to);
    }

    /** The other station's block the player stands at and faces, well nearer than the open one's, or null. */
    private static BlockPos standsAt(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        BlockPos best = null;
        double bestDistance = Math.min(STEP_WITHIN, level(eye, station.pos()) - STEP_NEARER);
        BlockPos feet = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 2, 2))) {
            double distance = level(eye, pos);
            if (distance >= bestDistance || pos.equals(station.pos()) || REFUSED.containsKey(pos)) {
                continue;
            }
            Vec3 towards = new Vec3(pos.getX() + 0.5 - eye.x, 0.0, pos.getZ() + 0.5 - eye.z);
            if (distance > 0.5 && towards.normalize().dot(look) < STEP_FACING || !DiegesisClientRuntime.opensByHand(player, pos)
                    || waitsForAsking(player, pos)) {
                continue;
            }
            best = pos.immutable();
            bestDistance = distance;
        }
        return best;
    }

    /**
     * Whether the player works at the open station: a hand holds a thing of it or is at it, its board or its book. Not the
     * eyes on its book: it hangs before the neighbour on that side, and a player who stepped over looks through it. An item
     * in the fist is no hold either: it is carried over to the next station, as food to the pot.
     */
    private static boolean isWorking() {
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            if (HELD[hand.ordinal()] != null) {
                return true;
            }
            if (pose == null) {
                continue;
            }
            Hands.Touch touch = Hands.touch(pose);
            if (HandTray.isAtStack(hand) || HandTray.isAt(pose.position()) || panelAt(pose) != null
                    || touch != null && touch.station() == station) {
                return true;
            }
        }
        return false;
    }

    /** From the eyes to the block's middle, level, in blocks. */
    private static double level(Vec3 eye, BlockPos pos) {
        double dx = pos.getX() + 0.5 - eye.x;
        double dz = pos.getZ() + 0.5 - eye.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double distanceToBlock(Vec3 point, BlockPos pos) {
        double dx = Math.max(Math.max(pos.getX() - point.x, 0.0), point.x - pos.getX() - 1.0);
        double dy = Math.max(Math.max(pos.getY() - point.y, 0.0), point.y - pos.getY() - 1.0);
        double dz = Math.max(Math.max(pos.getZ() - point.z, 0.0), point.z - pos.getZ() - 1.0);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Leaves every station open for the hands. */
    private static void end(boolean tellServer) {
        WAITING_MENUS.clear();
        wakingAt = null;
        for (ClientStation other : java.util.List.copyOf(BESIDE.values())) {
            leaveOne(other, tellServer);
        }
        if (station != null) {
            leaveOne(station, tellServer);
        }
        dropAll();
        OUT.forEach((node, of) -> node.goHome());
        OUT.clear();
        PUT_ASIDE.clear();
    }

    /**
     * Leaves one station: what the hands hold of it is let go, what of it lies about goes back to its place. The one worked
     * at hands over to the nearest station still open beside it.
     */
    private static void leaveOne(ClientStation left, boolean tellServer) {
        boolean worked = left == station;
        boolean in;
        HandScreens.leave(left);
        if (worked) {
            HandTyping.stationLeft();
            if (left.isHeld()) {
                pointing = InteractionHand.MAIN_HAND;
            }
            in = confirmed;
            putPanelsAway();
            station = null;
            confirmed = false;
            carriedOver = null;
            steppingTo = null;
        } else {
            in = !BESIDE_WAITING.remove(left.pos());
            BESIDE.remove(left.pos());
        }
        for (int i = 0; i < HELD.length; i++) {
            if (HELD[i] != null && belongs(left, HELD[i].node())) {
                HELD[i].cancel();
                HELD[i] = null;
            }
        }
        OUT.entrySet().removeIf(entry -> {
            if (entry.getValue() != left) {
                return false;
            }
            entry.getKey().goHome();
            return true;
        });
        PUT_ASIDE.values().removeIf(of -> of == left);
        REFUSED.putIfAbsent(left.pos().immutable(), LEFT_TICKS);
        if (tellServer && left.type().authority() == Authority.SERVER) {
            ClientPlatform.INSTANCE.sendToServer(groups() ? new Packets.Leave(left.pos()) : new Packets.Close());
        }
        if (left.type().authority() == Authority.MENU) {
            // Its menu closes on the server too (a crafting grid gives its items back), or the use still on its way is let be.
            com.pockyl.diegesis.impl.client.menu.MenuSession.get().leave(left);
        }
        if (in) {
            left.setFocusedInternal(false);
        }
        if (worked && !BESIDE.isEmpty()) {
            LocalPlayer player = Minecraft.getInstance().player;
            ClientStation next = null;
            double nearest = Double.MAX_VALUE;
            for (ClientStation other : BESIDE.values()) {
                double distance = player == null ? 0.0 : level(player.getEyePosition(), other.pos());
                if (distance < nearest) {
                    nearest = distance;
                    next = other;
                }
            }
            makeWorked(next);
        }
    }
}
