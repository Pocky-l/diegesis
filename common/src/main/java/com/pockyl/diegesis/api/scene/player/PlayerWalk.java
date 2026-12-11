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
 * @param follow      the model goes round the station to stand by each thing the player works on (a gesture plays there), and
 *                    back to its own place {@code linger} seconds after the last
 * @param round       above 0: the station is round and this wide (pixels from the scene's middle to where the model stands):
 *                    its places lie on that circle and it walks along it, never through the middle
 * @param beside      degrees its own place is turned round the station from the side the camera looks from (positive: to the
 *                    camera's left), so it stands beside what the camera sees instead of before it
 * @param linger      with {@code follow}: seconds it stays by the work after the last gesture before it goes back
 * @param aside       with {@code follow}: degrees round the station it stands past the work, away from the camera, so the work
 *                    is never behind it
 * @param lively      round a round station: ways that bend, a pace that sets off and slows down, gaits that suit the way, shifts
 *                    of weight and glances while it stands ({@link PlayerLively}); empty: the plain walk
 * @param away        with {@code follow}: it stands past the work on the side away from the camera (not the side it comes from),
 *                    at least {@code aside} degrees and further round as far as keeps it out of the camera's line to the work, so
 *                    it never stands before what it works on and need not fade
 * @param rests       with {@code stays}: after the last piece it goes to the nearer of its places beside the view ({@code true});
 *                    {@code false}: it stays where it did it, and moves again only for more work
 * @param sit         with {@code stays} and {@code rests}: it sits down at its rest place until more work comes
 *                    ({@link PlayerSit}); empty: it stands there
 */
public record PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand, boolean follow,
        float round, float beside, float linger, float aside, boolean stays, float stepBack, Optional<PlayerLively> lively, boolean away,
        boolean rests, Optional<PlayerSit> sit) {
    public static final PlayerWalk DEFAULT = new PlayerWalk(true, 4.0F, 3.4F, 2.0F, Optional.empty(), false, 0.0F, 0.0F, 3.0F, 25.0F, false,
            0.0F, Optional.empty(), false, true, Optional.empty());
    /** The model stays where the player stands. */
    public static final PlayerWalk OFF = new PlayerWalk(false, DEFAULT.maxDistance, DEFAULT.speed, DEFAULT.gap, Optional.empty());

    public static final Codec<PlayerWalk> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "enabled", DEFAULT.enabled).forGetter(PlayerWalk::enabled),
            StrictCodecs.optional(Codec.floatRange(0.0F, 8.0F), "max_distance", DEFAULT.maxDistance).forGetter(PlayerWalk::maxDistance),
            StrictCodecs.optional(Codec.floatRange(0.5F, 12.0F), "speed", DEFAULT.speed).forGetter(PlayerWalk::speed),
            StrictCodecs.optional(Codec.floatRange(0.0F, 32.0F), "gap", DEFAULT.gap).forGetter(PlayerWalk::gap),
            StrictCodecs.optional(StrictCodecs.VEC3, "stand").forGetter(walk -> walk.stand.map(Vector3f::new)),
            StrictCodecs.optional(Codec.BOOL, "follow", DEFAULT.follow).forGetter(PlayerWalk::follow),
            StrictCodecs.optional(Codec.floatRange(0.0F, 64.0F), "round", DEFAULT.round).forGetter(PlayerWalk::round),
            StrictCodecs.optional(Codec.floatRange(-180.0F, 180.0F), "beside", DEFAULT.beside).forGetter(PlayerWalk::beside),
            StrictCodecs.optional(Codec.floatRange(0.0F, 60.0F), "linger", DEFAULT.linger).forGetter(PlayerWalk::linger),
            StrictCodecs.optional(Codec.floatRange(0.0F, 90.0F), "aside", DEFAULT.aside).forGetter(PlayerWalk::aside),
            StrictCodecs.optional(Codec.BOOL, "stays", DEFAULT.stays).forGetter(PlayerWalk::stays),
            StrictCodecs.optional(Codec.floatRange(0.0F, 32.0F), "step_back", DEFAULT.stepBack).forGetter(PlayerWalk::stepBack),
            StrictCodecs.optional(PlayerLively.CODEC, "lively").forGetter(PlayerWalk::lively),
            StrictCodecs.optional(Codec.BOOL, "away", DEFAULT.away).forGetter(PlayerWalk::away),
            StrictCodecs.optional(Codec.BOOL, "rests", DEFAULT.rests).forGetter(PlayerWalk::rests),
            StrictCodecs.optional(PlayerSit.CODEC, "sit").forGetter(PlayerWalk::sit)
    ).apply(instance, (enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, away,
            rests, sit) -> new PlayerWalk(enabled, maxDistance, speed, gap, stand.map(point -> (Vector3fc) point), follow, round, beside,
            linger, aside, stays, stepBack, lively, away, rests, sit)));

    public PlayerWalk {
        stand = stand.map(Vector3f::new);
    }

    /** A walk round a round station, standing at its rest place, as before {@code sit} was there. */
    public PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand, boolean follow, float round,
            float beside, float linger, float aside, boolean stays, float stepBack, Optional<PlayerLively> lively, boolean away,
            boolean rests) {
        this(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, away, rests,
                Optional.empty());
    }

    /** A walk to one place and no further, as before the model could follow the work. */
    public PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand) {
        this(enabled, maxDistance, speed, gap, stand, DEFAULT.follow, DEFAULT.round, DEFAULT.beside, DEFAULT.linger, DEFAULT.aside);
    }

    /** A walk round a round station that follows the view and the work, as before it could stay where it worked. */
    public PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand, boolean follow, float round,
            float beside, float linger, float aside) {
        this(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, DEFAULT.stays, DEFAULT.stepBack);
    }

    /** A walk round a round station, as before {@code away} and {@code rests} were there. */
    public PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand, boolean follow, float round,
            float beside, float linger, float aside, boolean stays, float stepBack, Optional<PlayerLively> lively) {
        this(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, DEFAULT.away,
                DEFAULT.rests);
    }

    /** A walk round a round station that stays where it worked, plain, as before {@code lively} was there. */
    public PlayerWalk(boolean enabled, float maxDistance, float speed, float gap, Optional<Vector3fc> stand, boolean follow, float round,
            float beside, float linger, float aside, boolean stays, float stepBack) {
        this(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, Optional.empty(), DEFAULT.away,
                DEFAULT.rests);
    }

    /** This walk ending at {@code [x, z]} scene pixels. */
    public PlayerWalk withStand(float x, float z) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, Optional.of(new Vector3f(x, 0.0F, z)), follow, round, beside, linger, aside,
                stays, stepBack, lively, away, rests, sit);
    }

    /** This walk going at most {@code blocks} from the player. */
    public PlayerWalk withMaxDistance(float blocks) {
        return new PlayerWalk(enabled, blocks, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, away,
                rests, sit);
    }

    /** This walk at {@code blocksPerSecond}, stopping {@code gapPixels} from the block's side. */
    public PlayerWalk withPace(float blocksPerSecond, float gapPixels) {
        return new PlayerWalk(enabled, maxDistance, blocksPerSecond, gapPixels, stand, follow, round, beside, linger, aside, stays,
                stepBack, lively, away, rests, sit);
    }

    /**
     * This walk round a round station {@code roundPixels} wide, the model's own place {@code besideDegrees} round from the camera's
     * side, going to each thing worked on ({@code follow}) and standing {@code asideDegrees} past it.
     */
    public PlayerWalk withRound(float roundPixels, float besideDegrees, boolean follow, float lingerSeconds, float asideDegrees) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, stand, follow, roundPixels, besideDegrees, lingerSeconds, asideDegrees,
                stays, stepBack, lively, away, rests, sit);
    }

    /**
     * This walk round a round station moving only for work given by code ({@code DiegesisClient.queueWork}) and staying where it
     * did it, not following the view or going back; after the last piece it steps {@code stepBackPixels} back from it.
     */
    public PlayerWalk withStays(boolean stays, float stepBackPixels) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBackPixels, lively,
                away, rests, sit);
    }

    /**
     * This walk round a round station standing past the work on the side away from the camera and out of its line to the work
     * ({@code away}), and staying where it worked after the last piece ({@code rests} false) or going aside (true).
     */
    public PlayerWalk withClearView(boolean away, boolean rests) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, away,
                rests, sit);
    }

    /** This walk round a round station made lively ({@link PlayerLively}); null: the plain walk. */
    public PlayerWalk withLively(PlayerLively value) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack,
                Optional.ofNullable(value), away, rests, sit);
    }

    /** This walk sitting down at its rest place after the work ({@link PlayerSit}); null: standing there. */
    public PlayerWalk withSit(PlayerSit value) {
        return new PlayerWalk(enabled, maxDistance, speed, gap, stand, follow, round, beside, linger, aside, stays, stepBack, lively, away,
                rests, Optional.ofNullable(value));
    }
}
