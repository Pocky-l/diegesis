package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.Optional;

/**
 * The model walking up to the station as the player starts to work there, and back as they leave. Only the drawn model
 * moves: the player stays where they stood, so nothing can push, block or trap them, and they are back in their own place the
 * moment they leave. The model walks only over ground it could stand on, on a clear straight line; otherwise it stays, turns
 * to the station and leans.
 *
 * @param enabled     the model walks up; false: it works from where the player stands
 * @param maxDistance how far (blocks) the model may go from the player; a spot further away is not walked to
 * @param speed       how fast it walks, blocks a second
 * @param gap         how far (pixels) from the block's side the model stands
 * @param stand       where it stands, {@code [x, y, z]} in scene pixels ({@code y} is not used); empty: before the side of the
 *                    block the camera looks from, or the side nearest to the player under a camera looking straight down
 */
public record PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand) {
    public static final PlayerWalk DEFAULT = new PlayerWalk(true, 4.0F, 3.4F, 2.0F, Optional.empty());
    /** The model stays where the player stands. */
    public static final PlayerWalk OFF = new PlayerWalk(false, DEFAULT.maxDistance, DEFAULT.speed, DEFAULT.gap, Optional.empty());

    public static final Codec<PlayerWalk> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "enabled", DEFAULT.enabled).forGetter(PlayerWalk::enabled),
            StrictCodecs.optional(Codec.floatRange(0.0F, 8.0F), "max_distance", DEFAULT.maxDistance).forGetter(PlayerWalk::maxDistance),
            StrictCodecs.optional(Codec.floatRange(0.5F, 12.0F), "speed", DEFAULT.speed).forGetter(PlayerWalk::speed),
            StrictCodecs.optional(Codec.floatRange(0.0F, 32.0F), "gap", DEFAULT.gap).forGetter(PlayerWalk::gap),
            StrictCodecs.optional(StrictCodecs.VEC3, "stand").forGetter(walk -> walk.stand.map(Vector3f::new))
    ).apply(instance, (enabled, maxDistance, speed, gap, stand) -> new PlayerWalk(enabled, maxDistance, speed, gap,
            stand.map(point -> (Vector3fc) point))));

    public PlayerWalk {
        stand = stand.map(Vector3f::new);
    }

    /** This walk ending at {@code [x, z]} scene pixels. */
    public PlayerWalk withStand(float x, float z) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, Optional.of(new Vector3f(x, 0.0F, z)));
    }

    /** This walk going at most {@code blocks} from the player. */
    public PlayerWalk withMaxDistance(float blocks) {
        return new PlayerWalk(enabled, blocks, speed, gap, stand);
    }

    /** This walk at {@code blocksPerSecond}, stopping {@code gapPixels} from the block's side. */
    public PlayerWalk withPace(float blocksPerSecond, float gapPixels) {
        return new PlayerWalk(enabled, maxDistance, blocksPerSecond, gapPixels, stand);
    }
}
