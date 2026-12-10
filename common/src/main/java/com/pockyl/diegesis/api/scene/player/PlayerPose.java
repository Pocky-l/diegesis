package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Optional;

/**
 * A named stance of the player's model at a station: plain numbers, no code. Angles are degrees, written for a right-handed
 * player; a left-handed one gets the mirror image. A pose only says how the model holds itself: the reach to what the player
 * works on is solved on top of it, so a hand that reaches ignores its arm's angles here.
 *
 * @param head     {@code [nod, turn, tilt]} added to the head's look: nodding down, turning to the right, tilting to the right
 *                 shoulder
 * @param body     {@code [lean, twist, tilt]} of the torso about the hips: leaning forward, turning to the right, tilting right
 * @param rightArm {@code [raise, out, twist]} of the right arm while it does not reach: raised forward (90 points ahead, 180
 *                 up), spread away from the body, turned about itself; empty leaves the arm as the game holds it
 * @param leftArm  the same for the left arm
 * @param rightLeg {@code [raise, out, twist]} of the right leg, added to the game's own
 * @param leftLeg  the same for the left leg
 * @param offset   {@code [x, y, z]} pixels the whole model is moved by: to its right, up, forward
 */
public record PlayerPose(Vector3fc head, Vector3fc body, Optional<Vector3fc> rightArm, Optional<Vector3fc> leftArm, Vector3fc rightLeg,
        Vector3fc leftLeg, Vector3fc offset) {
    private static final Vector3fc ZERO = new Vector3f();
    /** The game's own stance: nothing added. */
    public static final PlayerPose STAND = new PlayerPose(ZERO, ZERO, Optional.empty(), Optional.empty(), ZERO, ZERO, ZERO);

    public static final Codec<PlayerPose> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(StrictCodecs.VEC3, "head", new Vector3f()).forGetter(pose -> new Vector3f(pose.head)),
            StrictCodecs.optional(StrictCodecs.VEC3, "body", new Vector3f()).forGetter(pose -> new Vector3f(pose.body)),
            StrictCodecs.optional(StrictCodecs.VEC3, "right_arm").forGetter(pose -> pose.rightArm.map(Vector3f::new)),
            StrictCodecs.optional(StrictCodecs.VEC3, "left_arm").forGetter(pose -> pose.leftArm.map(Vector3f::new)),
            StrictCodecs.optional(StrictCodecs.VEC3, "right_leg", new Vector3f()).forGetter(pose -> new Vector3f(pose.rightLeg)),
            StrictCodecs.optional(StrictCodecs.VEC3, "left_leg", new Vector3f()).forGetter(pose -> new Vector3f(pose.leftLeg)),
            StrictCodecs.optional(StrictCodecs.VEC3, "offset", new Vector3f()).forGetter(pose -> new Vector3f(pose.offset))
    ).apply(instance, (head, body, rightArm, leftArm, rightLeg, leftLeg, offset) -> new PlayerPose(head, body,
            rightArm.map(arm -> (Vector3fc) arm), leftArm.map(arm -> (Vector3fc) arm), rightLeg, leftLeg, offset)));

    public PlayerPose {
        head = new Vector3f(head);
        body = new Vector3f(body);
        rightArm = rightArm.map(Vector3f::new);
        leftArm = leftArm.map(Vector3f::new);
        rightLeg = new Vector3f(rightLeg);
        leftLeg = new Vector3f(leftLeg);
        offset = new Vector3f(offset);
    }

    /** Starts from the game's own stance, for scenes built in code. */
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final Vector3f head = new Vector3f();
        private final Vector3f body = new Vector3f();
        private Vector3f rightArm;
        private Vector3f leftArm;
        private final Vector3f rightLeg = new Vector3f();
        private final Vector3f leftLeg = new Vector3f();
        private final Vector3f offset = new Vector3f();

        private Builder() {
        }

        /** Degrees added to the head's look: nodding down, turning right, tilting right. */
        public Builder head(float nod, float turn, float tilt) {
            head.set(nod, turn, tilt);
            return this;
        }

        /** Degrees of the torso about the hips: leaning forward, turning right, tilting right. */
        public Builder body(float lean, float twist, float tilt) {
            body.set(lean, twist, tilt);
            return this;
        }

        /** Degrees of the right arm while it does not reach: raised forward, spread out, turned about itself. */
        public Builder rightArm(float raise, float out, float twist) {
            rightArm = new Vector3f(raise, out, twist);
            return this;
        }

        public Builder leftArm(float raise, float out, float twist) {
            leftArm = new Vector3f(raise, out, twist);
            return this;
        }

        public Builder rightLeg(float raise, float out, float twist) {
            rightLeg.set(raise, out, twist);
            return this;
        }

        public Builder leftLeg(float raise, float out, float twist) {
            leftLeg.set(raise, out, twist);
            return this;
        }

        /** Pixels the whole model is moved by: to its right, up, forward. */
        public Builder offset(float x, float y, float z) {
            offset.set(x, y, z);
            return this;
        }

        public PlayerPose build() {
            return new PlayerPose(head, body, Optional.ofNullable(rightArm), Optional.ofNullable(leftArm), rightLeg, leftLeg, offset);
        }
    }
}
