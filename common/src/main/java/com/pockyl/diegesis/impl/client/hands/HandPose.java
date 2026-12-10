package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * Where one tracked hand of the local player is, in the world.
 *
 * @param hand     which hand
 * @param position the palm, in world coordinates
 * @param rotation the hand's turn in the world; a hand at rest points along -Z, its back up
 * @param velocity blocks per tick, averaged over the last few ticks: what a thing let go of flies on with
 */
public record HandPose(InteractionHand hand, Vec3 position, Quaternionfc rotation, Vec3 velocity) {
    /** The way the hand points, unit length, in the world. */
    public Vector3f direction() {
        return new Quaternionf(rotation).transform(new Vector3f(0.0F, 0.0F, -1.0F));
    }
}
