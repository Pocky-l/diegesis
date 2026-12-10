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
 * (or by a use), and shuts when the player has walked away from it.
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
    /** The player this far from the station has left it, in blocks from the eyes to the block's centre. */
    private static final double LEFT_BEYOND = 3.5;
    /** Ticks a block the server refused is not opened by a hand again. */
    private static final int REFUSED_TICKS = 60;

    private static ClientStation station;
    private static boolean confirmed;
    private static final Map<BlockPos, Integer> REFUSED = new HashMap<>();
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
    /** The things taken out of their places at the station worked at. */
    private static final java.util.Set<NodeInstance> OUT = new java.util.HashSet<>();
    /** The things carried by a hand and put down elsewhere, which go back to their places when the player steps away. */
    private static final java.util.Set<NodeInstance> PUT_ASIDE = new java.util.HashSet<>();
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

    private HandsSession() {
    }

    public static ClientStation station() {
        return station;
    }

    /** Whether {@code candidate} is the station worked at by hand and the server (if it has a say) let the player in. */
    public static boolean isAt(ClientStation candidate) {
        return station != null && station == candidate && confirmed;
    }

    /** Starts working at a station by hand; {@code awaitServer} for server stations until the server answers. */
    public static void begin(ClientStation target, boolean awaitServer) {
        if (station != null) {
            if (station.pos().equals(target.pos())) {
                return;
            }
            end(true);
        }
        station = target;
        confirmed = !awaitServer;
        if (confirmed) {
            station.setFocusedInternal(true);
        }
    }

    /**
     * Where the pointing hand is over the level plane at {@code height}, in the station's pixels: what a station's code gets
     * when it asks for the cursor. The pointing hand is the one that gripped last, the main hand until then.
     */
    public static java.util.Optional<org.joml.Vector3f> pointOn(ClientStation target, float height) {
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
     * onto it.
     */
    public static java.util.Optional<org.joml.Vector3f> pointOnNode(ClientStation target, NodeInstance node, float height) {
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

    /** Whether the pointing hand's grip is shut. */
    public static boolean isPointerHeld() {
        return Hands.isClosed(pointing);
    }

    /** Whether the hand is at something it could take or press now: by touch, or by pointing at a node made for that. */
    public static boolean reaches(InteractionHand hand) {
        HandPose pose = Hands.pose(hand);
        return pose != null && (HELD[hand.ordinal()] != null || HandProps.wants(hand) || HandPull.aims(hand) || Hands.touch(pose) != null
                || station != null && confirmed && (Hands.pointedAt(station, pose) != null || panelAt(pose) != null));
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

    /** The hand that has a thing in its fist is the working one; the main hand with what the player holds otherwise. */
    private static InteractionHand workingHand() {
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

    /** Before another station is asked for: the one worked at is left first, so the server hears the leaving before the coming. */
    public static void leaveFor(BlockPos pos) {
        if (station != null && !station.pos().equals(pos)) {
            end(true);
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
        }
    }

    /** The server refused, or ended the player's use. */
    public static void closedByServer(BlockPos pos) {
        if (station != null && station.pos().equals(pos)) {
            REFUSED.put(pos.immutable(), REFUSED_TICKS);
            end(false);
        }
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

    /** Whether the hand holds something of a station, or its grip just now did something there. */
    public static boolean isBusy(InteractionHand hand) {
        return HELD[hand.ordinal()] != null || USED[hand.ordinal()];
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
        if (!confirmed || station.scene() == null) {
            return;
        }
        if (cameAt == null) {
            Vec3 block = Vec3.atCenterOf(station.pos());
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
                OUT.add(node);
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
            OUT.add(node);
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
            if (touch == null || !isAt(touch.station())) {
                continue;
            }
            USED[hand.ordinal()] = true;
            // In the mouse's order: a control first, then a thing to carry, else the node hears a click.
            NodeDefinition definition = touch.node().definition();
            HandFeel felt = HandFeel.POP;
            if (definition.control().isPresent()) {
                HELD[hand.ordinal()] = HandControl.press(touch.station(), touch.node(), definition.control().get(), pose);
                // A button or a toggle is worked at once and clicks; a knob or a slider is taken hold of.
                felt = HELD[hand.ordinal()] == null ? HandFeel.CLICK : HandFeel.POP;
            } else if (definition.grabbable().isPresent()) {
                HELD[hand.ordinal()] = new HandGrab(touch.station(), touch.node(), definition.grabbable().get(), pose);
            } else if (definition.strokes()) {
                HandCarry carry = new HandCarry(touch.station(), touch.node(), pose);
                HELD[hand.ordinal()] = carry;
                OUT.add(carry.carried());
                PUT_ASIDE.add(carry.carried());
            } else if (hand == InteractionHand.MAIN_HAND && HandItems.lay(touch.station(), touch.node(), player)) {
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
        int slot = from == null ? -1 : HandItems.takeInto(touch.station(), from, player);
        if (slot < 0) {
            return false;
        }
        HandProps.hold(player, hand, slot, HandItems.lastTaken, pose, from);
        return true;
    }

    private static boolean isWorked(NodeInstance node) {
        NodeDefinition definition = node.definition();
        return definition.grabbable().isPresent() || definition.control().isPresent() || definition.strokes();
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

    /** Drops everything at once (level change, disconnect). */
    public static void reset() {
        java.util.Arrays.fill(HELD, null);
        OUT.clear();
        HUNG.clear();
        station = null;
        confirmed = false;
        carriedOver = null;
        cameAt = null;
        steppingTo = null;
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
        if (station != null) {
            if (player == null || !player.isAlive() || !Hands.isActive() || !station.stillThere()
                    || player.getEyePosition().distanceTo(Vec3.atCenterOf(station.pos())) > LEFT_BEYOND) {
                end(true);
                return;
            }
            if (!PUT_ASIDE.isEmpty() && level(player.getEyePosition(), station.pos()) > STEPPED_AWAY
                    && HELD[0] == null && HELD[1] == null) {
                PUT_ASIDE.forEach(NodeInstance::goHome);
                PUT_ASIDE.clear();
            }
            if (confirmed) {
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
        if (station != null && confirmed && steppedOver(player)) {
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
            if (pose == null || HELD[hand.ordinal()] != null || station != null && HELD[other(hand).ordinal()] != null) {
                continue;
            }
            if (station != null) {
                Hands.Touch touch = Hands.touch(pose);
                if (!shut || USED[hand.ordinal()] || HandProps.holds(hand) || HandTray.isAtStack(hand) || HandTray.isAt(pose.position())
                        || touch != null && touch.station() == station || panelAt(pose) != null) {
                    continue;
                }
            }
            double nearest = station == null ? OPEN_WITHIN : Math.min(OPEN_WITHIN, distanceToBlock(pose.position(), station.pos()) - SWITCH_NEARER);
            BlockPos at = BlockPos.containing(pose.position());
            BlockPos found = null;
            for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                double distance = distanceToBlock(pose.position(), pos);
                if (distance <= nearest && !REFUSED.containsKey(pos) && (station == null || !pos.equals(station.pos()))
                        && DiegesisClientRuntime.opensByHand(player, pos)) {
                    nearest = distance;
                    found = pos.immutable();
                }
            }
            boolean over = station != null;
            if (found != null && DiegesisClientRuntime.openByHand(player, found)) {
                if (over) {
                    carriedOver = hand;
                    WAS_CLOSED[hand.ordinal()] = false;
                }
                return;
            }
        }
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
            if (distance > 0.5 && towards.normalize().dot(look) < STEP_FACING || !DiegesisClientRuntime.opensByHand(player, pos)) {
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

    private static void end(boolean tellServer) {
        ClientStation left = station;
        station = null;
        if (left == null) {
            return;
        }
        dropAll();
        // What was left lying about goes back to its place.
        OUT.forEach(NodeInstance::goHome);
        OUT.clear();
        PUT_ASIDE.clear();
        HUNG.clear();
        cameAt = null;
        carriedOver = null;
        steppingTo = null;
        REFUSED.putIfAbsent(left.pos().immutable(), LEFT_TICKS);
        if (tellServer && left.type().authority() == Authority.SERVER) {
            ClientPlatform.INSTANCE.sendToServer(new Packets.Close());
        }
        if (left.type().authority() == Authority.MENU) {
            // Its menu closes on the server too (a crafting grid gives its items back), or the use still on its way is let be.
            com.pockyl.diegesis.impl.client.menu.MenuSession.get().leave(left);
        }
        if (confirmed) {
            left.setFocusedInternal(false);
        }
        confirmed = false;
    }
}
