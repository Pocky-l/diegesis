package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Optional;

/**
 * A named small motion of the working hand, made of numbers: where the hand goes from what it reaches for, whether it circles
 * or bobs there, and the pose the body takes meanwhile. The same data plays for the player's own model and for everyone
 * watching.
 *
 * @param seconds   how long one play takes: the hand goes out to {@link #move} and comes back
 * @param hold      runs for as long as what started it lasts (a pour, a drag, a stroke) instead of once: the hand stays out
 *                  at {@link #move}
 * @param move      {@code [x, y, z]} pixels from the reach target to the gesture's far point, in the scene's own directions
 *                  ({@code y} up): {@code [0, -2.5, 0]} is a press down
 * @param circle    radius (pixels) of a level circle the hand draws round that point, once every {@link #period}; 0 for none
 * @param bob       how far (pixels) the hand goes up and down there, once every {@link #period}; 0 for none
 * @param period    seconds one circle or one bob takes
 * @param pose      a pose blended in while the gesture plays (a tilted head while pouring); empty for none
 * @param bothHands the other hand works beside the working one, mirrored about the target
 * @param pocket    the hand goes to the model's own hip, as into a pocket, and back to its work, instead of moving about what
 *                  it reaches for: a thing the player takes out of their inventory comes from there, one they put away goes
 *                  there. {@link #move}, {@link #circle} and {@link #bob} are not used
 */
public record PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
        boolean bothHands, boolean pocket) {
    public static final Codec<PlayerGesture> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.05F, 10.0F), "seconds", 0.35F).forGetter(PlayerGesture::seconds),
            StrictCodecs.optional(Codec.BOOL, "hold", false).forGetter(PlayerGesture::hold),
            StrictCodecs.optional(StrictCodecs.VEC3, "move", new Vector3f()).forGetter(gesture -> new Vector3f(gesture.move)),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "circle", 0.0F).forGetter(PlayerGesture::circle),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "bob", 0.0F).forGetter(PlayerGesture::bob),
            StrictCodecs.optional(Codec.floatRange(0.05F, 10.0F), "period", 0.8F).forGetter(PlayerGesture::period),
            StrictCodecs.optional(Codec.STRING, "pose").forGetter(PlayerGesture::pose),
            StrictCodecs.optional(Codec.BOOL, "both_hands", false).forGetter(PlayerGesture::bothHands),
            StrictCodecs.optional(Codec.BOOL, "pocket", false).forGetter(PlayerGesture::pocket)
    ).apply(instance, PlayerGesture::new));

    public PlayerGesture {
        move = new Vector3f(move);
    }

    /** A gesture about what the hand reaches for, as before {@code pocket} was there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, false);
    }

    /** One play of {@code seconds}: the hand goes to the model's hip, as into a pocket, and back to its work. */
    public static PlayerGesture pocket(float seconds) {
        return new PlayerGesture(seconds, false, new Vector3f(), 0.0F, 0.0F, 0.8F, Optional.empty(), false, true);
    }

    /** One play of {@code seconds}: the hand goes to {@code [x, y, z]} pixels from its target and back. */
    public static PlayerGesture once(float seconds, float x, float y, float z) {
        return new PlayerGesture(seconds, false, new Vector3f(x, y, z), 0.0F, 0.0F, 0.8F, Optional.empty(), false);
    }

    /** Held while the action lasts: the hand circles ({@code circle} pixels) and bobs ({@code bob} pixels) every {@code period}. */
    public static PlayerGesture held(float circle, float bob, float period) {
        return new PlayerGesture(0.35F, true, new Vector3f(), circle, bob, period, Optional.empty(), false);
    }

    /** This gesture with a pose blended in while it plays. */
    public PlayerGesture withPose(String name) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, Optional.of(name), bothHands, pocket);
    }

    /** This gesture with the other hand working beside the working one, or not. */
    public PlayerGesture withBothHands(boolean value) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, value, pocket);
    }

    /** This gesture with the hand kept at {@code [x, y, z]} pixels from its target. */
    public PlayerGesture withMove(float x, float y, float z) {
        return new PlayerGesture(seconds, hold, new Vector3f(x, y, z), circle, bob, period, pose, bothHands, pocket);
    }
}
