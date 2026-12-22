package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.UiSounds;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * A thing worked by its handle (a pan, a ladle) in a closed tracked hand: the whole thing is in the fist, goes and turns
 * with it, and the station hears the stroke the mouse would draw on the handle, the palm as its point; so a flick of the
 * wrist is the toss it is with the mouse. Let go, it stays where it is put: it comes down onto what is under it, and goes
 * back to its place when the player leaves the station.
 */
final class HandCarry implements HandHold {
    /** How far down a thing let go looks for something to stand on, in blocks; with nothing there it goes home. */
    private static final double FALL = 3.0;

    private final ClientStation station;
    /** The handle the hand is on, which the station hears strokes of. */
    private final NodeInstance grip;
    /** The thing that goes with the hand. */
    private final NodeInstance carried;
    /** From the palm to the thing's origin, before the hand's turn since it took it. */
    private final Vector3f offset;
    /** The hand's turn as it took the thing, inverted; with the thing's turn then, when it was passed over. */
    private final Quaternionf turnBefore;
    /** The turn the thing lay in as it was taken. */
    private final Quaternionf lies;
    private final Matrix4f toStation = new Matrix4f();
    private final Quaternionf turn = new Quaternionf();
    private final Vector3f place = new Vector3f();
    private final Vector3f palm = new Vector3f();
    /** The hand that holds it, which feels it: the other one once it was passed over. */
    private net.minecraft.world.InteractionHand hand;
    /** The vessel the thing's foot is in, or null. */
    private Vessel vessel;
    /** Where the foot is inside the vessel: after the hand, held back by what is in it. */
    private final Vector3f foot = new Vector3f();
    private long lastFrame = net.minecraft.util.Util.getNanos();
    /** How fast the foot comes after the hand inside a vessel, per second: a soup, not water and not dough. */
    private static final float THICK = 9.0F;
    /** Drawn through a vessel faster than this the hand feels it, and at this speed in full, pixels a second. */
    private static final float FELT_FROM = 3.0F;
    private static final float FELT_FULL = 60.0F;

    /**
     * The inside of a vessel (a node with a tank), in station space: what goes into it from above stays within its walls and
     * over its floor until it is lifted out over the rim.
     */
    private record Vessel(float minX, float maxX, float minZ, float maxZ, float floor, float top, boolean round) {
        private static final float WALL = 0.6F;

        static Vessel around(ClientStation station, NodeInstance carried, Vector3f point) {
            if (station.scene() == null) {
                return null;
            }
            for (NodeInstance node : station.scene().nodes()) {
                if (node.definition().tank().isEmpty() || node == carried) {
                    continue;
                }
                Box inner = node.definition().tank().get().inner();
                Vector3f a = node.matrix().transformPosition(new Vector3f(inner.from()));
                Vector3f b = node.matrix().transformPosition(new Vector3f(inner.to()));
                // The floor is no higher than where the thing's foot stands in its own place: a ladle's reaches the pot's bottom.
                Vessel vessel = new Vessel(Math.min(a.x, b.x), Math.max(a.x, b.x), Math.min(a.z, b.z), Math.max(a.z, b.z),
                        Math.min(Math.min(a.y, b.y) + 0.3F, carried.homePosition().y), Math.max(a.y, b.y),
                        node.definition().tank().get().round());
                if (point.x > vessel.minX && point.x < vessel.maxX && point.z > vessel.minZ && point.z < vessel.maxZ
                        && point.y > vessel.floor - 1.0F && point.y < vessel.top) {
                    return vessel;
                }
            }
            return null;
        }

