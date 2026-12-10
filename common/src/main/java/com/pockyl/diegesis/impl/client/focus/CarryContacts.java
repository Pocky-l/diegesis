package com.pockyl.diegesis.impl.client.focus;

import java.util.HashSet;
import java.util.Set;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.Grabbable;
import com.pockyl.diegesis.api.scene.fx.Reaction;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.fx.Exposure;
import com.pockyl.diegesis.impl.client.fx.ExposureTracker;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * What a carried node meets on its way, whatever carries it (the cursor or a tracked hand): the nodes it starts and stops
 * touching, the liquids it goes under, the marked nodes it is exposed to, and its shakes. All told to the station as events.
 */
public final class CarryContacts {
    /** The shortest swing (pixels) and the longest time (seconds) one stroke of a shake may take. */
    private static final float SHAKE_LENGTH = 2.0F;
    private static final float SHAKE_TIME = 0.6F;

    private final ClientStation station;
    private final NodeInstance node;
    private final Grabbable grabbable;

    public CarryContacts(ClientStation station, NodeInstance node, Grabbable grabbable) {
        this.station = station;
        this.node = node;
        this.grabbable = grabbable;
        this.exposure = new ExposureTracker(node.id());
    }

    private boolean isPartOfHeld(NodeInstance other) {
        for (NodeInstance at = other; at != null; at = at.parent()) {
            if (at == node) {
                return true;
            }
        }
        return false;
    }

    /** The carried node's place in the last frame, for {@link #shake}. */
    private final Vector3f shakeLast = new Vector3f(Float.NaN, 0.0F, 0.0F);
    /** The way the current swing goes (unit), zero before the first move. */
    private final Vector3f swingWay = new Vector3f();
    private final Vector3f shakeStep = new Vector3f();
    private float swingLength;
    private float swingTime;

    /**
     * Tells {@link SceneEvent.Shake} each time the carried node turns back after a swing: what goes on along the way the swing
     * started (a step against it by more than a third of its own length ends it), so a wobble while moving across does not count.
     * Read from where the hand puts the node, not from the node itself, which follows the hand softly and would round a quick
     * shake off.
     */
    public void shake(Vector3fc at, float dt) {
        if (Float.isNaN(shakeLast.x)) {
            shakeLast.set(at);
            return;
        }
        shakeStep.set(at).sub(shakeLast);
        shakeLast.set(at);
        swingTime += dt;
        float step = shakeStep.length();
        if (step < 0.05F) {
            return;
        }
        if (swingWay.lengthSquared() == 0.0F) {
            swingWay.set(shakeStep).div(step);
            swingLength = step;
            swingTime = dt;
            return;
        }
        float along = shakeStep.dot(swingWay);
        if (along < -step / 3.0F) {
            if (swingLength >= SHAKE_LENGTH && swingTime <= SHAKE_TIME) {
                station.onEvent(new SceneEvent.Shake(node.id(), swingLength, swingLength / Math.max(swingTime, 1.0E-3F)));
            }
            swingWay.set(shakeStep).div(step);
            swingLength = step;
            swingTime = dt;
        } else {
            swingLength += Math.max(along, 0.0F);
        }
    }

    private final Set<NodeInstance> touching = new HashSet<>();
    private final Set<NodeInstance> submerged = new HashSet<>();
    private final ExposureTracker exposure;
    private final Vector3f lastAt = new Vector3f(Float.NaN, 0.0F, 0.0F);
    /** Scratch boxes and point for the scan below: it runs every frame over every node. */
    private final float[] ownBox = new float[6];
    private final float[] otherBox = new float[6];
    private final Vector3f corner = new Vector3f();

    /**
     * Every frame, after the node was carried to its place: reports which nodes the carried one starts or stops touching (hit boxes in station space), which liquids it goes under,
     * and what marked nodes expose it to.
     */
    public void step(float dt) {
        Box touchingPart = grabbable.contact().orElse(node.collider());
        if (touchingPart == null) {
            return;
        }
        Vector3f at = corner.set(node.carryPosition());
        float speed = Float.isNaN(lastAt.x) || dt <= 0.0F ? 0.0F : at.distance(lastAt) / dt;
        lastAt.set(at);
        bounds(node, touchingPart.from(), touchingPart.to(), ownBox, corner);
        float[] own = ownBox;
        for (NodeInstance other : station.scene().nodes()) {
            if (!other.isVisible() || isPartOfHeld(other)) {
                continue;
            }
            if (other.liquid() != null && other.definition().tank().isPresent()) {
                submerge(other);
            }
            if (other.collider() == null) {
                continue;
            }
            float[] box = bounds(other, other.collider().from(), other.collider().to(), otherBox, corner);
            boolean overlaps = own[0] < box[3] && own[3] > box[0] && own[1] < box[4] && own[4] > box[1] && own[2] < box[5]
                    && own[5] > box[2];
            if (overlaps && touching.add(other)) {
                station.onEvent(new SceneEvent.Contact(node.id(), other.id(), true, speed));
                if (Exposure.canBeMarked(other.definition())) {
                    exposure.touch(station, other.id());
                }
            } else if (!overlaps && touching.remove(other)) {
                station.onEvent(new SceneEvent.Contact(node.id(), other.id(), false, speed));
                exposure.leave(station, other.id());
            }
        }
    }

