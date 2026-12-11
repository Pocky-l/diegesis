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
 * @param touch     the share of the gesture (0 to 1) at which a piece of work given by code ({@code DiegesisClient.queueWork})
 *                  is done: the hand lets go of what it carried there
 */
public record PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
        boolean bothHands, boolean pocket, float touch, int beats, Optional<String> beatPose, float stroll, Optional<String> then,
        float rest, float ease, java.util.List<PlayerKey> keys) {
    /** Where in a gesture the work is done when the scene does not say. */
    public static final float TOUCH = 0.5F;
    /** The sixteen fields a record codec can take, read into a gesture without keys; {@link #CODEC} adds the keys. */
    private static final com.mojang.serialization.MapCodec<PlayerGesture> FIELDS = com.mojang.serialization.codecs.RecordCodecBuilder.<PlayerGesture>mapCodec(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.05F, 10.0F), "seconds", 0.35F).forGetter(PlayerGesture::seconds),
            StrictCodecs.optional(Codec.BOOL, "hold", false).forGetter(PlayerGesture::hold),
            StrictCodecs.optional(StrictCodecs.VEC3, "move", new Vector3f()).forGetter(gesture -> new Vector3f(gesture.move)),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "circle", 0.0F).forGetter(PlayerGesture::circle),
            StrictCodecs.optional(Codec.floatRange(0.0F, 16.0F), "bob", 0.0F).forGetter(PlayerGesture::bob),
            StrictCodecs.optional(Codec.floatRange(0.05F, 10.0F), "period", 0.8F).forGetter(PlayerGesture::period),
            StrictCodecs.optional(Codec.STRING, "pose").forGetter(PlayerGesture::pose),
            StrictCodecs.optional(Codec.BOOL, "both_hands", false).forGetter(PlayerGesture::bothHands),
            StrictCodecs.optional(Codec.BOOL, "pocket", false).forGetter(PlayerGesture::pocket),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "touch", TOUCH).forGetter(PlayerGesture::touch),
            StrictCodecs.optional(Codec.intRange(0, 32), "beats", 0).forGetter(PlayerGesture::beats),
            StrictCodecs.optional(Codec.STRING, "beat_pose").forGetter(PlayerGesture::beatPose),
            StrictCodecs.optional(Codec.floatRange(0.0F, 150.0F), "stroll", 0.0F).forGetter(PlayerGesture::stroll),
            StrictCodecs.optional(Codec.STRING, "then").forGetter(PlayerGesture::then),
            StrictCodecs.optional(Codec.floatRange(-1.0F, 60.0F), "rest", -1.0F).forGetter(PlayerGesture::rest),
            StrictCodecs.optional(Codec.floatRange(0.0F, 5.0F), "ease", 0.0F).forGetter(PlayerGesture::ease)
    ).apply(instance, PlayerGesture::new));
    public static final Codec<PlayerGesture> CODEC = StrictCodecs.<PlayerGesture>record(instance -> instance.group(
            FIELDS.forGetter(gesture -> gesture),
            StrictCodecs.optional(PlayerKey.CODEC.listOf(), "keys", java.util.List.of()).forGetter(PlayerGesture::keys)
    ).apply(instance, PlayerGesture::withKeys));

    public PlayerGesture {
        move = new Vector3f(move);
        keys = keys.stream().sorted(java.util.Comparator.comparingDouble(PlayerKey::at)).toList();
    }

    /** A gesture without keys, as before {@code keys} were there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket, float touch, int beats, Optional<String> beatPose, float stroll, Optional<String> then,
            float rest, float ease) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll, then, rest, ease,
                java.util.List.of());
    }

    /**
     * This gesture played as {@code keys} ({@link PlayerKey}): the body and the hand go from key to key over its {@code seconds},
     * from the stance at the start and back to it at the end; {@code move}, {@code pose}, {@code beats} and {@code ease} are
     * then not used. An empty list: as before.
     */
    public PlayerGesture withKeys(java.util.List<PlayerKey> keys) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll, then,
                rest, ease, keys);
    }

    /** A gesture with the library's way in and out, as before {@code ease} was there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket, float touch, int beats, Optional<String> beatPose, float stroll, Optional<String> then,
            float rest) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll, then, rest, 0.0F);
    }

    /** A gesture alone, followed by nothing, as before {@code then} and {@code rest} were there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket, float touch, int beats, Optional<String> beatPose, float stroll) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll, Optional.empty(), -1.0F);
    }

    /** A gesture played where the model stands, as before {@code stroll} was there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket, float touch, int beats, Optional<String> beatPose) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, 0.0F, Optional.empty(), -1.0F);
    }

    /** A gesture without beats, as before {@code beats} were there. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket, float touch) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, 0, Optional.empty(), 0.0F);
    }

    /** A gesture as before {@code touch} was there: work given by code is done half way. */
    public PlayerGesture(float seconds, boolean hold, Vector3fc move, float circle, float bob, float period, Optional<String> pose,
            boolean bothHands, boolean pocket) {
        this(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, TOUCH);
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

    /** This gesture with work given by code done at {@code share} of it. */
    public PlayerGesture withTouch(float share) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, share, beats, beatPose, stroll, then, rest, ease, keys);
    }

    /** This gesture with a pose blended in while it plays. */
    public PlayerGesture withPose(String name) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, Optional.of(name), bothHands, pocket, touch, beats, beatPose,
                stroll, then, rest, ease, keys);
    }

    /** This gesture with the other hand working beside the working one, or not. */
    public PlayerGesture withBothHands(boolean value) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, value, pocket, touch, beats, beatPose, stroll, then, rest, ease, keys);
    }

    /** This gesture with the pose {@code beatPose} coming and going {@code count} times over its own pose while it plays. */
    public PlayerGesture withBeats(int count, String beatPose) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, count, Optional.of(beatPose),
                stroll, then, rest, ease, keys);
    }

    /**
     * This gesture, played now and then while the model stands idle round a round station that it {@code walk.stays} at, first
     * strolls up to {@code degrees} round the station to a new place.
     */
    public PlayerGesture withStroll(float degrees) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, degrees, then, rest, ease, keys);
    }

    /**
     * This gesture followed at once by {@code next} (null: by nothing), and, played as an idle one, the next idle gesture
     * {@code restSeconds} after it ends (negative: when the library's own pace says).
     */
    public PlayerGesture withThen(String next, float restSeconds) {
        return new PlayerGesture(seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll,
                Optional.ofNullable(next), restSeconds, ease, keys);
    }

    /** This gesture coming in and going out softly over {@code seconds} each. */
    public PlayerGesture withEase(float seconds) {
        return new PlayerGesture(this.seconds, hold, move, circle, bob, period, pose, bothHands, pocket, touch, beats, beatPose, stroll, then,
                rest, seconds, keys);
    }

    /** This gesture with the hand kept at {@code [x, y, z]} pixels from its target. */
    public PlayerGesture withMove(float x, float y, float z) {
        return new PlayerGesture(seconds, hold, new Vector3f(x, y, z), circle, bob, period, pose, bothHands, pocket, touch, beats,
                beatPose, stroll, then, rest, ease, keys);
    }
}
