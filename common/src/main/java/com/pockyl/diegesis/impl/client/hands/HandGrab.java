package com.pockyl.diegesis.impl.client.hands;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Grabbable;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.CarryContacts;
import com.pockyl.diegesis.impl.client.focus.HandPour;
import com.pockyl.diegesis.impl.client.focus.UiSounds;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;

/**
 * A grabbable node in a closed tracked hand. It stays in the hand as it was taken (no jump to a grip point) and turns
 * with the hand. The station hears what it hears from the mouse: {@link SceneEvent.Grab} and {@link SceneEvent.Release}
 * with the node under it, and on the way what the node touches, goes under and is shaken by ({@link CarryContacts}).
 */
final class HandGrab implements HandHold {
    /** How far under a let-go node another node still counts as what it was put on, in station pixels. */
    private static final float UNDER = 10.0F;
    /** Two frames nearer than this (seconds) are the two eyes of one. */
    private static final float MIN_STEP = 0.004F;

    private final ClientStation station;
    private final NodeInstance node;
    private final Grabbable grabbable;
    /** From the palm to the node's origin as it was taken, in station space, before the hand's turn since then. */
    private final Vector3f offset;
    /** The hand's turn as it took the node, in station space, inverted; with the node's turn then, when it was passed over. */
    private final Quaternionf turnBefore;
    private final Matrix4f toStation = new Matrix4f();
    private final Quaternionf turn = new Quaternionf();
    private final Vector3f place = new Vector3f();
    private final CarryContacts contacts;
    /** A vessel with a spout pours by the hand's tilt; null for anything else. */
    private final HandPour pour;
    /** When the node last went with the hand, for the time between two frames; a frame drawn once per eye counts once. */
    private long followedAt;

    HandGrab(ClientStation station, NodeInstance node, Grabbable grabbable, HandPose pose) {
        this.station = station;
        this.node = node;
        this.grabbable = grabbable;
        Vector3f palm = Hands.palmAt(station, pose, toStation);
        Vector3f origin = new Vector3f(node.carryPosition());
        this.offset = origin.sub(palm, new Vector3f());
        this.turnBefore = stationTurn(pose).invert();
        this.contacts = new CarryContacts(station, node, grabbable);
        this.pour = HandPour.of(station, node);
        node.grabByHand(origin);
        UiSounds.grab(node.id(), node.worldPosition());
        station.onEvent(new SceneEvent.Grab(node.id()));
    }

    @Override
    public NodeInstance node() {
        return node;
    }

    ClientStation station() {
        return station;
    }

    /** Every frame: the node goes where the hand is and turns as the hand turned since it took it. */
    @Override
    public void follow(HandPose pose) {
        Vector3f palm = Hands.palmAt(station, pose, toStation);
        stationTurn(pose).mul(turnBefore, turn);
        node.carryTo(turn.transform(offset, place).add(palm));
        node.setHandTurn(turn);
        long now = System.nanoTime();
        float dt = followedAt == 0L ? 0.0F : Math.min((now - followedAt) / 1.0e9F, 0.1F);
        if (followedAt != 0L && dt < MIN_STEP) {
            return;
        }
        followedAt = now;
        contacts.step(dt);
        contacts.shake(place, dt);
        float flow = pour == null ? 0.0F : pour.step(dt);
        if (flow > 0.0F) {
            // The run is felt in the hand that tips it, the stronger the more runs.
            Hands.feel(pose.hand(), com.pockyl.diegesis.api.client.HandFeel.THICK, 0.3F + 0.5F * flow);
        }
    }

    /** Passed to the other hand: from now on the node turns and goes with that hand, from where and how it is now. */
    @Override
    public boolean retake(HandPose pose) {
        Vector3f palm = Hands.palmAt(station, pose, toStation);
        Quaternionf now = new Quaternionf(turn);
        // The node's origin from the new palm, in the frame the node is turned to now; the new hand's turn undone before it.
        now.transformInverse(new Vector3f(node.carryPosition()).sub(palm), offset);
        stationTurn(pose).invert(turnBefore).mul(now);
        return true;
    }

    @Override
    public boolean covers(NodeInstance other) {
        return isPartOfHeld(other);
    }

    /** The hand opened: the node goes back or stays as its scene says, and the station is told what it was let go over. */
    @Override
    public void release() {
        String target = target();
        contacts.end();
        if (pour != null) {
            pour.stop();
        }
        node.release(grabbable.stay());
        UiSounds.setDown(node.id(), node.worldPosition());
        station.onEvent(new SceneEvent.Release(node.id(), target));
    }

    /**
     * What the node is let go over: the thing under it. In a scene on the hand, turned any way, what it was brought to is as good:
     * the nearest thing at it, then what is under it in the world.
     */
    private String target() {
        SceneInstance scene = station.scene();
        if (scene == null) {
            return null;
        }
        if (station.isOnHand()) {
            NodeInstance nearest = null;
            float best = Hands.PRESS_REACH;
            for (NodeInstance other : scene.nodes()) {
                if (other.isEnabled() && other.isVisible() && other.definition().pickable() && !isPartOfHeld(other)) {
                    float distance = Hands.distance(other, new Vector3f(node.carryPosition()));
                    if (distance < best) {
                        best = distance;
                        nearest = other;
                    }
                }
            }
            if (nearest != null) {
                return nearest.id();
            }
        }
        SceneInstance.Hit under = scene.pick(new Vector3f(node.carryPosition()), Hands.down(station), other -> !isPartOfHeld(other));
        return under != null && under.distance() <= UNDER ? under.node().id() : null;
    }

    /** Dropped without a word to the station: the station shut, or the hand was lost. */
    @Override
    public void cancel() {
        contacts.end();
        if (pour != null) {
            pour.stop();
        }
        node.release(false);
    }

    private boolean isPartOfHeld(NodeInstance other) {
        for (NodeInstance at = other; at != null; at = at.parent()) {
            if (at == node) {
                return true;
            }
        }
        return false;
    }

    private Quaternionf stationTurn(HandPose pose) {
        return Hands.turnAt(station, pose);
    }
}