        Vector3f keepIn(Vector3f point) {
            float middleX = (minX + maxX) / 2.0F;
            float middleZ = (minZ + maxZ) / 2.0F;
            if (round) {
                float reach = Math.max(0.0F, Math.min(maxX - minX, maxZ - minZ) / 2.0F - WALL);
                float dx = point.x - middleX;
                float dz = point.z - middleZ;
                float out = (float) Math.sqrt(dx * dx + dz * dz);
                if (out > reach) {
                    point.x = middleX + dx / out * reach;
                    point.z = middleZ + dz / out * reach;
                }
            } else {
                point.x = Math.max(minX + WALL, Math.min(maxX - WALL, point.x));
                point.z = Math.max(minZ + WALL, Math.min(maxZ - WALL, point.z));
            }
            point.y = Math.max(floor, point.y);
            return point;
        }
    }

    HandCarry(ClientStation station, NodeInstance grip, HandPose pose) {
        this.station = station;
        this.grip = grip;
        this.carried = wholeOf(grip);
        this.hand = pose.hand();
        Vector3f at = Hands.palmAt(station, pose, toStation);
        Vector3f origin = new Vector3f(carried.carryPosition());
        this.offset = origin.sub(at, new Vector3f());
        // Taken again from where it was left, it keeps the turn it lies in.
        this.turnBefore = Hands.turnAt(station, pose).invert();
        this.lies = carried.handTurn();
        carried.grabByHand(origin);
        palm.set(at);
        UiSounds.grab(grip.id(), grip.worldPosition());
        station.onEvent(new SceneEvent.Stroke(grip.id(), SceneEvent.Stroke.Phase.START, 0, new Vector3f(palm)));
    }

    /**
     * The thing a handle belongs to: the handle's parents as far up as they are things of their own (pickable groups), the
     * handle itself when it hangs on a fixed body.
     */
    private static NodeInstance wholeOf(NodeInstance grip) {
        NodeInstance whole = grip;
        while (whole.parent() != null && whole.parent().definition().pickable() && whole.parent().definition().id() != null) {
            whole = whole.parent();
        }
        return whole;
    }

    @Override
    public NodeInstance node() {
        return grip;
    }

    NodeInstance carried() {
        return carried;
    }

    @Override
    public void follow(HandPose pose) {
        palm.set(Hands.palmAt(station, pose, toStation));
        // How the hand turned since it took the thing moves it round the palm; the thing's own turn starts from how it lay.
        Hands.turnAt(station, pose).mul(turnBefore, turn);
        Vector3f arm = turn.transform(offset, new Vector3f());
        long now = net.minecraft.util.Util.getNanos();
        float dt = Math.min((now - lastFrame) / 1.0e9F, 0.1F);
        lastFrame = now;
        Vector3f end = new Vector3f(palm).add(arm);
        if (vessel == null) {
            vessel = Vessel.around(station, carried, end);
            foot.set(end);
        } else if (end.y > vessel.top + 1.0F) {
            // Lifted out over the rim.
            vessel = null;
        }
        if (vessel != null && dt > 0.0F) {
            // Its foot is inside a vessel: the walls and the floor keep it in, so the thing turns about the fist like a lever
            // instead of going through them, and what is in the vessel holds it back: it comes after the hand, and the
            // hand feels how fast it is drawn through.
            Vector3f want = vessel.keepIn(new Vector3f(end));
            float before = foot.distance(want);
            foot.lerp(want, 1.0F - (float) Math.exp(-dt * THICK));
            float drawn = before / Math.max(dt, 1.0e-3F) * (1.0F - (float) Math.exp(-dt * THICK)) ;
            if (drawn > FELT_FROM) {
                Hands.feel(hand, HandFeel.THICK, drawn / FELT_FULL);
            }
            Vector3f held = new Vector3f(foot).sub(palm);
            if (held.lengthSquared() > 1.0e-4F && arm.lengthSquared() > 1.0e-4F) {
                held.normalize(arm.length());
                turn.premul(new Quaternionf().rotationTo(arm, held));
                arm.set(held);
            }
        }
        carried.carryTo(place.set(palm).add(arm));
        carried.setHandTurn(turn.mul(lies));
        station.onEvent(new SceneEvent.Stroke(grip.id(), SceneEvent.Stroke.Phase.MOVE, 0, new Vector3f(palm)));
    }

