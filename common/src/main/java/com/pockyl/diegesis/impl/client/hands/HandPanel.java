package com.pockyl.diegesis.impl.client.hands;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

/**
 * A thing that hangs in the air to be read (a recipe book) in a closed tracked hand: taken where the hand is on it, it goes
 * and turns with the hand and stays in the air where the hand lets go. A grip let go at once where it shut was a tap, not a
 * carry: the thing is back where it was and the tap is a click where the hand is on its page.
 */
final class HandPanel implements HandHold {
    /** A grip let go within this long (nanoseconds), this near where it shut (station pixels) and this little turned was a tap. */
    private static final long TAP_NANOS = 300_000_000L;
    private static final float TAP_MOVE = 0.8F;
    private static final float TAP_TURN = (float) Math.toRadians(12.0);

    private final ClientStation station;
    private final NodeInstance node;
    private final Vector3f offset;
    private final Quaternionf turnBefore;
    private final Quaternionf lies;
    private final Vector3f placeBefore;
    private final Quaternionf standBefore;
    private final Vector3f palmBefore;
    private final long since = System.nanoTime();
    private final Matrix4f toStation = new Matrix4f();
    private final Quaternionf turn = new Quaternionf();
    private final Vector3f place = new Vector3f();
    private final Vector3f palm = new Vector3f();
    private final Quaternionf handTurn = new Quaternionf();

    HandPanel(ClientStation station, NodeInstance node, HandPose pose) {
        this.station = station;
        this.node = node;
        palm.set(Hands.palmAt(station, pose, toStation));
        palmBefore = new Vector3f(palm);
        Vector3f origin = new Vector3f(node.carryPosition());
        placeBefore = new Vector3f(origin);
        standBefore = node.standTurn();
        offset = origin.sub(palm, new Vector3f());
        handTurn.set(Hands.turnAt(station, pose));
        turnBefore = new Quaternionf(handTurn).invert();
        lies = node.handTurn();
        node.grabByHand(placeBefore);
    }

    @Override
    public NodeInstance node() {
        return node;
    }

    @Override
    public void follow(HandPose pose) {
        palm.set(Hands.palmAt(station, pose, toStation));
        handTurn.set(Hands.turnAt(station, pose));
        handTurn.mul(turnBefore, turn);
        node.carryTo(turn.transform(offset, place).add(palm));
        node.setHandTurn(turn.mul(lies));
    }

    @Override
    public void release() {
        if (isTap()) {
            node.standAt(placeBefore, standBefore, node.standSize());
            if (Hands.pressOn(node, palm) != null) {
                station.onEvent(new SceneEvent.Click(node.id(), 0));
            }
            return;
        }
        node.leaveAsIs();
        HandsSession.keep(station, node);
    }

    @Override
    public void cancel() {
        node.leaveAsIs();
    }

    /** Whether the grip was let go so soon and so near where it shut that it meant a click. */
    private boolean isTap() {
        if (System.nanoTime() - since > TAP_NANOS || palm.distance(palmBefore) > TAP_MOVE) {
            return false;
        }
        Quaternionf moved = new Quaternionf(handTurn).mul(turnBefore);
        return 2.0F * (float) Math.acos(Math.min(1.0F, Math.abs(moved.w))) <= TAP_TURN;
    }
}
