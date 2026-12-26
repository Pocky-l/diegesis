package com.pockyl.diegesis.impl.client.focus;

import com.pockyl.diegesis.impl.Clamp;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The camera swung round what it looks at. Free of anything only a client has. */
public final class CameraSwing {
    /** Nearer than this to the target the camera has no side to be swung from. */
    private static final float LEAST_DISTANCE = 1.0E-4F;

    private CameraSwing() {
    }

    /** Degrees {@code position} looks down on {@code target} from. */
    public static float elevation(Vector3fc position, Vector3fc target) {
        float distance = position.distance(target);
        return distance < LEAST_DISTANCE ? 0.0F
                : (float) Math.toDegrees(Math.asin(Clamp.clamp((position.y() - target.y()) / distance, -1.0F, 1.0F)));
    }

    /**
     * Moves {@code position} round {@code target}.
     *
     * @param yaw     degrees to the camera's right
     * @param pitch   degrees up over the target; where it ends is kept within {@code lowest} and {@code highest}
     * @param far     how far from the target, 1 being as far as it is
     */
    public static void swing(Vector3f position, Vector3fc target, float yaw, float pitch, float far, float lowest, float highest) {
        float distance = position.distance(target);
        if (distance < LEAST_DISTANCE) {
            return;
        }
        double round = Math.atan2(position.x - target.x(), position.z - target.z()) + Math.toRadians(yaw);
        double over = Math.toRadians(Clamp.clamp(elevation(position, target) + pitch, lowest, highest));
        float away = distance * far;
        position.set(target.x() + (float) (Math.sin(round) * Math.cos(over)) * away, target.y() + (float) Math.sin(over) * away,
                target.z() + (float) (Math.cos(round) * Math.cos(over)) * away);
    }

    /** How far {@code at} lies from the middle of a window {@code size} wide, -1 at its left or upper edge to 1 at the other. */
    public static float share(double at, double size) {
        return size <= 0.0 ? 0.0F : (float) Clamp.clamp(2.0 * at / size - 1.0, -1.0, 1.0);
    }
}
