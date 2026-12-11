package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Locale;
import java.util.Optional;

/**
 * How the model's hand gets to what the player works on. The shoulder aims the arm at it; when that is not enough the torso
 * leans and turns, and what is still missing the arm makes up by stretching a little, softly, never snapping. The game's
 * player model has no elbow, and armour, sleeves and other mods' layers follow its straight arm: so the arm stays straight.
 *
 * @param arm        which hand works
 * @param minStretch the shortest the arm gets (1 is its own length) for things nearer than the arm is long
 * @param maxStretch the longest it gets for things out of reach; beyond that the hand points at them
 * @param lean       the most (degrees) the torso leans towards a thing out of reach
 * @param twist      the most (degrees) the torso turns towards a thing to the side
 * @param lift       how far (pixels) above the thing the hand stays, so it never goes into it
 * @param rise       the most (pixels) the whole model rises off the ground, as on tiptoe, for a thing too high for the arm or to
 *                   bring the arm down into a thing (a pot) from above instead of through its wall; 0: the feet stay down
 * @param stool      a stool stands under the risen model, as high as it is off the ground, so it stands on something instead
 *                   of hanging in the air
 * @param arc        the most (pixels) the hand lifts on its way to a thing some way off, so it comes down onto it instead of
 *                   sliding straight in; 0: the straight way
 * @param speed      how quickly the hand follows: 1 is the library's pace, 2 twice as quick
 * @param restRight  where the right hand rests while it does not work, {@code [x, y, z]} in scene pixels (a hand on the table's
 *                   edge); empty: the arm hangs as the idle pose says
 * @param restLeft   the same for the left hand
 * @param tool       how a tool the player works with is held in the fist
 * @param tiptoe     the most (pixels) it rises on tiptoe on one leg, other leg back, free arm out, for a thing the arm does not reach
 *                   standing; 0: no tiptoe
 * @param hop        with {@code tiptoe}: the most (pixels) more it hops at the gesture's touch
 * @param strain     with {@code tiptoe}: the reach reads as straining for the thing ({@link PlayerStrain}); empty: it rises and
 *                   hops at once
 */
