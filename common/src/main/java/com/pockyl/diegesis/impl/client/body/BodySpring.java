package com.pockyl.diegesis.impl.client.body;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A spring towards a moving point that is a little short of fully damped: it sets off softly, arrives a touch past its goal and
 * settles, which reads as a living hand instead of a machine's. Frame-rate independent by small fixed steps.
 */
final class BodySpring {
    private static final float STEP = 1.0F / 240.0F;
    private final Vector3f value = new Vector3f();
    private final Vector3f velocity = new Vector3f();
    private boolean placed;

    void snap(Vector3fc to) {
        value.set(to);
        velocity.zero();
        placed = true;
    }

    boolean isPlaced() {
        return placed;
    }

    /**
     * Advances {@code dt} seconds towards {@code goal}.
     *
     * @param frequency how quick it is, in swings a second it would make undamped
     * @param damping   1 never overshoots; less goes a little past and comes back
     */
    Vector3fc update(Vector3fc goal, float dt, float frequency, float damping) {
        if (!placed) {
            snap(goal);
            return value;
        }
        float omega = (float) (2.0 * Math.PI) * frequency;
        float left = Math.min(dt, 0.1F);
        while (left > 0.0F) {
            float step = Math.min(left, STEP);
            left -= step;
            float ax = -omega * omega * (value.x - goal.x()) - 2.0F * damping * omega * velocity.x;
            float ay = -omega * omega * (value.y - goal.y()) - 2.0F * damping * omega * velocity.y;
            float az = -omega * omega * (value.z - goal.z()) - 2.0F * damping * omega * velocity.z;
            velocity.add(ax * step, ay * step, az * step);
            value.add(velocity.x * step, velocity.y * step, velocity.z * step);
        }
        return value;
    }

    Vector3fc value() {
        return value;
    }
}
