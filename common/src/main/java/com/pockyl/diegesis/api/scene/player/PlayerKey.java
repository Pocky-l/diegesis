package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.List;
import java.util.Optional;

/**
 * One key of a gesture played as keys ({@code keys}): at this share of the gesture the body is in this pose and the hand this
 * far from what it reaches for; between two keys it goes from one to the other in the way the later key says ({@link #ease}).
 * Timing written as keys (a small crouch before a reach, a little past the goal and back, a slow settle) is what makes a
 * motion read as alive instead of as a sine.
 *
 * @param at   when, as a share of the gesture's {@code seconds}, 0 to 1
 * @param pose the pose of this key, by name; empty: the stance the model holds (the gesture's start and end)
 * @param move {@code [x, y, z]} pixels from the reach target to the hand at this key, in the scene's own directions
 * @param ease how it comes here from the key before: {@code smooth} (slow out and in), {@code in} (slow away, quick here),
 *             {@code out} (quick away, slow here), {@code linear}, {@code back} (a little past this key and back),
 *             {@code hold} (stays as the key before until here, then is here at once)
 */
public record PlayerKey(float at, Optional<String> pose, Vector3fc move, String ease) {
    public static final List<String> EASES = List.of("smooth", "in", "out", "linear", "back", "hold");

    public static final Codec<PlayerKey> CODEC = StrictCodecs.<PlayerKey>record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "at", 0.0F).forGetter(PlayerKey::at),
            StrictCodecs.optional(Codec.STRING, "pose").forGetter(PlayerKey::pose),
            StrictCodecs.optional(StrictCodecs.VEC3, "move", new Vector3f()).forGetter(key -> new Vector3f(key.move)),
            StrictCodecs.optional(Codec.STRING, "ease", "smooth").forGetter(PlayerKey::ease)
    ).apply(instance, PlayerKey::new)).comapFlatMap(key -> EASES.contains(key.ease) ? DataResult.success(key)
            : DataResult.error(() -> "\"ease\": no \"" + key.ease + "\"; there are " + EASES), key -> key);

    public PlayerKey {
        move = new Vector3f(move);
    }

    /** A key at {@code at} in {@code pose} (null: the stance), the hand {@code [x, y, z]} off its target, eased smoothly. */
    public static PlayerKey of(float at, String pose, float x, float y, float z) {
        return new PlayerKey(at, Optional.ofNullable(pose), new Vector3f(x, y, z), "smooth");
    }

    /** This key reached in the way {@code ease} says ({@link #EASES}). */
    public PlayerKey withEase(String ease) {
        return new PlayerKey(at, pose, move, ease);
    }

    /** How far (0 to 1, a little more for {@code back}) from the key before to this one the body is at {@code share} of the way. */
    public float eased(float share) {
        float t = Math.max(0.0F, Math.min(1.0F, share));
        return switch (ease) {
            case "in" -> t * t * t;
            case "out" -> 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
            case "linear" -> t;
            case "back" -> {
                float s = 1.70158F;
                float u = t - 1.0F;
                yield 1.0F + (s + 1.0F) * u * u * u + s * u * u;
            }
            case "hold" -> t >= 1.0F ? 1.0F : 0.0F;
            default -> t * t * (3.0F - 2.0F * t);
        };
    }
}