public record PlayerReach(Arm arm, float minStretch, float maxStretch, float lean, float twist, float lift, float rise, boolean stool, float arc,
        float speed, Optional<Vector3fc> restRight, Optional<Vector3fc> restLeft, PlayerTool tool, float tiptoe, float hop,
        Optional<PlayerStrain> strain) {
    public static final PlayerReach DEFAULT = new PlayerReach(Arm.MAIN, 0.75F, 1.35F, 28.0F, 25.0F, 1.5F, 10.0F, true, 5.0F, 1.0F,
            Optional.empty(), Optional.empty(), PlayerTool.DEFAULT, 0.0F, 0.0F, Optional.empty());

    public static final Codec<PlayerReach> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Arm.CODEC, "arm", DEFAULT.arm).forGetter(PlayerReach::arm),
            StrictCodecs.optional(Codec.floatRange(0.4F, 1.0F), "min_stretch", DEFAULT.minStretch).forGetter(PlayerReach::minStretch),
            StrictCodecs.optional(Codec.floatRange(1.0F, 3.0F), "max_stretch", DEFAULT.maxStretch).forGetter(PlayerReach::maxStretch),
            StrictCodecs.optional(Codec.floatRange(0.0F, 60.0F), "lean", DEFAULT.lean).forGetter(PlayerReach::lean),
            StrictCodecs.optional(Codec.floatRange(0.0F, 60.0F), "twist", DEFAULT.twist).forGetter(PlayerReach::twist),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "lift", DEFAULT.lift).forGetter(PlayerReach::lift),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "rise", DEFAULT.rise).forGetter(PlayerReach::rise),
            StrictCodecs.optional(Codec.BOOL, "stool", DEFAULT.stool).forGetter(PlayerReach::stool),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "arc", DEFAULT.arc).forGetter(PlayerReach::arc),
            StrictCodecs.optional(Codec.floatRange(0.1F, 10.0F), "speed", DEFAULT.speed).forGetter(PlayerReach::speed),
            StrictCodecs.optional(StrictCodecs.VEC3, "rest_right").forGetter(reach -> reach.restRight.map(Vector3f::new)),
            StrictCodecs.optional(StrictCodecs.VEC3, "rest_left").forGetter(reach -> reach.restLeft.map(Vector3f::new)),
            StrictCodecs.optional(PlayerTool.CODEC, "tool", DEFAULT.tool).forGetter(PlayerReach::tool),
            StrictCodecs.optional(Codec.floatRange(0.0F, 4.0F), "tiptoe", DEFAULT.tiptoe).forGetter(PlayerReach::tiptoe),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "hop", DEFAULT.hop).forGetter(PlayerReach::hop),
            StrictCodecs.optional(PlayerStrain.CODEC, "strain").forGetter(PlayerReach::strain)
    ).apply(instance, (arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoe, hop,
            strain) -> new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed,
                    restRight.map(point -> (Vector3fc) point), restLeft.map(point -> (Vector3fc) point), tool, tiptoe, hop, strain)));

    /** A reach on tiptoe that rises and hops at once, as before {@code strain} was there. */
    public PlayerReach(Arm arm, float minStretch, float maxStretch, float lean, float twist, float lift, float rise, boolean stool, float arc,
            float speed, Optional<Vector3fc> restRight, Optional<Vector3fc> restLeft, PlayerTool tool, float tiptoe, float hop) {
        this(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoe, hop, Optional.empty());
    }

    /** A reach that rises flat-footed, as before {@code tiptoe} and {@code hop} were there. */
    public PlayerReach(Arm arm, float minStretch, float maxStretch, float lean, float twist, float lift, float rise, boolean stool, float arc,
            float speed, Optional<Vector3fc> restRight, Optional<Vector3fc> restLeft, PlayerTool tool) {
        this(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, DEFAULT.tiptoe, DEFAULT.hop);
    }

    /** A reach that holds tools the library's way, as before {@code tool} was there. */
    public PlayerReach(Arm arm, float minStretch, float maxStretch, float lean, float twist, float lift, float rise, boolean stool, float arc,
            float speed, Optional<Vector3fc> restRight, Optional<Vector3fc> restLeft) {
        this(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, PlayerTool.DEFAULT);
    }

    /** This reach holding tools as {@code value} says. */
    public PlayerReach withTool(PlayerTool value) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, value, tiptoe,
                hop, strain);
    }

    public PlayerReach {
        restRight = restRight.map(Vector3f::new);
        restLeft = restLeft.map(Vector3f::new);
    }

    /** This reach with another working hand. */
    public PlayerReach withArm(Arm value) {
        return new PlayerReach(value, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoe,
                hop, strain);
    }

    /** This reach with the arm's shortest and longest length, 1 being its own. */
    public PlayerReach withStretch(float min, float max) {
        return new PlayerReach(arm, min, max, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoe, hop, strain);
    }

    /** This reach with the most the torso leans and turns, degrees. */
    public PlayerReach withTorso(float leanDegrees, float twistDegrees) {
        return new PlayerReach(arm, minStretch, maxStretch, leanDegrees, twistDegrees, lift, rise, stool, arc, speed, restRight, restLeft, tool,
                tiptoe, hop, strain);
    }

    /** This reach with the hand kept {@code liftPixels} above its target and following {@code pace} times as quickly. */
    public PlayerReach withHand(float liftPixels, float pace) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, liftPixels, rise, stool, arc, pace, restRight, restLeft, tool, tiptoe,
                hop, strain);
    }

    /**
     * This reach with the most (pixels) the model rises off the ground for a thing too high or walled in, and the most the hand
     * lifts on its way to a thing.
     */
    public PlayerReach withRise(float risePixels, float arcPixels) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, risePixels, stool, arcPixels, speed, restRight, restLeft, tool,
                tiptoe, hop, strain);
    }

    /** This reach with or without the stool under a risen model. */
    public PlayerReach withStool(boolean value) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, value, arc, speed, restRight, restLeft, tool, tiptoe,
                hop, strain);
    }

    /**
     * This reach on tiptoe on one leg for a thing up to {@code tiptoePixels} too high, and with a hop at the gesture's touch of up
     * to {@code hopPixels} more; the stool only for more than both.
     */
    public PlayerReach withTiptoe(float tiptoePixels, float hopPixels) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoePixels,
                hopPixels, strain);
    }

    /** This reach with the places (scene pixels) the hands rest at while they do not work; null leaves a hand hanging. */
    public PlayerReach withRest(Vector3fc right, Vector3fc left) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, Optional.ofNullable(right),
                Optional.ofNullable(left), tool, tiptoe, hop, strain);
    }

    /** This reach straining for a thing out of reach standing ({@link PlayerStrain}); null: rising and hopping at once. */
    public PlayerReach withStrain(PlayerStrain value) {
        return new PlayerReach(arm, minStretch, maxStretch, lean, twist, lift, rise, stool, arc, speed, restRight, restLeft, tool, tiptoe, hop,
                Optional.ofNullable(value));
    }

    /** Which hand works at the station. */
    public enum Arm implements StringRepresentable {
        /** The player's main hand, as set in the game's options. */
        MAIN,
        /** The other one. */
        OFF,
        RIGHT,
        LEFT;

        public static final Codec<Arm> CODEC = StringRepresentable.fromEnum(Arm::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
