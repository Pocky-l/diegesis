package com.pockyl.diegesis.impl.client.hands;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.ControlBinding;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.UiSounds;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * A control worked by a tracked hand. A button is pressed and a toggle flipped by shutting the hand at it; a knob is held
 * and turned with the wrist about its own axis; a slider is held and moved along its track. The station hears what the
 * mouse tells it: the same actions and events.
 */
final class HandControl implements HandHold {
    /** Tell the logic at most this often while a control moves, and once more when it is let go; as the mouse does. */
    private static final long SEND_INTERVAL_MS = 60L;
    /** A wrist turns about half a circle with ease, a dial goes three quarters: the knob turns this much further than the wrist. */
    private static final float KNOB_GAIN = 1.5F;

    private final ClientStation station;
    private final NodeInstance node;
    private final ControlBinding control;
    private final ControlSpec spec;
    private final float startFraction;
    /** The knob's axis, or the slider's whole travel, in station space. */
    private final Vector3f axis;
    private final Vector3f palmBefore;
    private final Quaternionf turnBefore;
    private final Matrix4f toStation = new Matrix4f();
    private long lastSent;
    private float sent;

    private HandControl(ClientStation station, NodeInstance node, ControlBinding control, ControlSpec spec, HandPose pose) {
        this.station = station;
        this.node = node;
        this.control = control;
        this.spec = spec;
        this.sent = station.state().getControl(control.control());
        this.startFraction = spec.fraction(sent);
        this.axis = node.restMatrix().transformDirection(new Vector3f(control.axis()));
        if (control.type() == ControlBinding.Type.SLIDER) {
            axis.mul(control.range()[1] - control.range()[0]);
        } else {
            axis.normalize();
        }
        this.palmBefore = Hands.palmAt(station, pose, toStation);
        this.turnBefore = Hands.turnAt(station, pose).invert();
    }

    /**
     * A hand shut at a control node: presses or flips it at once, or takes hold of a knob or slider.
     *
     * @return what the hand holds now, or null when the control needs no holding (or is locked)
     */
    static HandControl press(ClientStation station, NodeInstance node, ControlBinding control, HandPose pose) {
        ControlSpec spec = station.type().schema().controls().get(control.control());
        if (spec == null || spec.isLocked()) {
            return null;
        }
        switch (control.type()) {
            case BUTTON -> {
                node.pulse();
                UiSounds.button(node.id(), node.worldPosition());
                if (spec.isButton()) {
                    station.perform(new StationAction.Press(control.control()));
                }
                station.onEvent(new SceneEvent.ButtonPressed(control.control()));
            }
            case TOGGLE -> {
                if (!spec.isButton()) {
                    float current = station.state().getControl(control.control());
                    float next = spec.fraction(current) < 0.5F ? spec.max() : spec.min();
                    set(station, node, control, spec, next, true, null);
                    UiSounds.toggle(node.id(), node.worldPosition(), next > current);
                }
            }
            case KNOB, SLIDER -> {
                if (!spec.isButton()) {
                    return new HandControl(station, node, control, spec, pose);
                }
            }
        }
        return null;
    }

    @Override
    public NodeInstance node() {
        return node;
    }

    @Override
    public void follow(HandPose pose) {
        float fraction;
        if (control.type() == ControlBinding.Type.SLIDER) {
            Vector3f moved = Hands.palmAt(station, pose, toStation).sub(palmBefore);
            fraction = startFraction + moved.dot(axis) / Math.max(axis.lengthSquared(), 1.0e-4F);
        } else {
            // The part of the hand's turn that goes about the knob's axis (its twist), in degrees.
            Quaternionf turn = Hands.turnAt(station, pose).mul(turnBefore);
            float twist = (float) Math.toDegrees(2.0 * Math.atan2(turn.x * axis.x + turn.y * axis.y + turn.z * axis.z, turn.w));
            float travel = control.range()[1] - control.range()[0];
            fraction = Math.abs(travel) < 1.0e-3F ? startFraction : startFraction + Mth.wrapDegrees(twist) * KNOB_GAIN / travel;
        }
        float before = station.state().getControl(control.control());
        set(station, node, control, spec, spec.valueAt(Clamp.clamp(fraction, 0.0F, 1.0F)), false, pose.hand());
        if (spec.steps() <= 0 && spec.fraction(station.state().getControl(control.control())) != spec.fraction(before)) {
            // A smooth control comes to an end of its travel: a tick there, as its stop.
            float now = spec.fraction(station.state().getControl(control.control()));
            if (now <= 0.0F || now >= 1.0F) {
                Hands.feel(pose.hand(), HandFeel.TICK);
            }
        }
        flush(false);
    }

    @Override
    public void release() {
        flush(true);
    }

    @Override
    public void cancel() {
        flush(true);
    }

    private void flush(boolean force) {
        float value = station.state().getControl(control.control());
        long now = System.currentTimeMillis();
        if (value != sent && (force || now - lastSent >= SEND_INTERVAL_MS)) {
            lastSent = now;
            sent = value;
            station.perform(new StationAction.SetControl(control.control(), value));
        }
    }

    /** As the mouse sets a control: the state at once, the logic when {@code send}, a click at each notch of a knob, felt in {@code hand}. */
    private static void set(ClientStation station, NodeInstance node, ControlBinding control, ControlSpec spec, float value, boolean send,
            net.minecraft.world.InteractionHand hand) {
        float before = station.state().getControl(control.control());
        float sanitized = spec.sanitize(value);
        if (sanitized == before) {
            return;
        }
        if (send) {
            station.perform(new StationAction.SetControl(control.control(), sanitized));
        } else {
            station.state().setControl(control.control(), sanitized);
        }
        if (spec.steps() > 0 && control.type() == ControlBinding.Type.KNOB) {
            UiSounds.detent(node.id(), node.worldPosition(), spec.fraction(sanitized));
            if (hand != null) {
                Hands.feel(hand, HandFeel.TICK);
            }
        }
        station.onEvent(new SceneEvent.ControlMoved(control.control(), sanitized));
    }
}
