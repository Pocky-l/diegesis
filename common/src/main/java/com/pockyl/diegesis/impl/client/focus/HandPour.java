package com.pockyl.diegesis.impl.client.focus;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.TankBinding;
import com.pockyl.diegesis.api.state.TankContents;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.liquid.LiquidVolume;

/**
 * A vessel with a spout carried in a tracked hand pours by the tilt of the hand: once the liquid stands over its spout it
 * runs, the more the further it is tipped, into the tank under the spout that takes it (within the tank's width plus the
 * vessel's {@code pour_range}). Over no such tank nothing runs. The same pour actions, events, stream and sounds as the
 * mouse's pouring ({@code FocusInput.NodeGrab}), which tips the vessel for the player; here the hand tips it.
 */
public final class HandPour {
    /** Seconds between two pours sent to the logic, as the mouse's. */
    private static final float POUR_STEP = 0.1F;
    /** How far over a tank's opening the spout may be and still pour into it, pixels. */
    private static final float ABOVE = 12.0F;

    private final ClientStation station;
    private final NodeInstance held;
    private final NodeInstance source;
    private NodeInstance target;
    private boolean running;
    private float clock;
    private float debt;
    private float soundClock;

    private HandPour(ClientStation station, NodeInstance held, NodeInstance source) {
        this.station = station;
        this.held = held;
        this.source = source;
    }

    /** The pouring of the node taken by a hand, or null when it has no spout to pour through. */
    public static HandPour of(ClientStation station, NodeInstance held) {
        NodeInstance source = held.pourer();
        return source == null ? null : new HandPour(station, held, source);
    }

    /** Every frame, with the vessel where the hand has it: how strongly it runs now, 0 to 1. */
    public float step(float dt) {
        TankBinding from = source.definition().tank().get();
        float head = liquidOverSpout(from);
        Vector3f spout = source.matrix().transformPosition(new Vector3f(from.spout().get()));
        NodeInstance under = head > 0.0F ? findUnder(from, spout) : null;
        if (under != target) {
            stop();
            target = under;
        }
        float flow = under == null ? 0.0F : Math.min(1.0F, head / headScale(from));
        boolean now = flow > 0.0F;
        if (now != running) {
            running = now;
            station.onEvent(new SceneEvent.Pour(source.id(), target.id(), now));
        }
        if (!now) {
            return 0.0F;
        }
        station.pourStreams().feed(source, target, flow);
        TankBinding to = target.definition().tank().get();
        TankSpec fromSpec = station.type().schema().tanks().get(from.tank());
        TankSpec toSpec = station.type().schema().tanks().get(to.tank());
        if (fromSpec != null && toSpec != null) {
            debt += Math.min(fromSpec.pourRate(), toSpec.pourRate()) * flow * dt;
            clock += dt;
            if (clock >= POUR_STEP) {
                clock -= POUR_STEP;
                int amount = (int) debt;
                if (amount > 0) {
                    debt -= amount;
                    station.perform(new StationAction.Pour(from.tank(), to.tank(), amount));
                }
            }
        }
        soundClock -= dt;
        if (soundClock <= 0.0F) {
            soundClock = 0.45F;
            UiSounds.pour(source.id(), target.worldPosition(), flow, target.liquid() == null ? 0.0F : target.liquid().fraction());
        }
        return flow;
    }

    /** Stops the running: the hand let go, or the spout left the tank. */
    public void stop() {
        if (running && target != null) {
            station.onEvent(new SceneEvent.Pour(source.id(), target.id(), false));
        }
        running = false;
        debt = 0.0F;
        clock = 0.0F;
    }

    /** The tank under the spout that takes what the vessel holds and has room: the nearest such, or null. */
    private NodeInstance findUnder(TankBinding from, Vector3fc spout) {
        TankContents contents = station.state().getTank(from.tank());
        NodeInstance best = null;
        float bestDistance = Float.MAX_VALUE;
        for (NodeInstance other : station.scene().nodes()) {
            if (other.definition().tank().isEmpty() || !other.isVisible() || isPartOfHeld(other)) {
                continue;
            }
            TankBinding to = other.definition().tank().get();
            TankSpec spec = station.type().schema().tanks().get(to.tank());
            if (spec == null || to.tank().equals(from.tank()) || contents.isEmpty()
                    || station.state().getTank(to.tank()).amount() >= spec.capacity()
                    || !contents.portions().stream().allMatch(portion -> spec.accepts().test(portion.liquid()))) {
                continue;
            }
            float[] box = CarryContacts.bounds(other, to.inner());
            float x = (box[0] + box[3]) / 2.0F;
            float z = (box[2] + box[5]) / 2.0F;
            float radius = Math.max(box[3] - box[0], box[5] - box[2]) / 2.0F + from.pourRange();
            float aside = (float) Math.hypot(spout.x() - x, spout.z() - z);
            if (aside > radius || spout.y() < box[1] || spout.y() > box[4] + ABOVE) {
                continue;
            }
            if (aside < bestDistance) {
                bestDistance = aside;
                best = other;
            }
        }
        return best;
    }

    private boolean isPartOfHeld(NodeInstance other) {
        for (NodeInstance at = other; at != null; at = at.parent()) {
            if (at == held) {
                return true;
            }
        }
        return false;
    }

    /** How far the liquid stands over the spout as the vessel is turned now, in its pixels; below 0 it does not reach it. */
    private float liquidOverSpout(TankBinding from) {
        Box inner = from.inner();
        TankSpec spec = station.type().schema().tanks().get(from.tank());
        if (spec == null || spec.capacity() <= 0) {
            return -1.0F;
        }
        float cx = (inner.from().x() + inner.to().x()) / 2.0F;
        float cy = (inner.from().y() + inner.to().y()) / 2.0F;
        float cz = (inner.from().z() + inner.to().z()) / 2.0F;
        Vector3f up = source.matrix().invert(new Matrix4f()).transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
        float fill = Math.min(1.0F, (float) station.state().getTank(from.tank()).amount() / spec.capacity());
        if (fill <= 0.0F) {
            return -1.0F;
        }
        float level = LiquidVolume.level((inner.to().x() - inner.from().x()) / 2.0F, (inner.to().y() - inner.from().y()) / 2.0F,
                (inner.to().z() - inner.from().z()) / 2.0F, up.x, up.y, up.z, fill);
        Vector3fc spout = from.spout().get();
        return level - up.dot(spout.x() - cx, spout.y() - cy, spout.z() - cz);
    }

    /** The height of liquid over the spout that means full flow: more for a big vessel. */
    private static float headScale(TankBinding from) {
        return Math.max(0.8F, (from.inner().to().y() - from.inner().from().y()) * 0.12F);
    }
}