    /** Whether the carried node's contact box is under the liquid of {@code tank}'s node now; tells when that changes. */
    private void submerge(NodeInstance tank) {
        Box inner = tank.definition().tank().get().inner();
        float fraction = tank.liquid().fraction();
        boolean under = false;
        float depth = 0.0F;
        if (fraction > 0.01F) {
            float surface = inner.from().y() + (inner.to().y() - inner.from().y()) * fraction;
            float[] liquid = bounds(tank, inner.from(), corner.set(inner.to().x(), surface, inner.to().z()), otherBox, corner);
            float[] own = ownBox;
            under = own[0] < liquid[3] && own[3] > liquid[0] && own[2] < liquid[5] && own[5] > liquid[2] && own[1] < liquid[4]
                    && own[4] > liquid[1];
            depth = liquid[4] - own[1];
        }
        if (under && submerged.add(tank)) {
            station.onEvent(new SceneEvent.Submerge(node.id(), tank.id(), true, depth),
                    Reaction.On.SUBMERGE, node.id(), null, tank.id(), null, 0.0F, null);
        } else if (!under && submerged.remove(tank)) {
            station.onEvent(new SceneEvent.Submerge(node.id(), tank.id(), false, 0.0F),
                    Reaction.On.EMERGE, node.id(), null, tank.id(), null, 0.0F, null);
        }
    }

    /** Let go of: what it was under comes out of it and what it was exposed to ends. Touches end without a word, as ever. */
    public void end() {
        for (NodeInstance tank : submerged) {
            station.onEvent(new SceneEvent.Submerge(node.id(), tank.id(), false, 0.0F),
                    Reaction.On.EMERGE, node.id(), null, tank.id(), null, 0.0F, null);
        }
        submerged.clear();
        exposure.clear(station);
    }

    /** A box of a node (in its pixels) as an axis-aligned box in station space, into {@code dest}: min x, y, z, max x, y, z. */
    static float[] bounds(NodeInstance node, Vector3fc from, Vector3fc to, float[] dest, Vector3f scratch) {
        float x0 = from.x();
        float y0 = from.y();
        float z0 = from.z();
        float x1 = to.x();
        float y1 = to.y();
        float z1 = to.z();
        dest[0] = Float.MAX_VALUE;
        dest[1] = Float.MAX_VALUE;
        dest[2] = Float.MAX_VALUE;
        dest[3] = -Float.MAX_VALUE;
        dest[4] = -Float.MAX_VALUE;
        dest[5] = -Float.MAX_VALUE;
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = node.matrix().transformPosition(scratch.set((corner & 1) == 0 ? x0 : x1, (corner & 2) == 0 ? y0 : y1,
                    (corner & 4) == 0 ? z0 : z1));
            dest[0] = Math.min(dest[0], point.x);
            dest[1] = Math.min(dest[1], point.y);
            dest[2] = Math.min(dest[2], point.z);
            dest[3] = Math.max(dest[3], point.x);
            dest[4] = Math.max(dest[4], point.y);
            dest[5] = Math.max(dest[5], point.z);
        }
        return dest;
    }

    /** A box of a node (in its pixels) as an axis-aligned box in station space: min x, y, z, max x, y, z. */
    static float[] bounds(NodeInstance node, Box part) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        Vector3fc from = part.from();
        Vector3fc to = part.to();
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = node.matrix().transformPosition(new Vector3f((corner & 1) == 0 ? from.x() : to.x(),
                    (corner & 2) == 0 ? from.y() : to.y(), (corner & 4) == 0 ? from.z() : to.z()));
            box[0] = Math.min(box[0], point.x);
            box[1] = Math.min(box[1], point.y);
            box[2] = Math.min(box[2], point.z);
            box[3] = Math.max(box[3], point.x);
            box[4] = Math.max(box[4], point.y);
            box[5] = Math.max(box[5], point.z);
        }
        return box;
    }
}
