package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.FingerTouch;
import com.pockyl.diegesis.api.client.FingerTouch.Phase;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.vr.VrSupport;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The displays of the open stations (nodes with {@code touch_screen}) under the fingers of tracked hands: a {@link FingerTouch}
 * for each hand at each of them, and what it does told to the station's code as the mouse would tell it. A hand that points at one
 * from further off works it by its grip, where it points, with the same words, and a beam is drawn from it to that place.
 *
 * <p>Once a frame, in two steps round the stations' own frame: {@link #frame} finds where the fingers are, so that a behaviour
 * asking {@code pointerOn} in its frame has this frame's point, then {@link #deliver} tells it what they did.
 */
public final class HandScreens {
    /** A hand works a display it points at by its grip from this near, in blocks: from wherever a block can be used. */
    private static final float AIM = 6.0F;
    /** Pointing, the hand's jerk as it shuts is no drag yet: metres of the player's on the display, for each metre it is away past one. */
    private static final float AIM_SLOP = 0.03F;
    /** So far before a display its block's own collision does not hold the drawn hand, in station pixels: many lie in a recess. */
    private static final float CLEAR = 16.0F;
    /** The drawn finger stays this far off the glass, in station pixels. */
    private static final float OFF_GLASS = 0.03F;

    private static final Finger[] FINGERS = {new Finger(InteractionHand.MAIN_HAND), new Finger(InteractionHand.OFF_HAND)};

    /** The hand that pressed last: with both pointing at one display the cursor is its. */
    private static InteractionHand pressedLast = InteractionHand.MAIN_HAND;

    private static final class Finger {
        final InteractionHand hand;
        /** One recogniser for each display the hand was near: each has to have seen the finger in front of it. */
        final Map<NodeInstance, FingerTouch> near = new IdentityHashMap<>();
        /** The display the finger is on or points at in this frame, with the point there, in the node's own pixels; else null. */
        Face face;
        ClientStation station;
        Phase phase = Phase.AWAY;
        boolean tap;
        final Vector3f point = new Vector3f();
        /** A touch from afar while the grip is shut, null otherwise. */
        FingerTouch aim;
        Face aimed;
        ClientStation aimedAt;
        boolean aimFresh;
        /** Where the hand points on the display, in the station's pixels, while it works it from further off; else null. */
        Vector3f ray;
        /** What a touch under way was told as: its display, and whether a drag scrolls and how far one step of the wheel goes. */
        NodeInstance down;
        ClientStation downAt;
        boolean stroke;
        float step;
        float scrolled;
        /** Where that touch was last, in the display's own pixels. */
        final Vector3f last = new Vector3f();
        /** The display wearing the hover look for this finger. */
        NodeInstance hovered;

        Finger(InteractionHand hand) {
            this.hand = hand;
        }
    }

