package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * The movement keys walk an orbiting camera round its subject ({@link CameraOrbit#keys()}, camera only, without a turned node):
 * left and right (A and D, or the arrows) take it round the target, forward and back (W and S) up and down along {@code rise},
 * the target with it, so a tall thing is seen from its foot to its top. Holding a key speeds up softly and letting go slows down
 * softly; the camera glides after it as after a drag. On the way up the camera looks down on the subject more and more by
 * {@code tilt}. While these keys move the camera they no longer go over to neighbours, glances or drawer edges.
 *
 * @param turn      degrees a second the camera goes round while left or right is held
 * @param rise      how far (scene pixels) forward and back may take the camera and its target down and up from the shot,
 *                  {@code [lowest, highest]}; {@code [0, 0]}: no way up or down
 * @param climb     pixels a second the camera goes up or down while forward or back is held
 * @param tilt      degrees added to how far the camera looks down at the bottom and at the top of {@code rise}, in between
 *                  evenly; negative looks up
 * @param ease      seconds a held key takes to reach full speed, and a released one to stop
 * @param dragRises a drag up or down takes the camera along {@code rise} (as forward and back do) instead of over the target
 * @param distance  how far the camera stays from its target at the bottom and at the top of {@code rise}, 1 being the shot's
 *                  own distance, in between evenly: {@code [1, 0.6]} walks it up a cone round a thing that narrows upwards
 *                  (a fir) instead of a cylinder
 * @param pitch    degrees a second forward and back swing the camera up and down over the target, within the orbit's {@code pitch}:
 *                  for a thing looked at from all round, such as a table. Besides {@code rise}, which takes the target along; 0: they
 *                  do not (since 1.0.0-beta.31)
 * @since 1.0.0-beta.23
 */
public record OrbitKeys(float turn, float[] rise, float climb, float[] tilt, float ease, boolean dragRises, float[] distance, float pitch) {
    public static final OrbitKeys DEFAULT = new OrbitKeys(90.0F, new float[] {0.0F, 0.0F}, 16.0F, new float[] {0.0F, 0.0F}, 0.3F,
            false, new float[] {1.0F, 1.0F}, 0.0F);

    public static final Codec<OrbitKeys> CODEC = StrictCodecs.<OrbitKeys>record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.0F, 720.0F), "turn", DEFAULT.turn).forGetter(OrbitKeys::turn),
            StrictCodecs.optional(StrictCodecs.RANGE, "rise", DEFAULT.rise).forGetter(OrbitKeys::rise),
            StrictCodecs.optional(Codec.floatRange(0.0F, 512.0F), "climb", DEFAULT.climb).forGetter(OrbitKeys::climb),
            StrictCodecs.optional(StrictCodecs.RANGE, "tilt", DEFAULT.tilt).forGetter(OrbitKeys::tilt),
            StrictCodecs.optional(Codec.floatRange(0.0F, 5.0F), "ease", DEFAULT.ease).forGetter(OrbitKeys::ease),
            StrictCodecs.optional(Codec.BOOL, "drag_rises", DEFAULT.dragRises).forGetter(OrbitKeys::dragRises),
            StrictCodecs.optional(StrictCodecs.RANGE, "distance", DEFAULT.distance).forGetter(OrbitKeys::distance),
            StrictCodecs.optional(Codec.floatRange(0.0F, 720.0F), "pitch", DEFAULT.pitch).forGetter(OrbitKeys::pitch)
    ).apply(instance, OrbitKeys::new)).comapFlatMap(OrbitKeys::check, keys -> keys);

    public OrbitKeys {
        rise = rise.clone();
        tilt = tilt.clone();
        distance = distance.clone();
    }

    /** Keys that do not swing the camera over its target, as before they could. */
    public OrbitKeys(float turn, float[] rise, float climb, float[] tilt, float ease, boolean dragRises, float[] distance) {
        this(turn, rise, climb, tilt, ease, dragRises, distance, 0.0F);
    }

    /** Whether forward and back take the camera and its target up and down. */
    public boolean rises() {
        return rise[1] > rise[0];
    }

    /** Degrees added to the look down at {@code height} pixels of the rise. */
    public float tiltAt(float height) {
        if (!rises()) {
            return tilt[0];
        }
        float share = Math.max(0.0F, Math.min(1.0F, (height - rise[0]) / (rise[1] - rise[0])));
        return tilt[0] + (tilt[1] - tilt[0]) * share;
    }

    /** How far the camera stays at {@code height} pixels of the rise, 1 being the shot's own distance. */
    public float distanceAt(float height) {
        if (!rises()) {
            return distance[0];
        }
        float share = Math.max(0.0F, Math.min(1.0F, (height - rise[0]) / (rise[1] - rise[0])));
        return distance[0] + (distance[1] - distance[0]) * share;
    }

    private static DataResult<OrbitKeys> check(OrbitKeys keys) {
        if (keys.rise[0] > keys.rise[1]) {
            return DataResult.error(() -> "orbit.keys: rise is [lowest, highest]");
        }
        if (Math.abs(keys.tilt[0]) > 60.0F || Math.abs(keys.tilt[1]) > 60.0F) {
            return DataResult.error(() -> "orbit.keys: tilt stays within [-60, 60]");
        }
        if (keys.distance[0] < 0.1F || keys.distance[1] < 0.1F || keys.distance[0] > 4.0F || keys.distance[1] > 4.0F) {
            return DataResult.error(() -> "orbit.keys: distance stays within [0.1, 4]");
        }
        return DataResult.success(keys);
    }
}
