package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.scene.OnHand;

/**
 * Where a held station's scene is while it rides on the tracked hand that holds its item ({@code on_hand}): at the hand as it is
 * drawn, turned any way with it. Settled once a frame, so both eyes see the scene at one place, and once more as the hands' tick
 * begins, so that both hands are looked at in one moment.
 */
public final class HandRide {
    /** The point of the world the matrix is measured from (doubles: the player may walk far from the station's key). */
    private Vec3 origin = Vec3.ZERO;
    /** Station pixels to blocks from {@link #origin}, turned to the world. */
    private final Matrix4f matrix = new Matrix4f();
    /** The palm and its turn in the player's room as the scene follows them; null until the first settling. */
    private Vector3f palm;
    private final Quaternionf turn = new Quaternionf();
    private float pixel = 1.0F / 16.0F;

    /**
     * Puts the scene on the hand.
     *
     * @param at       the palm in the world, as it is drawn
     * @param rotation the hand's turn in the world
     * @param room     the player's room: easing goes on in it, so that a scene is not left behind by a walking player
     * @param scale    how many times bigger than the world the player is
     * @param seconds  since the last settling; 0 leaves an eased scene where it was in the room
     */
    public void settle(Vec3 at, Quaternionfc rotation, Room room, OnHand option, float scale, float seconds) {
        Quaternionf toRoom = new Quaternionf(room.turn()).invert();
        Vec3 from = at.subtract(room.origin());
        Vector3f target = toRoom.transform(new Vector3f((float) from.x, (float) from.y, (float) from.z));
        Quaternionf targetTurn = new Quaternionf(toRoom).mul(rotation);
        if (palm == null) {
            palm = target;
            turn.set(targetTurn);
        } else {
            float share = option.ease() <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-Math.max(0.0F, seconds) / option.ease());
            palm.lerp(target, share);
            turn.slerp(targetTurn, share).normalize();
        }
        Vector3f shown = room.turn().transform(new Vector3f(palm));
        origin = room.origin().add(shown.x, shown.y, shown.z);
        matrix.rotation(new Quaternionf(room.turn()).mul(turn)).scale(scale).mul(option.matrix());
        pixel = scale * option.size() / 16.0F;
    }

    /** Station pixels to blocks from the corner of {@code key}. */
    public Matrix4f stationToKey(BlockPos key, Matrix4f dest) {
        return dest.translation((float) (origin.x - key.getX()), (float) (origin.y - key.getY()), (float) (origin.z - key.getZ()))
                .mul(matrix);
    }

    /** A hand's turn in the world as a station sees it whose space {@code toWorld} brings to the world, turned and sized any way. */
    public static Quaternionf turnIn(Matrix4f toWorld, Quaternionfc hand) {
        // Unnormalized: the matrix is scaled to pixels, and JOML's getNormalizedRotation reads a wrong turn out of a scaled one.
        return toWorld.getUnnormalizedRotation(new Quaternionf()).invert().mul(hand);
    }

    /** The palm the scene lies in, in the world. */
    public Vec3 origin() {
        return origin;
    }

    /** How big a station pixel is in the world, in blocks. */
    public float pixel() {
        return pixel;
    }

    /**
     * The player's room in the world.
     *
     * @param origin where its middle is
     * @param turn   how it is turned in the world (the player's snap or smooth turns)
     */
    public record Room(Vec3 origin, Quaternionfc turn) {
    }
}
