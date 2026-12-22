package com.pockyl.diegesis.api.client;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * One tracked hand of the local player (VR) in the world, at a station or away from any ({@link WorldHands}). Experimental,
 * see {@link TrackedHand}.
 *
 * @param hand     which hand: the main hand is the one that uses the selected hotbar stack
 * @param position the palm, in world coordinates
 * @param rotation the hand's turn in the world; a hand at rest points along -Z, its back up
 * @param velocity blocks per tick, averaged over the last few ticks: how fast it strokes, what a thing let go of flies on with
 * @param closed   whether its grip is shut on something: a thing of a station, or what a {@link HandUse} took. A grip that
 *                 went to the game or the VR mod is not known here
 */
public record WorldHand(InteractionHand hand, Vec3 position, Quaternionfc rotation, Vec3 velocity, boolean closed) {
    /** The way the hand points, unit length, in the world. */
    public Vector3f direction() {
        return new Quaternionf(rotation).transform(new Vector3f(0.0F, 0.0F, -1.0F));
    }

    /**
     * The front end of the drawn hand, in world coordinates: the finger that touches things ({@link FingerTouch}). The drawn arm
     * is 0.1 x 0.1 of a metre thick and reaches 0.3 back from here, so with Vivecraft this is the controller's own place.
     */
    public Vec3 tip() {
        return position;
    }
}
