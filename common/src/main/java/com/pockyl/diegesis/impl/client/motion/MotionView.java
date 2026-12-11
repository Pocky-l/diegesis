package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What the frame is seen from, and how the world's picture and the hand's meet: the game draws the hands with a field of view of
 * their own, so a hand at a thing in the world is a matter of the picture. Points of view: right, up, forward, in blocks.
 */
final class MotionView {
    /** The field of view the game draws the hands with. */
    private static final double HAND_TAN = Math.tan(Math.toRadians(35.0));

    private final Vec3 eye;
    private final Vec3 left;
    private final Vec3 up;
    private final Vec3 look;
    private final Quaternionf turn;
    /** How much farther from the middle a point stands in the hand's space than in the world's, seen at the same place. */
    private final float ratio;

    MotionView(Camera camera, double fov) {
        eye = camera.getPosition();
        left = new Vec3(camera.getLeftVector());
        up = new Vec3(camera.getUpVector());
        look = new Vec3(camera.getLookVector());
        turn = new Quaternionf(camera.rotation()).rotateY((float) Math.PI);
        ratio = (float) (HAND_TAN / Math.tan(Math.toRadians(Math.max(10.0, Math.min(fov, 160.0)) * 0.5)));
    }

    Vec3 eye() {
        return eye;
    }

    /** Axes to the right, up and to the eye. */
    Quaternionf turn() {
        return new Quaternionf(turn);
    }

    Vector3f toView(Vec3 world) {
        Vec3 from = world.subtract(eye);
        return new Vector3f((float) -from.dot(left), (float) from.dot(up), (float) from.dot(look));
    }

    /** Where a point of the hand's picture is in the world, seen at the same place and as far. */
    Vec3 fromHand(Vector3f hand) {
        return eye.add(left.scale(-hand.x / ratio)).add(up.scale(hand.y / ratio)).add(look.scale(hand.z));
    }

    /** Where a hand {@code depth} blocks away covers a point of the view; never farther to the side than an arm goes. */
    Vector3f toHand(Vector3f view, float depth) {
        float z = Math.max(view.z, 0.2F);
        float x = clamp(view.x / z, 0.9F);
        float y = clamp(view.y / z, 0.7F);
        return new Vector3f(x * depth * ratio, y * depth * ratio, depth);
    }

    private static float clamp(float value, float most) {
        return Math.max(-most, Math.min(value, most));
    }
}