    /**
     * Passed to the other hand, by the handle or anywhere on the thing: from now on it turns and goes with that hand, from
     * where and how it is now, and its strokes are still the handle's.
     */
    @Override
    public boolean retake(HandPose pose) {
        Vector3f at = Hands.palmAt(station, pose, toStation);
        // The turn it is drawn in now, less the turn it lay in: what the hands have turned it by.
        Quaternionf now = new Quaternionf(carried.handTurn()).mul(new Quaternionf(lies).invert());
        now.transformInverse(new Vector3f(carried.carryPosition()).sub(at), offset);
        Hands.turnAt(station, pose).invert(turnBefore).mul(now);
        hand = pose.hand();
        palm.set(at);
        return true;
    }

    @Override
    public boolean covers(NodeInstance other) {
        for (NodeInstance at = other; at != null; at = at.parent()) {
            if (at == carried) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void release() {
        station.onEvent(new SceneEvent.Stroke(grip.id(), SceneEvent.Stroke.Phase.END, 0, new Vector3f(palm)));
        // A thing that hangs on a fixed body (a pot's ladle) belongs there: let go anywhere, it goes back to its place.
        // Nor is there anything beside a scene on the hand to put it down on.
        Vector3f rest = hangs() || station.isOnHand() ? null : restUnder();
        if (rest == null) {
            sendHome();
        } else {
            carried.leaveAt(rest);
            UiSounds.setDown(grip.id(), grip.worldPosition());
        }
    }

    @Override
    public void cancel() {
        station.onEvent(new SceneEvent.Stroke(grip.id(), SceneEvent.Stroke.Phase.END, 0, new Vector3f(palm)));
        sendHome();
    }

    /** Back to its place from where it is now: out of the hand first, as a held node does not go home. */
    private void sendHome() {
        carried.leaveAsIs();
        carried.goHome();
    }

    /**
     * Whether the carried thing hangs on a fixed body: its whole still has a parent, which is then no thing of its own (not
     * pickable, or without an id; see {@link #wholeOf}). A thing of its own (the skillet's pan, a pickable group at the top
     * of the scene) has none.
     */
    private boolean hangs() {
        return carried.parent() != null;
    }

    /**
     * Where the thing comes to rest when let go here: straight down until the first of its points meets a block face (its
     * foot, and the middle of each of its hit boxes: for a ladle its two ends), or its own place when it is let go close over
     * that; null with nothing under it.
     */
    private Vector3f restUnder() {
        Vector3f origin = new Vector3f(carried.carryPosition());
        Vector3f home = carried.homePosition();
        if (Math.abs(origin.x - home.x) < 2.0F && Math.abs(origin.z - home.z) < 2.0F && Math.abs(origin.y - home.y) < 6.0F) {
            return null;
        }
        java.util.List<Vector3f> points = new java.util.ArrayList<>();
        points.add(new Vector3f(origin));
        middles(carried, points);
        float fall = Float.MAX_VALUE;
        for (Vector3f point : points) {
            Vec3 from = station.toWorld(point.x, point.y + 0.5F, point.z);
            BlockHitResult hit = Minecraft.getInstance().level.clip(new ClipContext(from, from.subtract(0.0, FALL, 0.0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                // Station pixels are sixteenths of a block and its space is only turned about the vertical: heights carry over.
                fall = Math.min(fall, (float) (from.y - hit.getLocation().y) * 16.0F - 0.5F);
            }
        }
        return fall == Float.MAX_VALUE ? null : origin.sub(0.0F, Math.max(0.0F, fall), 0.0F);
    }

    private static void middles(NodeInstance node, java.util.List<Vector3f> points) {
        Box box = node.collider();
        if (box != null) {
            points.add(node.matrix().transformPosition(new Vector3f(box.from()).add(box.to()).mul(0.5F)));
        }
        for (NodeInstance child : node.children()) {
            middles(child, points);
        }
    }
}
