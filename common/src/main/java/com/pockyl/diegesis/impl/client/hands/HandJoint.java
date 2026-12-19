package com.pockyl.diegesis.impl.client.hands;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.JointBinding;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * A door, lid or drawer held by a tracked hand by its {@code joint}: it follows the hand along its hinge or slide within its
 * range, and stays exactly where the hand opens (shut the rest of the way within its latch). Where it is is the joint's
 * control, set at once on this client and sent to the station as a mouse-dragged slider is; the station's code draws it.
 *
 * <p>Felt in the hand: a light tick as it leaves its frame, a knock as it meets the frame again, a bump at its open stop, and a
 * drawer's runners as a soft rumble while it moves.
 */
final class HandJoint implements HandHold {
    /** Tell the logic at most this often while it moves, and once more when it is let go; as the mouse's slider does. */
    private static final long SEND_INTERVAL_MS = 60L;
    /** Pixels from the hinge's axis a hand is reckoned at, at least: right at the hinge a small move would swing it round. */
    private static final float LEAST_ARM = 2.0F;
    /** Of its range a second: arriving at an end this fast it is felt at full strength. */
    private static final float FULL_KNOCK = 2.5F;
    /** A knock or bump is never fainter than this share: the end is always felt. */
    private static final float LEAST_KNOCK = 0.3F;
    /** Seconds between two pulses of a drawer's runners while it moves. */
    private static final float RUMBLE_EVERY = 0.09F;
    /** Of its range a second: a drawer slower than this rumbles not at all, this much faster at full. */
    private static final float RUMBLE_FROM = 0.15F;
    private static final float RUMBLE_FULL = 2.0F;
    /** How strong a drawer's runners are felt at full speed. */
    private static final float RUMBLE_SHARE = 0.35F;

    private final ClientStation station;
    private final NodeInstance node;
    private final JointBinding joint;
    private final ControlSpec spec;
    /** Station space: the hinge's axis (unit) and a point on it, or the slide's whole travel. */
    private final Vector3f axis;
    private final Vector3f pivot;
    private final float startFraction;
    private final Vector3f palmBefore;
    /** The hinge: the hand's arm off the axis last frame and the angle turned since the grip, degrees. */
    private final Vector3f lastArm = new Vector3f();
    private boolean armKnown;
    private float turned;
    private final Matrix4f toStation = new Matrix4f();
    private float fraction;
    private long lastSent;
    private float sent;
    private long lastFrame;
    private float sinceRumble;
    /** The hand that last moved it, for the knock of the catch once it is let go; null before it moved. */
    private net.minecraft.world.InteractionHand hand;

    private HandJoint(ClientStation station, NodeInstance node, JointBinding joint, ControlSpec spec, HandPose pose) {
        this.station = station;
        this.node = node;
        this.joint = joint;
        this.spec = spec;
        this.sent = station.state().getControl(joint.control());
        this.startFraction = spec.fraction(sent);
        this.fraction = startFraction;
        Matrix4f base = node.jointBase(new Matrix4f());
        this.axis = base.transformDirection(new Vector3f(joint.axis()));
        this.pivot = base.transformPosition(new Vector3f(joint.pivot()));
        if (joint.type() == JointBinding.Type.SLIDE) {
            axis.mul(joint.range()[1] - joint.range()[0]);
        } else {
            axis.normalize();
        }
        this.palmBefore = Hands.palmAt(station, pose, toStation);
        this.lastFrame = System.nanoTime();
        if (joint.type() == JointBinding.Type.HINGE) {
            armKnown = arm(palmBefore, lastArm);
        }
    }

    /** A hand shut at a node with a joint: takes hold of it; null when its control is missing, locked or a button. */
    static HandJoint grip(ClientStation station, NodeInstance node, JointBinding joint, HandPose pose) {
        ControlSpec spec = station.type().schema().controls().get(joint.control());
        if (spec == null || spec.isLocked() || spec.isButton()) {
            return null;
        }
        return new HandJoint(station, node, joint, spec, pose);
    }

    @Override
    public NodeInstance node() {
        return node;
    }