    /** The front of a display node: its box's top (+Y), looked at with +X to the left and +Z up. */
    private record Face(NodeInstance node, Box box, float pixelX, float pixelY, float pixelZ, Matrix4f toNode) {
        static Face of(NodeInstance node) {
            Box box = node.collider();
            if (box == null) {
                return null;
            }
            Matrix4f matrix = new Matrix4f(node.pickMatrix());
            return new Face(node, box, matrix.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)).length(),
                    matrix.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).length(),
                    matrix.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).length(), new Matrix4f(matrix).invert());
        }

        float width() {
            return (box.to().x() - box.from().x()) * pixelX;
        }

        float height() {
            return (box.to().z() - box.from().z()) * pixelZ;
        }

        /** A point of the station on the face: x from its left edge, y from its top edge, z out in front of it. */
        Vector3f at(Vector3f point) {
            Vector3f local = toNode.transformPosition(point, new Vector3f());
            return new Vector3f((box.to().x() - local.x) * pixelX, (box.to().z() - local.z) * pixelZ, (local.y - box.to().y()) * pixelY);
        }

        /** Where the line meets the face from the front, as {@link #at} with the line's length in z; null when it does not. */
        Vector3f aimedAt(Vector3f from, Vector3f direction) {
            Vector3f origin = toNode.transformPosition(from, new Vector3f());
            Vector3f way = toNode.transformDirection(direction, new Vector3f());
            float before = origin.y - box.to().y();
            if (before <= 0.0F || way.y > -1.0e-4F) {
                return null;
            }
            // The direction is one station pixel long, so this is the way in station pixels too.
            float length = -before / way.y;
            Vector3f on = at(new Vector3f(direction).mul(length).add(from));
            return on.set(on.x, on.y, length);
        }

        boolean isInside(Vector3f on, float margin) {
            return on.x >= -margin && on.x <= width() + margin && on.y >= -margin && on.y <= height() + margin;
        }

        /** The node's own pixels of a point on the face. */
        void toNode(float across, float down, Vector3f into) {
            into.set(box.to().x() - across / pixelX, box.to().y(), box.to().z() - down / pixelZ);
        }
    }

    private HandScreens() {
    }

    /** Whether the node is a display worked by the fingertip. */
    static boolean isScreen(NodeInstance node) {
        return node != null && node.definition().touchScreen();
    }

    private static boolean isWorked(NodeInstance node) {
        return isScreen(node) && node.isEnabled() && node.isVisible();
    }

    /** A metre of the player's, in the station's pixels: a scene on a hand has its own size. */
    private static float metre(ClientStation station) {
        return VrSupport.worldScale() / station.pixel();
    }

    private static double now() {
        return Util.getNanos() / 1.0e9;
    }

    /** Once a frame, before the stations' own: where the fingers are. */
    static void frame() {
        List<ClientStation> open = HandsSession.openNow();
        for (Finger finger : FINGERS) {
            // A hand with something in it is no finger.
            HandPose pose = open.isEmpty() || HandsSession.held(finger.hand) != null || HandProps.holds(finger.hand) ? null
                    : Hands.pose(finger.hand);
            if (pose == null) {
                lose(finger);
            } else if (finger.aim != null) {
                goOnAiming(finger, pose, open);
            } else {
                touch(finger, pose, open);
            }
        }
    }

    private static void touch(Finger finger, HandPose pose, List<ClientStation> open) {
        clear(finger);
        double time = now();
        Matrix4f toStation = new Matrix4f();
        Set<NodeInstance> there = new HashSet<>();
        float nearest = Float.MAX_VALUE;
        NodeInstance held = null;
        ClientStation taken = other(finger).downAt;
        for (Map.Entry<NodeInstance, FingerTouch> entry : finger.near.entrySet()) {
            held = entry.getValue().isDown() ? entry.getKey() : held;
        }
        for (ClientStation station : open) {
            if (!Hands.isNear(station, pose)) {
                continue;
            }
            Vector3f tip = null;
            for (NodeInstance node : station.scene().nodes()) {
                Face face = isWorked(node) ? Face.of(node) : null;
                if (face == null) {
                    continue;
                }
                there.add(node);
                tip = tip == null ? Hands.palmAt(station, pose, toStation) : tip;
                Vector3f at = face.at(tip);
                FingerTouch touch = finger.near.computeIfAbsent(node, any -> new FingerTouch(face.width(), face.height(), metre(station)));
                if (held != null && held != node || taken == station) {
                    // The finger is down on another one and does not go through to this one; or the other hand's finger works
                    // this station: one at a time, as there is one cursor.
                    touch.lose();
                    continue;
                }
                touch.resize(face.width(), face.height(), metre(station));
                Phase phase = touch.feed(at.x, at.y, at.z, time);
                float distance = phase == Phase.HOVER ? at.z : phase == Phase.AWAY ? Float.MAX_VALUE : -1.0F;
                if (distance < nearest) {
                    nearest = distance;
                    set(finger, station, face, touch, phase);
                } else if (touch.isDown()) {
                    touch.lose();
                }
            }
        }
        // A display that is gone (the station left, the scene read again) takes its touch along.
        finger.near.keySet().retainAll(there);
        if (finger.face == null) {
            Aim aim = aimOf(pose, open);
            if (aim != null && aim.station() != taken) {
                finger.station = aim.station();
                finger.face = aim.face();
                finger.phase = Phase.HOVER;
                aim.face().toNode(aim.on().x, aim.on().y, finger.point);
                finger.ray = scenePoint(aim.face().node(), finger.point);
            }
        }
    }

    private static void set(Finger finger, ClientStation station, Face face, FingerTouch touch, Phase phase) {
        finger.station = station;
        finger.face = face;
        finger.phase = phase;
        finger.tap = touch.isTap();
        face.toNode(touch.across(), touch.down(), finger.point);
    }

    private static void clear(Finger finger) {
        finger.face = null;
        finger.station = null;
        finger.phase = Phase.AWAY;
        finger.ray = null;
        finger.tap = false;
    }

    /** The finger is not there (not tracked, busy, a screen open): a touch ends and is no tap. */
    private static void lose(Finger finger) {
        finger.near.clear();
        finger.aim = null;
        clear(finger);
    }

    /** Where a hand points on a display from a little way off. */
    private record Aim(ClientStation station, Face face, Vector3f on) {
    }

    private static Aim aimOf(HandPose pose, List<ClientStation> open) {
        if (VrSupport.isKeyboardUp()) {
            // The trigger presses the key the hand points at then, not what is behind the keyboard.
            return null;
        }
        Aim best = null;
        Matrix4f toStation = new Matrix4f();
        for (ClientStation station : open) {
            Vector3f tip = Hands.palmAt(station, pose, toStation);
            Vector3f direction = toStation.transformDirection(pose.direction()).normalize();
            for (NodeInstance node : station.scene().nodes()) {
                Face face = isWorked(node) ? Face.of(node) : null;
                Vector3f on = face == null ? null : face.aimedAt(tip, direction);
                if (on != null && on.z <= AIM / station.pixel() && face.isInside(on, 0.0F) && (best == null || on.z < best.on().z)) {
                    best = new Aim(station, face, on);
                }
            }
        }
        return best != null && isClear(best, pose) ? best : null;
    }

    /** Whether nothing stands between the hand and where it points; the station's own block does not count, its glass may lie in it. */
    private static boolean isClear(Aim aim, HandPose pose) {
        Vector3f point = new Vector3f();
        aim.face().toNode(aim.on().x, aim.on().y, point);
        Vector3f on = scenePoint(aim.face().node(), point);
        ClientStation station = aim.station();
        net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        return HandBeams.isClear(pose.position(), station.toWorld(on.x, on.y, on.z), pos -> pos.equals(station.pos())
                || station.pos().equals(com.pockyl.diegesis.impl.client.DiegesisClientRuntime.stationBlock(player, pos)));
    }

    /** Whether a grip of the hand would work a display now, or its finger is on one: the grip is not the game's there. */
    static boolean wants(HandPose pose) {
        Finger finger = FINGERS[pose.hand().ordinal()];
        return finger.aim != null || finger.face != null && finger.face.node().isEnabled() || aimOf(pose, HandsSession.openNow()) != null;
    }

    /**
     * The hand shut: it presses the display it points at, where it points, until it opens. A finger on a display goes on as it is.
     * The station whose display it is, or null when there is none for it.
     */
    static ClientStation grip(HandPose pose) {
        Finger finger = FINGERS[pose.hand().ordinal()];
        if (finger.face != null && finger.phase != Phase.UP && finger.near.values().stream().anyMatch(FingerTouch::isDown)) {
            return finger.station;
        }
        Aim aim = aimOf(pose, HandsSession.openNow());
        if (aim == null || aim.station() == other(finger).downAt) {
            return aim == null ? null : aim.station();
        }
        finger.near.clear();
        finger.aim = new FingerTouch(aim.face().width(), aim.face().height(), metre(aim.station())).slop(AIM_SLOP * Math.max(1.0F, aim.on().z / metre(aim.station())));
        finger.aim.feed(aim.on().x, aim.on().y, metre(aim.station()), now());
        finger.aimed = aim.face();
        finger.aimedAt = aim.station();
        finger.aimFresh = true;
        return aim.station();
    }

    private static void goOnAiming(Finger finger, HandPose pose, List<ClientStation> open) {
        clear(finger);
        ClientStation station = finger.aimedAt;
        NodeInstance node = finger.aimed.node();
        Face face = open.contains(station) && isWorked(node) && node.scene() == station.scene() ? Face.of(node) : null;
        Matrix4f toStation = new Matrix4f();
        Vector3f tip = Hands.palmAt(station, pose, toStation);
        Vector3f on = face == null ? null : face.aimedAt(tip, toStation.transformDirection(pose.direction()).normalize());
        Vector3f at = on != null || face == null ? null : face.at(tip);
        if (at != null && at.z <= 0.0F && face.isInside(at, FingerTouch.EDGE * metre(station))) {
            // The shut hand came to the glass itself.
            on = at;
        }
        if (on == null) {
            // It points away.
            finger.aim = null;
            return;
        }
        // A grip shut is a finger on the glass, however short it was; the opening hand is one drawn back.
        boolean shut = finger.aimFresh || Hands.isClosed(finger.hand);
        finger.aimFresh = false;
        finger.aim.resize(face.width(), face.height(), metre(station));
        Phase phase = finger.aim.feed(on.x, on.y, shut ? -0.01F * metre(station) : metre(station), now());
        set(finger, station, face, finger.aim, phase);
        if (on != at) {
            Vector3f point = new Vector3f();
            face.toNode(on.x, on.y, point);
            finger.ray = scenePoint(node, point);
        }
        if (!finger.aim.isDown()) {
            finger.aim = null;
        }
    }

    /** Once a frame, after the stations' own: what the fingers did, told as the mouse would. */
    static void deliver() {
        for (Finger finger : FINGERS) {
            NodeInstance on = finger.face == null ? null : finger.face.node();
            if (finger.down != null && (on != finger.down || finger.phase == Phase.DOWN || finger.phase == Phase.HOVER)) {
                // Lost, not lifted.
                finish(finger, false);
            }
            hover(finger, on);
            if (on == null || finger.phase != Phase.DOWN && finger.phase != Phase.HOVER && finger.down != on
                    || finger.phase == Phase.DOWN && other(finger).downAt == finger.station) {
                // Nowhere, or both fingers came down in one frame: only the first one counts, there is one cursor.
                continue;
            }
            ClientStation station = finger.station;
            boolean strokes = on.definition().strokes();
            switch (finger.phase) {
                case DOWN -> {
                    pressedLast = finger.hand;
                    finger.down = on;
                    finger.downAt = station;
                    finger.step = Math.max(0.0F, station.touchScroll(on.id()));
                    finger.scrolled = finger.point.z;
                    finger.last.set(finger.point);
                    finger.stroke = strokes && finger.step <= 0.0F;
                    Hands.feel(finger.hand, HandFeel.CLICK);
                    if (finger.stroke) {
                        stroke(finger, SceneEvent.Stroke.Phase.START, 0);
                    }
                }
                case HOLD -> {
                    if (finger.stroke) {
                        stroke(finger, SceneEvent.Stroke.Phase.MOVE, 0);
                    }
                }
                case DRAG -> {
                    finger.last.set(finger.point);
                    if (finger.stroke) {
                        stroke(finger, SceneEvent.Stroke.Phase.MOVE, 0);
                    } else if (finger.step > 0.0F && finger.point.z != finger.scrolled) {
                        // The wheel turned up brings what is above into view: the finger going down does the same.
                        station.scroll(on.id(), (finger.scrolled - finger.point.z) / finger.step);
                        finger.scrolled = finger.point.z;
                    }
                }
                case UP -> finish(finger, finger.tap);
                case HOVER -> {
                    if (strokes) {
                        stroke(finger, SceneEvent.Stroke.Phase.HOVER, -1);
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void finish(Finger finger, boolean tap) {
        NodeInstance node = finger.down;
        ClientStation station = finger.downAt;
        if (node == null) {
            return;
        }
        finger.down = null;
        finger.downAt = null;
        Vector3f at = scenePoint(node, finger.last);
        if (finger.stroke) {
            station.onEvent(new SceneEvent.Stroke(node.id(), SceneEvent.Stroke.Phase.END, 0, at));
        } else if (tap && node.definition().strokes()) {
            // Where a drag scrolls, the touch is a press only once it came up without one.
            station.onEvent(new SceneEvent.Stroke(node.id(), SceneEvent.Stroke.Phase.START, 0, at));
            station.onEvent(new SceneEvent.Stroke(node.id(), SceneEvent.Stroke.Phase.END, 0, at));
        } else if (tap) {
            station.onEvent(new SceneEvent.Click(node.id(), 0));
        }
    }

    private static void stroke(Finger finger, SceneEvent.Stroke.Phase phase, int button) {
        NodeInstance node = finger.face.node();
        finger.station.onEvent(new SceneEvent.Stroke(node.id(), phase, button, scenePoint(node, finger.point)));
    }

    /** A point in the node's own pixels, in the scene's. */
    private static Vector3f scenePoint(NodeInstance node, Vector3f point) {
        return node.pickMatrix().transformPosition(point, new Vector3f());
    }

    private static Finger other(Finger finger) {
        return FINGERS[1 - finger.hand.ordinal()];
    }

    private static void hover(Finger finger, NodeInstance on) {
        NodeInstance before = finger.hovered;
        if (before == on) {
            return;
        }
        finger.hovered = on;
        if (before != null && FINGERS[0].hovered != before && FINGERS[1].hovered != before) {
            before.setHovered(false);
        }
        if (on != null) {
            on.setHovered(true);
        }
    }

    /** The station is left: a touch there ends now, while its code still listens. */
    static void leave(ClientStation station) {
        for (Finger finger : FINGERS) {
            if (finger.downAt == station) {
                finish(finger, false);
            }
            if (finger.station == station) {
                clear(finger);
            }
            if (finger.aimedAt == station) {
                finger.aim = null;
            }
            if (finger.hovered != null && finger.hovered.scene() == station.scene()) {
                hover(finger, null);
            }
        }
    }

    /** Drops everything without a word (another level). */
    static void reset() {
        for (Finger finger : FINGERS) {
            lose(finger);
            finger.down = null;
            finger.downAt = null;
            finger.aimedAt = null;
            finger.aimed = null;
            finger.hovered = null;
        }
    }

    /** Which finger the station's code is told about: one that is down before one that only hovers or points, then the last that pressed. */
    private static Finger pointing(ClientStation station, NodeInstance node) {
        Finger best = null;
        for (Finger finger : FINGERS) {
            if (finger.face != null && finger.station == station && (node == null || finger.face.node() == node)
                    && (best == null || best.phase == Phase.HOVER && (finger.phase != Phase.HOVER || finger.hand == pressedLast))) {
                best = finger;
            }
        }
        return best;
    }

    /** The point of the display a finger is on or a hand points at, in the node's own pixels, on the plane at {@code height}. */
    static Optional<Vector3f> pointOnNode(ClientStation station, NodeInstance node, float height) {
        Finger finger = pointing(station, node);
        return finger == null ? Optional.empty() : Optional.of(new Vector3f(finger.point.x, height, finger.point.z));
    }

    /** The hand of that finger. */
    public static Optional<InteractionHand> hand(ClientStation station, NodeInstance node) {
        Finger finger = pointing(station, node);
        return finger == null ? Optional.empty() : Optional.of(finger.hand);
    }

    /** Whether the scene of the type has a display. */
    public static boolean hasDisplay(com.pockyl.diegesis.api.station.StationType type) {
        com.pockyl.diegesis.api.scene.SceneDefinition scene = com.pockyl.diegesis.impl.client.scene.SceneLibrary.INSTANCE.scene(type.scene());
        return scene != null && hasDisplay(scene.nodes());
    }

    private static boolean hasDisplay(List<com.pockyl.diegesis.api.scene.NodeDefinition> nodes) {
        for (com.pockyl.diegesis.api.scene.NodeDefinition node : nodes) {
            if (node.touchScreen() || hasDisplay(node.children())) {
                return true;
            }
        }
        return false;
    }

    /** The beams of the hands that point at a display, for one eye; the pose stack is the level's (camera at the origin). */
    public static void render(com.mojang.blaze3d.vertex.PoseStack poseStack, com.pockyl.diegesis.api.client.SceneBuffers buffers, Vec3 camera) {
        for (Finger finger : FINGERS) {
            HandPose pose = finger.ray == null || finger.station == null ? null : Hands.pose(finger.hand);
            if (pose != null) {
                HandBeams.draw(poseStack, buffers, camera, pose.position(), finger.station.toWorld(finger.ray.x, finger.ray.y, finger.ray.z),
                        finger.aim != null);
            }
        }
    }

    /** The same point of whatever display of the station a finger is at, in the station's pixels. */
    static Optional<Vector3f> point(ClientStation station) {
        Finger finger = pointing(station, null);
        return finger == null ? Optional.empty() : Optional.of(scenePoint(finger.face.node(), finger.point));
    }

    /** Whether a finger is down on a display of the station, as the mouse button would be. */
    static boolean isDown(ClientStation station) {
        return FINGERS[0].downAt == station || FINGERS[1].downAt == station;
    }

    /** Whether the hand has a finger down on a display: its grip is no other's meanwhile. */
    static boolean isDown(InteractionHand hand) {
        return FINGERS[hand.ordinal()].down != null;
    }

    /**
     * Where a hand at a display is drawn: on its glass while the finger is through it, and where it really is before it, whatever
     * the block's collision (the display may lie in a recess of a full block). Null when the hand is at none.
     */
    static Vec3 drawn(HandPose pose) {
        if (HandsSession.isHolder(pose.hand())) {
            // It has the scene in it, displays and all, and touches none of them.
            return null;
        }
        Finger finger = FINGERS[pose.hand().ordinal()];
        Matrix4f toStation = new Matrix4f();
        for (ClientStation station : HandsSession.openNow()) {
            if (!Hands.isNear(station, pose)) {
                continue;
            }
            Vector3f tip = Hands.palmAt(station, pose, toStation);
            for (NodeInstance node : station.scene().nodes()) {
                Face face = isWorked(node) ? Face.of(node) : null;
                Vector3f at = face == null ? null : face.at(tip);
                if (at == null || !face.isInside(at, FingerTouch.EDGE * metre(station))) {
                    continue;
                }
                FingerTouch touch = finger.near.get(node);
                if (at.z < OFF_GLASS && touch != null && touch.isDown()) {
                    Vector3f out = node.pickMatrix().transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize(OFF_GLASS - at.z).add(tip);
                    return station.toWorld(out.x, out.y, out.z);
                }
                if (at.z >= 0.0F && at.z <= CLEAR) {
                    return pose.position();
                }
            }
        }
        return null;
    }
}
