package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * A held station's scene on the hand that holds its item ({@code "on_hand"} in the file), while the player's hands are tracked
 * (standing VR): it lies in that hand and turns with it, the other hand works it, and the player may walk about. Without this
 * the scene hangs in the air where it was opened. Seated VR and play without VR never look at it.
 *
 * <p>The hand's own space: a unit is a block to the player (the VR mod's world scale is put on top by the library), the hand
 * points along -Z, its back is up (+Y). Without a turn the scene's front (its -Z side) goes the way the hand points.
 *
 * @param at   the station point (pixels) that lies in the palm
 * @param turn the scene's turn against the hand
 * @param size how big the scene is drawn: 1 is 16 pixels to a block
 * @param ease seconds the scene takes to follow the hand: 0 is rigid as a rod in the fist, about 0.1 keeps a book steady
 *             enough to read. Measured in the player's room, so walking and turning with the stick leave nothing behind
 */
public record OnHand(Vector3fc at, Quaternionfc turn, float size, float ease) {
    /** The middle of the cell in the palm, unturned, at its own size, rigid. */
    public static final OnHand DEFAULT = new OnHand(new Vector3f(8.0F, 8.0F, 8.0F), new Quaternionf(), 1.0F, 0.0F);

    public static final Codec<OnHand> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(StrictCodecs.VEC3, "at", new Vector3f(DEFAULT.at)).forGetter(o -> new Vector3f(o.at)),
            StrictCodecs.optional(StrictCodecs.VEC3, "rotation", new Vector3f()).forGetter(OnHand::degrees),
            StrictCodecs.optional(Codec.floatRange(0.01F, 16.0F), "size", DEFAULT.size).forGetter(OnHand::size),
            StrictCodecs.optional(Codec.floatRange(0.0F, 2.0F), "ease", DEFAULT.ease).forGetter(OnHand::ease)
    ).apply(instance, (at, rotation, size, ease) -> new OnHand(at, Transform.toQuaternion(rotation, new Quaternionf()), size, ease)));

    public OnHand {
        at = new Vector3f(at);
        turn = new Quaternionf(turn).normalize();
    }

    /** Euler degrees as a node's {@code rotation} (yaw, then pitch, then roll). */
    public static OnHand of(Vector3fc at, Vector3fc rotation, float size, float ease) {
        return new OnHand(at, Transform.toQuaternion(rotation, new Quaternionf()), size, ease);
    }

    /**
     * Station pixels to the hand's space: what the library puts between the hand and the scene. A {@link
     * com.pockyl.diegesis.api.client.HandLook} that draws the same thing in the hand by this very matrix
     * ({@code pose.mulPoseMatrix(onHand.matrix())}, then the thing in station pixels) sees nothing jump when the scene opens.
     */
    public Matrix4f matrix() {
        return new Matrix4f().rotation(turn).scale(size / 16.0F).translate(-at.x(), -at.y(), -at.z());
    }

    private Vector3f degrees() {
        Vector3f angles = turn.getEulerAnglesYXZ(new Vector3f());
        return angles.mul((float) (180.0 / Math.PI));
    }
}