    @Override
    public void follow(HandPose pose) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1.0e9F);
        lastFrame = now;
        Vector3f palm = Hands.palmAt(station, pose, toStation);
        float wanted;
        if (joint.type() == JointBinding.Type.SLIDE) {
            wanted = startFraction + new Vector3f(palm).sub(palmBefore).dot(axis) / Math.max(axis.lengthSquared(), 1.0e-4F);
        } else {
            // The angle the hand has gone round the hinge, step by step, so that a door opened past half a turn does not wrap.
            Vector3f arm = new Vector3f();
            if (arm(palm, arm)) {
                if (armKnown) {
                    float step = (float) Math.atan2(new Vector3f(lastArm).cross(arm).dot(axis), lastArm.dot(arm));
                    turned += (float) Math.toDegrees(step);
                }
                lastArm.set(arm);
                armKnown = true;
            }
            float travel = joint.range()[1] - joint.range()[0];
            wanted = Math.abs(travel) < 1.0e-3F ? startFraction : startFraction + turned / travel;
        }
        move(Clamp.clamp(wanted, 0.0F, 1.0F), dt, pose.hand());
        flush(false);
    }

    /** The hand's arm off the hinge's axis, square to it; false when the hand is on the axis itself. */
    private boolean arm(Vector3f palm, Vector3f dest) {
        dest.set(palm).sub(pivot);
        dest.sub(new Vector3f(axis).mul(dest.dot(axis)));
        return dest.length() >= LEAST_ARM;
    }

    /** Stands at {@code next} (0 shut to 1 open): the control at once on this client, felt in the hand at the ends. */
    private void move(float next, float dt, net.minecraft.world.InteractionHand hand) {
        this.hand = hand;
        float before = fraction;
        if (next == before) {
            sinceRumble += dt;
            return;
        }
        fraction = next;
        float speed = dt > 0.0F ? Math.abs(next - before) / dt : 0.0F;
        float knock = Math.max(LEAST_KNOCK, Math.min(1.0F, speed / FULL_KNOCK));
        if (next <= 0.0F) {
            // Met the frame.
            Hands.feel(hand, HandFeel.KNOCK, knock);
        } else if (next >= 1.0F) {
            // Met its stop.
            Hands.feel(hand, HandFeel.BUMP, knock);
        } else if (before <= 0.0F) {
            // Off the frame: its catch or seal lets go.
            Hands.feel(hand, HandFeel.TICK);
        } else if (joint.type() == JointBinding.Type.SLIDE) {
            sinceRumble += dt;
            if (sinceRumble >= RUMBLE_EVERY && speed > RUMBLE_FROM) {
                sinceRumble = 0.0F;
                Hands.feel(hand, HandFeel.GRIND, RUMBLE_SHARE * Math.min(1.0F, (speed - RUMBLE_FROM) / (RUMBLE_FULL - RUMBLE_FROM)));
            }
        }
        set(spec.valueAt(next));
    }

    private void set(float value) {
        float sanitized = spec.sanitize(value);
        if (sanitized == station.state().getControl(joint.control())) {
            return;
        }
        station.state().setControl(joint.control(), sanitized);
        station.onEvent(new SceneEvent.ControlMoved(joint.control(), sanitized));
    }

    @Override
    public void release() {
        if (fraction > 0.0F && fraction <= joint.latch()) {
            // So near to shut its catch takes it: shut the rest of the way, a soft knock in the opening hand.
            fraction = 0.0F;
            set(spec.valueAt(0.0F));
            if (hand != null) {
                Hands.feel(hand, HandFeel.KNOCK, LEAST_KNOCK);
            }
        }
        flush(true);
    }

    @Override
    public void cancel() {
        flush(true);
    }

    private void flush(boolean force) {
        float value = station.state().getControl(joint.control());
        long now = System.currentTimeMillis();
        if (value != sent && (force || now - lastSent >= SEND_INTERVAL_MS)) {
            lastSent = now;
            sent = value;
            station.perform(new StationAction.SetControl(joint.control(), value));
        }
    }
}
